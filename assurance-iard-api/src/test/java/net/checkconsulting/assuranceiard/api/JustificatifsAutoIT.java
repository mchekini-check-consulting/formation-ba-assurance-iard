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
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.model.Profil;
import net.checkconsulting.assuranceiard.api.model.RecommandationDevis;
import net.checkconsulting.assuranceiard.api.repository.CompteRepository;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DossierSouscriptionRepository;
import net.checkconsulting.assuranceiard.api.repository.JustificatifRepository;
import net.checkconsulting.assuranceiard.api.repository.RecommandationDevisRepository;
import net.checkconsulting.assuranceiard.api.service.EnvoiRelancePieces;
import net.checkconsulting.assuranceiard.api.service.RelancesPiecesService;
import net.checkconsulting.assuranceiard.api.service.SessionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * US-69 sur une vraie base (migration V51) : dépôt des justificatifs auto (permis, carte grise,
 * relevé d'information), contrôles de format et d'accès, transition AC4
 * ACTIF_JUSTIFICATIFS_ATTENDUS→ACTIF, relances à J+3/J+10/J+20 et alerte J+30, non-régression
 * habitation.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "assurance.justificatifs.dossier=target/justificatifs-auto-it")
@AutoConfigureMockMvc
class JustificatifsAutoIT {

    private static final byte[] PDF_ENTETE = "%PDF-1.4 auto".getBytes(StandardCharsets.US_ASCII);

    @Autowired private MockMvc mockMvc;
    @Autowired private CompteRepository comptes;
    @Autowired private ContratRepository contratsRepo;
    @Autowired private JustificatifRepository justificatifs;
    @Autowired private RecommandationDevisRepository recommandations;
    @Autowired private DossierSouscriptionRepository dossiers;
    @Autowired private RelancesPiecesService relances;
    @Autowired private SessionService sessions;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean  private EnvoiRelancePieces envoi;

    // ---- helpers ----

    private Compte nouveauClient() {
        Compte compte = new Compte();
        compte.setEmail(UUID.randomUUID() + "@auto-it.fr");
        compte.setMotDePasseHash("hash");
        compte.setProfil(Profil.ASSURE);
        return comptes.save(compte);
    }

    private record FixtureAuto(long contratId, String numero, long devisAutoId) {}

    /** Crée un contrat auto complet (toute la chaîne devis), positionne date_depart_relances = NOW(). */
    private FixtureAuto nouveauContratAuto(Compte compte, String statut, int anneesAssurance) {
        long vehiculeId = jdbc.queryForObject("""
                INSERT INTO vehicule (marque, modele, energie, source, immatriculation)
                VALUES ('Peugeot', '208', 'ESSENCE', 'PLAQUE', ?)
                RETURNING id""", Long.class,
                "AB-123-CD");

        long conducteurId = anneesAssurance > 0
                ? jdbc.queryForObject("INSERT INTO conducteur (annees_assurance) VALUES (?) RETURNING id",
                        Long.class, anneesAssurance)
                : jdbc.queryForObject("INSERT INTO conducteur DEFAULT VALUES RETURNING id", Long.class);

        long devisEnregistreId = jdbc.queryForObject("""
                INSERT INTO devis_enregistre (compte_id, produit, statut_devis, date_creation,
                                              date_fin_validite, date_dernier_contact)
                VALUES (?, 'AUTO', 'RECAP_VALIDE', NOW(), CURRENT_DATE + 30, NOW())
                RETURNING id""", Long.class, compte.getId());

        long devisAutoId = jdbc.queryForObject("""
                INSERT INTO devis_auto (devis_id, vehicule_id, conducteur_id, assure_plus_un_an,
                                        date_effet_souhaitee)
                VALUES (?, ?, ?, FALSE, CURRENT_DATE + 30)
                RETURNING id""", Long.class, devisEnregistreId, vehiculeId, conducteurId);

        long mandatId = jdbc.queryForObject("""
                INSERT INTO mandat_sepa (compte_id, rum, iban_debut, iban_fin, jour_prelevement,
                                         date_creation)
                VALUES (?, ?, 'FR76', '0189', 5, NOW())
                RETURNING id""", Long.class, compte.getId(),
                "RUM-" + UUID.randomUUID().toString().substring(0, 8));

        String numero = "AUTO-IT69-" + UUID.randomUUID().toString().substring(0, 8);
        long contratId = jdbc.queryForObject("""
                INSERT INTO contrat (numero, produit, compte_id, statut, formule, franchise,
                                     cotisation_mensuelle, cotisation_annuelle, date_effet,
                                     vehicule_id, conducteur_principal_id, mandat_sepa_id,
                                     jour_prelevement, devis_auto_id, devis_id, date_creation)
                VALUES (?, 'AUTO', ?, ?, 'TIERS', 300.00, 42.50, 510.00,
                        CURRENT_DATE + 30, ?, ?, ?, 5, ?, ?, NOW())
                RETURNING id""", Long.class,
                numero, compte.getId(), statut, vehiculeId, conducteurId, mandatId, devisAutoId, devisEnregistreId);

        jdbc.update("UPDATE contrat SET signe_le = NOW(), date_depart_relances = NOW() WHERE id = ?",
                contratId);

        return new FixtureAuto(contratId, numero, devisAutoId);
    }

