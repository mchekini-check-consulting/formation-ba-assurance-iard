package net.checkconsulting.assuranceiard.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import net.checkconsulting.assuranceiard.api.dto.ClientResumeResponse;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.model.Justificatif;
import net.checkconsulting.assuranceiard.api.model.Profil;
import net.checkconsulting.assuranceiard.api.model.RecommandationDevis;
import net.checkconsulting.assuranceiard.api.repository.CompteRepository;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DossierSouscriptionRepository;
import net.checkconsulting.assuranceiard.api.repository.JustificatifRepository;
import net.checkconsulting.assuranceiard.api.repository.RecommandationDevisRepository;
import net.checkconsulting.assuranceiard.api.service.BackOfficeService;
import net.checkconsulting.assuranceiard.api.service.EnvoiRelancePieces;
import net.checkconsulting.assuranceiard.api.service.RelancesPiecesService;
import net.checkconsulting.assuranceiard.api.service.SessionService;
import net.checkconsulting.assuranceiard.api.service.StockageJustificatifs;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * US-17 sur une vraie base (migration V39) : relance J+3 d'une pièce jamais déposée, jamais renvoyée (RG5), arrêt
 * après dépôt (AC6), relance d'une pièce FICHIER_PERDU depuis sa date de perte, alerte gestionnaire à J+30 (AC7).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class RelancesPiecesIT {

    private static final byte[] PDF = "%PDF-1.4 recette".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    private RelancesPiecesService relances;

    @Autowired
    private BackOfficeService backOffice;

    @Autowired
    private CompteRepository comptes;

    @Autowired
    private RecommandationDevisRepository recommandations;

    @Autowired
    private DossierSouscriptionRepository dossiers;

    @Autowired
    private ContratRepository contrats;

    @Autowired
    private JustificatifRepository justificatifs;

    @Autowired
    private StockageJustificatifs stockage;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transaction;

    @MockitoBean
    private EnvoiRelancePieces envoi;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SessionService sessions;

    private Compte nouveauClient() {
        Compte compte = new Compte();
        compte.setEmail(UUID.randomUUID() + "@exemple.fr");
        compte.setMotDePasseHash("hash");
        compte.setProfil(Profil.ASSURE);
        return comptes.save(compte);
    }

    private DossierSouscription nouveauDossier(Compte compte) {
        RecommandationDevis recommandation = new RecommandationDevis();
        recommandation.setReference(UUID.randomUUID());
        recommandation.setRemboursement("neuf");
        recommandation.setPriorite("prix");
        recommandation.setFormule("confort");
        recommandation.setRaisons(List.of("raison"));
        recommandation.setOptions(List.of());
        recommandation.setDateCreation(Instant.now());
        DossierSouscription dossier = new DossierSouscription();
        dossier.setCompte(compte);
        dossier.setReferenceDevis(recommandations.save(recommandation).getReference());
        dossier.setColocataires(List.of());
        dossier.setDateCreation(Instant.now());
        return dossiers.save(dossier);
    }

    private Contrat nouveauContrat(DossierSouscription dossier, int joursDepuisLaSignature) {
        Instant signature = Instant.now().minus(Duration.ofDays(joursDepuisLaSignature));
        Contrat contrat = new Contrat();
        contrat.setDossier(dossier);
        contrat.setNumero("AE-IT17-" + UUID.randomUUID().toString().substring(0, 8));
        contrat.setStatut("ACTIF");
        contrat.setFranchise(new BigDecimal("300.00"));
        contrat.setCotisationMensuelle(new BigDecimal("18.50"));
        contrat.setCotisationAnnuelle(new BigDecimal("222.00"));
        contrat.setResiliationHamon(false);
        contrat.setDateEffet(LocalDate.now());
        contrat.setDateCreation(signature);
        contrat.setAdresseLogement("1 rue des Tests");
        contrat.setCodePostal("75001");
        contrat.setVille("Paris");
        contrat.setTypeLogement("appartement");
        contrat.setSurface(40);
        contrat.setDateDepartRelances(signature);
        return contrats.save(contrat);
    }

    private Justificatif deposer(DossierSouscription dossier, String categorie) {
        Justificatif justificatif = new Justificatif();
        justificatif.setDossier(dossier);
        justificatif.setCategorie(categorie);
        justificatif.setTypeDocument("autre");
        justificatif.setNomFichier(categorie + ".pdf");
        justificatif.setTypeFichier("pdf");
        justificatif.setTaille(PDF.length);
        justificatif.setCleStockage(StockageJustificatifs.PREFIXE_CLE);
        Justificatif enregistre = justificatifs.saveAndFlush(justificatif);
        transaction.executeWithoutResult(etat -> {
            Justificatif attache = justificatifs.findById(enregistre.getId()).orElseThrow();
            stockage.stocker(attache, PDF);
            justificatifs.save(attache);
        });
        return justificatifs.findById(enregistre.getId()).orElseThrow();
    }

    private long relancesDe(Contrat contrat, String palier) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM relance_piece WHERE contrat_id = ? AND palier = ?",
                Long.class, contrat.getId(), palier);
    }

    private boolean enAlerte(Compte client) {
        return backOffice.listerClients().stream().filter(resume -> resume.id().equals(client.getId()))
                .anyMatch(ClientResumeResponse::piecesManquantesDepuisPlusDe30Jours);
    }

    @Test
    void ac5Ac6Rg5RelanceJ3UneSeuleFoisPuisPlusRienApresLeDepot() {
        Compte client = nouveauClient();
        DossierSouscription dossier = nouveauDossier(client);
        deposer(dossier, "identite");
        Contrat contrat = nouveauContrat(dossier, 3);

        relances.executer();
        relances.executer();

        verify(envoi).envoyer(eq(client.getEmail()), eq(contrat.getNumero()), eq(List.of("Justificatif de domicile")),
                anyString());
        assertThat(relancesDe(contrat, "J3")).isEqualTo(1);

        clearInvocations(envoi);
        deposer(dossier, "domicile");
        jdbc.update("UPDATE contrat SET date_depart_relances = date_depart_relances - INTERVAL '7 days' WHERE id = ?",
                contrat.getId());
        relances.executer();

        verify(envoi, never()).envoyer(eq(client.getEmail()), anyString(), anyList(), anyString());
        assertThat(relancesDe(contrat, "J10")).isZero();
    }

    @Test
    void unePiecePerdueEstRelanceeDepuisSaDateDePerteEtLAlerteJ30ApparaitAuGestionnaire() {
        Compte client = nouveauClient();
        DossierSouscription dossier = nouveauDossier(client);
        deposer(dossier, "identite");
        Justificatif domicile = deposer(dossier, "domicile");
        Contrat contrat = nouveauContrat(dossier, 60);
        jdbc.update("UPDATE justificatif SET statut = 'FICHIER_PERDU', date_perte = NOW() - INTERVAL '10 days' "
                + "WHERE id = ?", domicile.getId());

        relances.executer();

        verify(envoi).envoyer(eq(client.getEmail()), eq(contrat.getNumero()), eq(List.of("Justificatif de domicile")),
                anyString());
        assertThat(relancesDe(contrat, "J10")).isEqualTo(1);
        assertThat(enAlerte(client)).isFalse();

        jdbc.update("UPDATE justificatif SET date_perte = date_perte - INTERVAL '20 days' WHERE id = ?",
                domicile.getId());
        relances.executer();

        assertThat(relancesDe(contrat, "J30")).isEqualTo(1);
        assertThat(enAlerte(client)).as("AC7").isTrue();
    }

    @Test
    void correctifUs17LaPieceJamaisDeposeeSeDeposeDepuisMesDocumentsEtLesRelancesSArretent() throws Exception {
        Compte client = nouveauClient();
        String jeton = "Bearer " + sessions.ouvrir(client).jeton();
        DossierSouscription dossier = nouveauDossier(client);
        deposer(dossier, "identite");
        Contrat contrat = nouveauContrat(dossier, 3);
        relances.executer();
        verify(envoi).envoyer(eq(client.getEmail()), eq(contrat.getNumero()), eq(List.of("Justificatif de domicile")),
                anyString());

        // « Mes documents » : la pièce jamais déposée apparaît « à fournir ».
        mockMvc.perform(get("/documents/a-fournir").header(HttpHeaders.AUTHORIZATION, jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].numeroContrat").value(contrat.getNumero()))
                .andExpect(jsonPath("$[0].categorie").value("domicile"));

        // Format refusé (mêmes contrôles qu'IA-241), puis dépôt accepté.
        mockMvc.perform(multipart("/documents/a-fournir/{reference}/domicile", dossier.getReferenceDevis())
                        .file(new MockMultipartFile("fichier", "note.txt", null,
                                "texte".getBytes(StandardCharsets.US_ASCII)))
                        .header(HttpHeaders.AUTHORIZATION, jeton))
                .andExpect(status().isUnprocessableEntity());
        String reponse = mockMvc.perform(multipart("/documents/a-fournir/{reference}/domicile",
                                dossier.getReferenceDevis())
                        .file(new MockMultipartFile("fichier", "facture.pdf", null, PDF))
                        .header(HttpHeaders.AUTHORIZATION, jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("DISPONIBLE"))
                .andReturn().getResponse().getContentAsString();
        String id = reponse.replaceAll(".*\"id\":(\\d+).*", "$1");

        // La ligne passe à « Ouvrir » : plus rien à fournir, le fichier s'ouvre (contenu en base).
        mockMvc.perform(get("/documents/a-fournir").header(HttpHeaders.AUTHORIZATION, jeton))
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/documents/{id}", id).header(HttpHeaders.AUTHORIZATION, jeton))
                .andExpect(status().isOk());

        // Plus aucune relance pour ce contrat, même au palier suivant.
        clearInvocations(envoi);
        jdbc.update("UPDATE contrat SET date_depart_relances = date_depart_relances - INTERVAL '7 days' WHERE id = ?",
                contrat.getId());
        relances.executer();
        verify(envoi, never()).envoyer(eq(client.getEmail()), anyString(), anyList(), anyString());
        assertThat(relancesDe(contrat, "J10")).isZero();
    }

    @Test
    void correctifUs17OnNeDeposeQueSurSaPropreSouscription() throws Exception {
        Compte proprietaire = nouveauClient();
        DossierSouscription dossier = nouveauDossier(proprietaire);
        nouveauContrat(dossier, 3);
        String autreClient = "Bearer " + sessions.ouvrir(nouveauClient()).jeton();

        mockMvc.perform(multipart("/documents/a-fournir/{reference}/domicile", dossier.getReferenceDevis())
                        .file(new MockMultipartFile("fichier", "facture.pdf", null, PDF))
                        .header(HttpHeaders.AUTHORIZATION, autreClient))
                .andExpect(status().isForbidden());
        assertThat(justificatifs.findByDossier(dossier)).isEmpty();
    }

    @Test
    void unContratCompletOuResilieNEstJamaisRelance() {
        Compte client = nouveauClient();
        DossierSouscription complet = nouveauDossier(client);
        deposer(complet, "identite");
        deposer(complet, "domicile");
        nouveauContrat(complet, 10);
        DossierSouscription resilie = nouveauDossier(client);
        Contrat contratResilie = nouveauContrat(resilie, 10);
        jdbc.update("UPDATE contrat SET statut = 'RESILIE' WHERE id = ?", contratResilie.getId());

        relances.executer();

        verify(envoi, never()).envoyer(eq(client.getEmail()), anyString(), anyList(), anyString());
    }
}
