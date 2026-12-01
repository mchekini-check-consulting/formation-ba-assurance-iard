package net.checkconsulting.assuranceiard.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import net.checkconsulting.assuranceiard.api.repository.CompteRepository;
import net.checkconsulting.assuranceiard.api.service.EnvoiConditionsApresChangement;
import net.checkconsulting.assuranceiard.api.service.SessionService;
import net.checkconsulting.assuranceiard.api.service.document.ContenuDocument;
import net.checkconsulting.assuranceiard.api.service.document.GabaritPdf;
import net.checkconsulting.assuranceiard.api.service.document.RepriseDocuments;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * US-66 « Mon compte » sur une vraie base, avec les données de recette : Camille (habitation et auto, un contrat auto
 * par statut), Alice (habitation) et le prospect sans contrat. Les tests s'enchaînent sur la même base.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = {
    "assurance.donnees-test.actif=true",
    "assurance.documents.reprise.active=false",
    "assurance.justificatifs.dossier=target/justificatifs-mon-compte"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MonCompteIT {

    private static final String ALICE = "recette.assure1@assureasy.fr";
    private static final String CAMILLE = "recette.auto@assureasy.fr";
    private static final String PROSPECT = "recette.prospect@assureasy.fr";
    private static final List<String> CONTRATS_EN_COURS = List.of("AE-RECETTE-A02", "AE-RECETTE-A03",
            "AE-RECETTE-A04", "AE-RECETTE-A05", "AE-RECETTE-A06", "AE-RECETTE-A07", "AE-RECETTE-A08",
            "AE-RECETTE-H01");
    private static final String NOUVELLES_INFORMATIONS = """
            {"civilite":"madame","prenom":"Camille-Marie","nom":"Durand","telephone":"07 11 22 33 44",
             "adresse":"5 rue Neuve","codePostal":"69001","ville":"Lyon",
             "email":"intrus@exemple.fr","dateNaissance":"2000-01-01"}""";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private CompteRepository comptes;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private RepriseDocuments reprise;

    @MockitoBean
    private EnvoiConditionsApresChangement envoi;

    @MockitoSpyBean
    private GabaritPdf gabarit;

    private String jeton(String email) {
        return transaction.execute(etat ->
                "Bearer " + sessionService.ouvrir(comptes.findByEmail(email).orElseThrow()).jeton());
    }

    private ResultActions consulter(String jeton) throws Exception {
        return mockMvc.perform(get("/mon-compte").header(HttpHeaders.AUTHORIZATION, jeton));
    }

    private ResultActions enregistrer(String jeton, String corps) throws Exception {
        return mockMvc.perform(put("/mon-compte")
                .header(HttpHeaders.AUTHORIZATION, jeton)
                .contentType(MediaType.APPLICATION_JSON)
                .content(corps));
    }

    private Map<String, Object> compte(String email) {
        return jdbc.queryForMap("""
                SELECT email, civilite, prenom, nom, telephone, date_naissance::TEXT AS date_naissance, adresse,
                       code_postal, ville FROM compte WHERE email = ?""", email);
    }

    private Map<String, Object> fiche(String numero) {
        return jdbc.queryForMap("""
                SELECT s.prenom, s.telephone, s.adresse, s.code_postal, s.ville FROM souscripteur_auto s
                JOIN contrat c ON c.devis_auto_id = s.devis_auto_id WHERE c.numero = ?""", numero);
    }

    private int derniereVersion(String numero) {
        return jdbc.queryForObject("""
                SELECT COALESCE(MAX(d.version), 0) FROM document d JOIN contrat c ON c.id = d.contrat_id
                WHERE c.numero = ? AND d.type = 'CONDITIONS_PARTICULIERES'""", Integer.class, numero);
    }

    private Map<String, Object> versionEnVigueur(String numero) {
        return jdbc.queryForMap("""
                SELECT d.id, d.version, d.motif, d.stocke FROM document d JOIN contrat c ON c.id = d.contrat_id
                WHERE c.numero = ? AND d.type = 'CONDITIONS_PARTICULIERES' AND d.statut = 'EN_VIGUEUR'""", numero);
    }

    private List<Map<String, Object>> mandatsEtLogements() {
        return jdbc.queryForList("""
                SELECT c.numero, c.adresse_logement, c.code_postal, c.ville, c.date_effet, m.rum, m.titulaire,
                       m.iban_debut, m.iban_fin
                FROM contrat c LEFT JOIN mandat_sepa m ON m.id = c.mandat_sepa_id ORDER BY c.numero""");
    }

    @Test
    @Order(1)
    void ac1EtAc4ChacunVoitSesInformationsEtUneSessionEstObligatoire() throws Exception {
        // Camille n'a pas encore d'adresse : celle de sa dernière souscription auto est proposée, sans être écrite.
        consulter(jeton(CAMILLE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(CAMILLE))
                .andExpect(jsonPath("$.dateNaissance").value("1988-04-12"))
                .andExpect(jsonPath("$.prenom").value("Camille"))
                .andExpect(jsonPath("$.adresse").value("8 allée des Tests"))
                .andExpect(jsonPath("$.codePostal").value("33000"));
        assertThat(compte(CAMILLE).get("adresse")).isNull();

        consulter(jeton(PROSPECT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(PROSPECT))
                .andExpect(jsonPath("$.prenom").value("David"))
                .andExpect(jsonPath("$.adresse").isEmpty());

        mockMvc.perform(get("/mon-compte")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/mon-compte").contentType(MediaType.APPLICATION_JSON).content(NOUVELLES_INFORMATIONS))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Order(2)
    void ac3UneSaisieInvalideNEnregistreRien() throws Exception {
        Map<String, Object> avant = compte(CAMILLE);
        Map<String, Object> ficheAvant = fiche("AE-RECETTE-A03");
        int version = derniereVersion("AE-RECETTE-A03");

        enregistrer(jeton(CAMILLE), NOUVELLES_INFORMATIONS.replace("69001", "690"))
                .andExpect(status().isBadRequest());

        assertThat(compte(CAMILLE)).isEqualTo(avant);
        assertThat(fiche("AE-RECETTE-A03")).isEqualTo(ficheAvant);
        assertThat(derniereVersion("AE-RECETTE-A03")).isEqualTo(version);
        verifyNoInteractions(envoi);
    }

    @Test
    @Order(3)
    @SuppressWarnings("unchecked")
    void ac2Ac5EnregistreRegenereLesContratsEnCoursEtEnvoieUnSeulEmail() throws Exception {
        String camille = jeton(CAMILLE);
        Map<String, Object> alice = compte(ALICE);
        Map<String, Object> ficheResiliee = fiche("AE-RECETTE-A09");
        Map<String, Object> ficheRenoncee = fiche("AE-RECETTE-A10");
        List<Map<String, Object>> contratsAvant = mandatsEtLogements();
        List<String> inchanges = List.of("AE-RECETTE-A01", "AE-RECETTE-A09", "AE-RECETTE-A10");
        List<Integer> versionsInchangees = inchanges.stream().map(this::derniereVersion).toList();
        List<Integer> versionsAvant = CONTRATS_EN_COURS.stream().map(this::derniereVersion).toList();

        enregistrer(camille, NOUVELLES_INFORMATIONS)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prenom").value("Camille-Marie"))
                .andExpect(jsonPath("$.telephone").value("0711223344"))
                // RG2, RG3 : l'e-mail et la date de naissance envoyés en plus sont ignorés.
                .andExpect(jsonPath("$.email").value(CAMILLE))
                .andExpect(jsonPath("$.dateNaissance").value("1988-04-12"));

        assertThat(compte(CAMILLE)).containsEntry("adresse", "5 rue Neuve").containsEntry("code_postal", "69001")
                .containsEntry("ville", "Lyon").containsEntry("telephone", "0711223344");
        // AC4 : le compte des autres clients ne change pas.
        assertThat(compte(ALICE)).isEqualTo(alice);

        // Fiches souscripteur : en cours et en attente de signature mises à jour, résiliée et renoncée intactes.
        for (String numero : List.of("AE-RECETTE-A01", "AE-RECETTE-A03", "AE-RECETTE-A06", "AE-RECETTE-A07")) {
            assertThat(fiche(numero)).containsEntry("prenom", "Camille-Marie").containsEntry("adresse", "5 rue Neuve")
                    .containsEntry("code_postal", "69001").containsEntry("telephone", "0711223344");
        }
        assertThat(fiche("AE-RECETTE-A09")).isEqualTo(ficheResiliee);
        assertThat(fiche("AE-RECETTE-A10")).isEqualTo(ficheRenoncee);

        // AC5 : une nouvelle version par contrat en cours, aucune pour les autres.
        for (int i = 0; i < CONTRATS_EN_COURS.size(); i++) {
            assertThat(versionEnVigueur(CONTRATS_EN_COURS.get(i)))
                    .containsEntry("version", versionsAvant.get(i) + 1)
                    .containsEntry("motif", "COORDONNEES")
                    .containsEntry("stocke", true);
        }
        assertThat(inchanges.stream().map(this::derniereVersion).toList()).isEqualTo(versionsInchangees);
        // RG4 : logement assuré, date d'effet et mandat SEPA inchangés.
        assertThat(mandatsEtLogements()).isEqualTo(contratsAvant);

        ArgumentCaptor<List<EnvoiConditionsApresChangement.Conditions>> jointes = ArgumentCaptor.forClass(List.class);
        verify(envoi).envoyer(eq(CAMILLE), eq("Camille-Marie"), jointes.capture());
        assertThat(jointes.getValue()).extracting(EnvoiConditionsApresChangement.Conditions::numeroContrat)
                .containsExactlyInAnyOrderElementsOf(CONTRATS_EN_COURS);
        for (EnvoiConditionsApresChangement.Conditions une : jointes.getValue()) {
            try (PDDocument document = Loader.loadPDF(une.pdf())) {
                assertThat(new PDFTextStripper().getText(document))
                        .contains("Camille-Marie Durand", "Adresse : 5 rue Neuve, 69001 Lyon");
            }
        }

        // AC5 : visible dans « Versions » ; AC2 : le tableau de bord montre le nouveau prénom.
        mockMvc.perform(get("/contrats/{numero}", "AE-RECETTE-A03").header(HttpHeaders.AUTHORIZATION, camille))
                .andExpect(jsonPath("$.versionsConditionsParticulieres[0].motif").value("COORDONNEES"))
                .andExpect(jsonPath("$.conditionsParticulieresAJour").value(true));
        mockMvc.perform(get("/espace-client/tableau-de-bord").header(HttpHeaders.AUTHORIZATION, camille))
                .andExpect(jsonPath("$.prenom").value("Camille-Marie"));
    }

    @Test
    @Order(4)
    void enregistrerSansRienChangerNeCreeNiVersionNiEmail() throws Exception {
        int version = derniereVersion("AE-RECETTE-A03");

        enregistrer(jeton(CAMILLE), NOUVELLES_INFORMATIONS).andExpect(status().isOk());

        assertThat(derniereVersion("AE-RECETTE-A03")).isEqualTo(version);
        verifyNoInteractions(envoi);
    }

    @Test
    @Order(5)
    void unProspectSansContratEnregistreSansDocumentNiEmail() throws Exception {
        Integer avant = jdbc.queryForObject("SELECT COUNT(*) FROM document", Integer.class);

        enregistrer(jeton(PROSPECT), """
                {"civilite":"monsieur","prenom":"David","nom":"Leroy","telephone":"0612345679",
                 "adresse":"1 place du Marché","codePostal":"44000","ville":"Nantes"}""")
                .andExpect(status().isOk());

        assertThat(compte(PROSPECT)).containsEntry("adresse", "1 place du Marché");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM document", Integer.class)).isEqualTo(avant);
        verifyNoInteractions(envoi);
    }

    @Test
    @Order(6)
    void ac5UnEchecDeGenerationNeBloquePasLaModificationEtLaRepriseProduitLeDocument() throws Exception {
        doThrow(new IllegalStateException("Génération impossible")).when(gabarit)
                .rendre(any(ContenuDocument.class), any(GabaritPdf.Pied.class), any(Instant.class));
        int version = derniereVersion("AE-RECETTE-1");

        enregistrer(jeton(ALICE), """
                {"civilite":"madame","prenom":"Alice","nom":"Martin","telephone":"0612345678",
                 "adresse":"9 quai de l'Échec","codePostal":"13001","ville":"Marseille"}""")
                .andExpect(status().isOk());

        assertThat(compte(ALICE)).containsEntry("adresse", "9 quai de l'Échec");
        assertThat(versionEnVigueur("AE-RECETTE-1"))
                .containsEntry("version", version + 1)
                .containsEntry("motif", "COORDONNEES")
                .containsEntry("stocke", false);
        verifyNoInteractions(envoi);

        // T-03 : la reprise produit le document à la même version, sans e-mail (décision PO).
        reset(gabarit);
        for (int passage = 0; passage < 20 && reprise.reprendre() > 0; passage++) {
            // La reprise traite les documents par lots.
        }

        assertThat(versionEnVigueur("AE-RECETTE-1"))
                .containsEntry("version", version + 1)
                .containsEntry("stocke", true);
        verifyNoInteractions(envoi);
    }
}