    private ResultActions deposer(String jeton, String numero, String categorie,
            String nom, byte[] contenu) throws Exception {
        return mockMvc.perform(multipart("/documents/auto/{numero}/{categorie}", numero, categorie)
                .file(new MockMultipartFile("fichier", nom, null, contenu))
                .header(HttpHeaders.AUTHORIZATION, jeton));
    }

    /** Pré-insère une relance en base en copiant date_depart_relances du contrat (correspondance exacte). */
    private void preinsererRelance(long contratId, String palier) {
        jdbc.update("""
                INSERT INTO relance_piece (contrat_id, palier, date_depart, date_traitement)
                SELECT ?, ?, date_depart_relances, NOW() FROM contrat WHERE id = ?
                """, contratId, palier, contratId);
    }

    private long relancesDe(long contratId, String palier) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM relance_piece WHERE contrat_id = ? AND palier = ?",
                Long.class, contratId, palier);
    }

    private static byte[] pdfDe(int octets) {
        byte[] buf = new byte[octets];
        System.arraycopy(PDF_ENTETE, 0, buf, 0, Math.min(PDF_ENTETE.length, octets));
        return buf;
    }

    // ---- dépôt : contrôles de fichier ----

    @Test
    void permis5MoPileEst200() throws Exception {
        Compte client = nouveauClient();
        String jeton = "Bearer " + sessions.ouvrir(client).jeton();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);

        deposer(jeton, f.numero(), "permis", "permis.pdf", pdfDe(5 * 1024 * 1024))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("DISPONIBLE"))
                .andExpect(jsonPath("$.categorie").value("permis"));
    }

    @Test
    void permis5MoPlusUnOctetEst422() throws Exception {
        Compte client = nouveauClient();
        String jeton = "Bearer " + sessions.ouvrir(client).jeton();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);

        deposer(jeton, f.numero(), "permis", "permis.pdf", new byte[5 * 1024 * 1024 + 1])
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("5 Mo")));
    }

    @Test
    void formatTxtRefuseEst422() throws Exception {
        Compte client = nouveauClient();
        String jeton = "Bearer " + sessions.ouvrir(client).jeton();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);

        deposer(jeton, f.numero(), "permis", "permis.txt",
                "texte".getBytes(StandardCharsets.US_ASCII))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(
                        org.hamcrest.Matchers.containsString("PDF, JPG ou PNG")));
    }

    @Test
    void fichierVideEst422() throws Exception {
        Compte client = nouveauClient();
        String jeton = "Bearer " + sessions.ouvrir(client).jeton();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);

        deposer(jeton, f.numero(), "permis", "vide.pdf", new byte[0])
                .andExpect(status().isUnprocessableEntity());
    }

    // ---- dépôt : contrôle d'accès ----

    @Test
    void autreClientEst403() throws Exception {
        Compte proprietaire = nouveauClient();
        FixtureAuto f = nouveauContratAuto(proprietaire, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);
        String autreJeton = "Bearer " + sessions.ouvrir(nouveauClient()).jeton();

        deposer(autreJeton, f.numero(), "permis", "permis.pdf", pdfDe(100))
                .andExpect(status().isForbidden());
        assertThat(justificatifs.findByContrat(contratsRepo.findById(f.contratId()).orElseThrow()))
                .isEmpty();
    }

    // ---- dépôt : validation catégorie et doublon ----

    @Test
    void categorieRibInconnueEst422() throws Exception {
        Compte client = nouveauClient();
        String jeton = "Bearer " + sessions.ouvrir(client).jeton();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);

        deposer(jeton, f.numero(), "rib", "rib.pdf", pdfDe(100))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void pieceDejaDeposeeEst409() throws Exception {
        Compte client = nouveauClient();
        String jeton = "Bearer " + sessions.ouvrir(client).jeton();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);

        deposer(jeton, f.numero(), "permis", "p1.pdf", pdfDe(100)).andExpect(status().isOk());
        deposer(jeton, f.numero(), "permis", "p2.pdf", pdfDe(100)).andExpect(status().isConflict());
    }

    // ---- RG5 ----

    @Test
    void rg5SansAncienneteDeuxPieces() throws Exception {
        Compte client = nouveauClient();
        String jeton = "Bearer " + sessions.ouvrir(client).jeton();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);

        mockMvc.perform(get("/v1/devis/auto/{id}/contrat/signature", f.devisAutoId())
                        .header(HttpHeaders.AUTHORIZATION, jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.justificatifsAttendus.length()").value(2))
                .andExpect(jsonPath("$.justificatifsAttendus[0]")
                        .value("Permis de conduire du conducteur principal"))
                .andExpect(jsonPath("$.justificatifsAttendus[1]")
                        .value("Carte grise du véhicule assuré"));
    }

    @Test
    void rg5AvecAncienneteDonneTroisPieces() throws Exception {
        Compte client = nouveauClient();
        String jeton = "Bearer " + sessions.ouvrir(client).jeton();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 2);

        mockMvc.perform(get("/v1/devis/auto/{id}/contrat/signature", f.devisAutoId())
                        .header(HttpHeaders.AUTHORIZATION, jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.justificatifsAttendus.length()").value(3))
                .andExpect(jsonPath("$.justificatifsAttendus[2]")
                        .value("Relevé d'information de votre précédent assureur"));
    }

    // ---- AC4 ----

    @Test
    void ac4ToutesLesPiecesDeposeesTransitionActif() throws Exception {
        Compte client = nouveauClient();
        String jeton = "Bearer " + sessions.ouvrir(client).jeton();
        // conducteur sans ancienneté → 2 pièces attendues (permis + carte_grise)
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);

        deposer(jeton, f.numero(), "permis", "permis.pdf", pdfDe(100)).andExpect(status().isOk());
        assertThat(contratsRepo.findById(f.contratId()).orElseThrow().getStatut())
                .isEqualTo("ACTIF_JUSTIFICATIFS_ATTENDUS");

        deposer(jeton, f.numero(), "carte_grise", "cg.pdf", pdfDe(100)).andExpect(status().isOk());
        assertThat(contratsRepo.findById(f.contratId()).orElseThrow().getStatut())
                .isEqualTo("ACTIF");
    }

    @Test
    void ac4UnePieceManquanteResteActifJustificatifsAttendus() throws Exception {
        Compte client = nouveauClient();
        String jeton = "Bearer " + sessions.ouvrir(client).jeton();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);

        deposer(jeton, f.numero(), "permis", "permis.pdf", pdfDe(100)).andExpect(status().isOk());

        assertThat(contratsRepo.findById(f.contratId()).orElseThrow().getStatut())
                .isEqualTo("ACTIF_JUSTIFICATIFS_ATTENDUS");
    }

    @Test
    void enAttenteEffetResteEnAttenteEffetApresDepot() throws Exception {
        Compte client = nouveauClient();
        String jeton = "Bearer " + sessions.ouvrir(client).jeton();
        FixtureAuto f = nouveauContratAuto(client, "EN_ATTENTE_EFFET", 0);
        // date_depart_relances = NULL pour EN_ATTENTE_EFFET (question PO ouverte)
        jdbc.update("UPDATE contrat SET date_depart_relances = NULL WHERE id = ?", f.contratId());

        deposer(jeton, f.numero(), "permis", "permis.pdf", pdfDe(100)).andExpect(status().isOk());

        assertThat(contratsRepo.findById(f.contratId()).orElseThrow().getStatut())
                .isEqualTo("EN_ATTENTE_EFFET");
    }

    // ---- relances : bornes des paliers ----

    @Test
    void relancesJ2AucuneRelance() {
        Compte client = nouveauClient();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);
        jdbc.update("UPDATE contrat SET date_depart_relances = NOW() - INTERVAL '2 days' WHERE id = ?",
                f.contratId());

        relances.executer();

        verify(envoi, never()).envoyer(eq(client.getEmail()), anyString(), anyList(), anyString());
        assertThat(relancesDe(f.contratId(), "J3")).isZero();
    }

    @Test
    void relancesJ3RelanceEnvoyeeEtIdempotente() {
        Compte client = nouveauClient();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);
        jdbc.update("UPDATE contrat SET date_depart_relances = NOW() - INTERVAL '3 days' WHERE id = ?", f.contratId());

        relances.executer();
        verify(envoi).envoyer(eq(client.getEmail()), eq(f.numero()), anyList(), anyString());
        assertThat(relancesDe(f.contratId(), "J3")).isEqualTo(1);

        // idempotent : 2e passage sans email supplémentaire
        clearInvocations(envoi);
        relances.executer();
        verify(envoi, never()).envoyer(eq(client.getEmail()), anyString(), anyList(), anyString());
        assertThat(relancesDe(f.contratId(), "J3")).isEqualTo(1);
    }

    @Test
    void relancesJ9ToujrsSeulementJ3() {
        Compte client = nouveauClient();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);
        jdbc.update("UPDATE contrat SET date_depart_relances = NOW() - INTERVAL '9 days' WHERE id = ?", f.contratId());
        preinsererRelance(f.contratId(), "J3");

        clearInvocations(envoi);
        relances.executer();

        verify(envoi, never()).envoyer(eq(client.getEmail()), anyString(), anyList(), anyString());
        assertThat(relancesDe(f.contratId(), "J10")).isZero();
    }

    @Test
    void relancesJ10RelanceEnvoyee() {
        Compte client = nouveauClient();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);
        jdbc.update("UPDATE contrat SET date_depart_relances = NOW() - INTERVAL '10 days' WHERE id = ?", f.contratId());
        preinsererRelance(f.contratId(), "J3");

        relances.executer();

        verify(envoi).envoyer(eq(client.getEmail()), eq(f.numero()), anyList(), anyString());
        assertThat(relancesDe(f.contratId(), "J10")).isEqualTo(1);
    }

    @Test
    void relancesJ19PasEncoreJ20() {
        Compte client = nouveauClient();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);
        jdbc.update("UPDATE contrat SET date_depart_relances = NOW() - INTERVAL '19 days' WHERE id = ?", f.contratId());
        preinsererRelance(f.contratId(), "J3");
        preinsererRelance(f.contratId(), "J10");

        clearInvocations(envoi);
        relances.executer();

        verify(envoi, never()).envoyer(eq(client.getEmail()), anyString(), anyList(), anyString());
        assertThat(relancesDe(f.contratId(), "J20")).isZero();
    }

    @Test
    void relancesJ20RelanceEnvoyee() {
        Compte client = nouveauClient();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);
        jdbc.update("UPDATE contrat SET date_depart_relances = NOW() - INTERVAL '20 days' WHERE id = ?", f.contratId());
        preinsererRelance(f.contratId(), "J3");
        preinsererRelance(f.contratId(), "J10");

        relances.executer();

        verify(envoi).envoyer(eq(client.getEmail()), eq(f.numero()), anyList(), anyString());
        assertThat(relancesDe(f.contratId(), "J20")).isEqualTo(1);
    }

    @Test
    void relancesJ29PasEncoreAlerteJ30() {
        Compte client = nouveauClient();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);
        jdbc.update("UPDATE contrat SET date_depart_relances = NOW() - INTERVAL '29 days' WHERE id = ?", f.contratId());
        preinsererRelance(f.contratId(), "J3");
        preinsererRelance(f.contratId(), "J10");
        preinsererRelance(f.contratId(), "J20");

        clearInvocations(envoi);
        relances.executer();

        verify(envoi, never()).envoyer(eq(client.getEmail()), anyString(), anyList(), anyString());
        assertThat(relancesDe(f.contratId(), "J30")).isZero();
    }

    @Test
    void relancesJ30AlerteGestionnaireEtPasEmailClient() {
        Compte client = nouveauClient();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);
        jdbc.update("UPDATE contrat SET date_depart_relances = NOW() - INTERVAL '30 days' WHERE id = ?", f.contratId());
        preinsererRelance(f.contratId(), "J3");
        preinsererRelance(f.contratId(), "J10");
        preinsererRelance(f.contratId(), "J20");

        relances.executer();

        assertThat(relancesDe(f.contratId(), "J30")).isEqualTo(1);
        verify(envoi, never()).envoyer(eq(client.getEmail()), anyString(), anyList(), anyString());
        // L'UI back-office auto (findByCompte) est hors périmètre US-69 ; seul l'enregistrement J30 est vérifié.
    }

    @Test
    void contrat40JoursBackfillAucuneRelanceEnRafale() {
        // Backfill : date_depart_relances = NOW() (pas la date de signature à -40 jours).
        // Premier passage → uniquement J+3, pas J+10/J+20/J+30 en rafale.
        Compte client = nouveauClient();
        FixtureAuto f = nouveauContratAuto(client, "ACTIF_JUSTIFICATIFS_ATTENDUS", 0);
        jdbc.update("UPDATE contrat SET signe_le = NOW() - INTERVAL '40 days', "
                + "date_depart_relances = NOW() - INTERVAL '3 days' WHERE id = ?", f.contratId());

        relances.executer();

        verify(envoi).envoyer(eq(client.getEmail()), eq(f.numero()), anyList(), anyString());
        assertThat(relancesDe(f.contratId(), "J3")).isEqualTo(1);
        assertThat(relancesDe(f.contratId(), "J10")).isZero();
        assertThat(relancesDe(f.contratId(), "J20")).isZero();
        assertThat(relancesDe(f.contratId(), "J30")).isZero();
    }

    // ---- non-régression habitation ----

    @Test
    void nonRegressionHabitationContratAvecDossierToujrsRelance() {
        // Vérifie que les contrats habitation (avec dossier_id) sont toujours traités par aRelancer()
        // après la suppression du filtre `c.dossier IS NOT NULL`.
        Compte client = nouveauClient();

        RecommandationDevis reco = new RecommandationDevis();
        reco.setReference(UUID.randomUUID());
        reco.setRemboursement("neuf");
        reco.setPriorite("prix");
        reco.setFormule("confort");
        reco.setRaisons(List.of("raison"));
        reco.setOptions(List.of());
        reco.setDateCreation(Instant.now());

        DossierSouscription dossier = new DossierSouscription();
        dossier.setCompte(client);
        dossier.setReferenceDevis(recommandations.save(reco).getReference());
        dossier.setColocataires(List.of());
        dossier.setDateCreation(Instant.now());
        DossierSouscription dossierSave = dossiers.save(dossier);

        Contrat contrat = new Contrat();
        contrat.setDossier(dossierSave);
        contrat.setNumero("HAB-NR69-" + UUID.randomUUID().toString().substring(0, 8));
        contrat.setStatut("ACTIF");
        contrat.setFranchise(new BigDecimal("150.00"));
        contrat.setCotisationMensuelle(new BigDecimal("25.00"));
        contrat.setCotisationAnnuelle(new BigDecimal("300.00"));
        contrat.setResiliationHamon(false);
        contrat.setDateEffet(LocalDate.now());
        contrat.setDateCreation(Instant.now());
        contrat.setAdresseLogement("1 rue IT");
        contrat.setCodePostal("75001");
        contrat.setVille("Paris");
        contrat.setTypeLogement("appartement");
        contrat.setSurface(40);
        contrat.setDateDepartRelances(Instant.now().minusSeconds(3 * 86400));
        contratsRepo.save(contrat);

        relances.executer();

        verify(envoi).envoyer(eq(client.getEmail()), eq(contrat.getNumero()), anyList(), anyString());
    }
}
