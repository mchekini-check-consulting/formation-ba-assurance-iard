package net.checkconsulting.assuranceiard.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import net.checkconsulting.assuranceiard.api.model.AccesRefuse;
import net.checkconsulting.assuranceiard.api.repository.AccesRefuseRepository;
import net.checkconsulting.assuranceiard.api.repository.CompteRepository;
import net.checkconsulting.assuranceiard.api.securite.MotifRefus;
import net.checkconsulting.assuranceiard.api.securite.TypeRessource;
import net.checkconsulting.assuranceiard.api.service.ConservationDevisAutoService;
import net.checkconsulting.assuranceiard.api.service.DonneesRecetteUs68;
import net.checkconsulting.assuranceiard.api.service.SessionService;
import net.checkconsulting.assuranceiard.api.utils.EcheanceAnnuelle;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * US-68 sur une vraie base, avec les données de recette (compte Sophie et compte Paul) : Mes devis, détail, PDF, accès
 * refusé à un autre client, purge RGPD, script de recette rejouable, non-régression des devis habitation.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = {
    "assurance.donnees-test.actif=true",
    "assurance.justificatifs.dossier=target/justificatifs-donnees-test-us68"
})
@AutoConfigureMockMvc
class DevisAutoClientIT {

    private static final String SOPHIE = "test.us68@assureasy.fr";
    private static final String PAUL = "test.us68.autre@assureasy.fr";
    private static final String CHEMIN = "/devis/auto-enregistres";
    private static final String MARQUEUR = "Recette US-68 : ";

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
    private AccesRefuseRepository journal;

    @Autowired
    private ConservationDevisAutoService conservation;

    @Autowired
    private DonneesRecetteUs68 donneesRecette;

    private String jeton(String email) {
        return transaction.execute(etat ->
                "Bearer " + sessionService.ouvrir(comptes.findByEmail(email).orElseThrow()).jeton());
    }

    private long compteId(String email) {
        return jdbc.queryForObject("SELECT id FROM compte WHERE email = ?", Long.class, email);
    }

    private long idDuDevis(String cas) {
        return jdbc.queryForObject("SELECT id FROM devis_auto WHERE ancien_assureur = ?", Long.class, MARQUEUR + cas);
    }

    private int compter(String requete, Object... parametres) {
        Integer total = jdbc.queryForObject(requete, Integer.class, parametres);
        return total == null ? 0 : total;
    }

    private static String texte(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    @Test
    void ac1EtAc2MesDevisMontreLesDevisAutoDeSophieEtSeulementLesSiens() throws Exception {
        mockMvc.perform(get(CHEMIN).header(HttpHeaders.AUTHORIZATION, jeton(SOPHIE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.marque == 'Peugeot')].modele").value("208"))
                .andExpect(jsonPath("$[?(@.marque == 'Peugeot')].formule").value("Intermédiaire"))
                .andExpect(jsonPath("$[?(@.marque == 'Peugeot')].prixMensuel").value(39.9))
                .andExpect(jsonPath("$[?(@.marque == 'Peugeot')].expire").value(false))
                .andExpect(jsonPath("$[?(@.marque == 'Citroën')].expire").value(true))
                .andExpect(jsonPath("$[?(@.marque == 'Toyota')].devenuContrat").value(true))
                .andExpect(jsonPath("$[?(@.marque == 'Toyota')].numeroContrat").value("AE-RECETTE-US68-A"))
                .andExpect(jsonPath("$[?(@.marque == 'Toyota')].expire").value(false))
                .andExpect(jsonPath("$[?(@.marque == 'Dacia')]").isEmpty());

        mockMvc.perform(get(CHEMIN).header(HttpHeaders.AUTHORIZATION, jeton(PAUL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].marque").value("Dacia"));
    }

    @Test
    void ac3EtAc4DetailEtPdfDuDevisDeSophie() throws Exception {
        long id = idDuDevis("VALIDE");
        String jeton = jeton(SOPHIE);

        mockMvc.perform(get(CHEMIN + "/" + id).header(HttpHeaders.AUTHORIZATION, jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicule.marque").value("Peugeot"))
                .andExpect(jsonPath("$.conducteur.nom").value("Sophie Leroy"))
                .andExpect(jsonPath("$.conducteur.bonusMalus").value(0.8))
                .andExpect(jsonPath("$.conducteur.dateNaissance").doesNotExist())
                .andExpect(jsonPath("$.formule").value("Intermédiaire"))
                .andExpect(jsonPath("$.options.length()").value(2))
                .andExpect(jsonPath("$.franchise").value("400 € (selon votre formule)"))
                .andExpect(jsonPath("$.prixMensuel").value(39.9))
                .andExpect(jsonPath("$.prixAnnuel").value(478.8));

        MvcResult resultat = mockMvc.perform(get(CHEMIN + "/" + id + "/pdf").header(HttpHeaders.AUTHORIZATION, jeton))
                .andExpect(status().isOk())
                .andReturn();
        String contenu = texte(resultat.getResponse().getContentAsByteArray());
        assertThat(contenu).contains("Leroy", "Peugeot 208", "Formule Intermédiaire", "39,90", "478,80",
                "Ce document n'est pas un contrat d'assurance.").doesNotContain("1990");
    }

    @Test
    void us04UnAutreClientEstRefuseEtLeRefusEstTrace() throws Exception {
        long idDeSophie = idDuDevis("VALIDE");
        long idDePaul = idDuDevis("AUTRE");
        long paul = compteId(PAUL);
        long avant = refusDe(paul).size();

        for (String route : List.of(CHEMIN + "/" + idDeSophie, CHEMIN + "/" + idDeSophie + "/pdf")) {
            mockMvc.perform(get(route).header(HttpHeaders.AUTHORIZATION, jeton(PAUL))).andExpect(status().isForbidden());
        }
        mockMvc.perform(get(CHEMIN + "/" + idDePaul).header(HttpHeaders.AUTHORIZATION, jeton(SOPHIE)))
                .andExpect(status().isForbidden());

        List<AccesRefuse> refus = refusDe(paul);
        assertThat(refus).hasSize((int) avant + 2);
        assertThat(refus.getLast().getRessource()).isEqualTo(TypeRessource.DEVIS_AUTO);
        assertThat(refus.getLast().getMotif()).isEqualTo(MotifRefus.PAS_PROPRIETAIRE);
        assertThat(refus.getLast().getIdentifiant()).isEqualTo(String.valueOf(idDeSophie));
    }

    private List<AccesRefuse> refusDe(long compteId) {
        return journal.findAll().stream().filter(ligne -> Long.valueOf(compteId).equals(ligne.getCompteId()))
                .sorted((a, b) -> Long.compare(a.getId(), b.getId())).toList();
    }

    @Test
    void unDevisInexistantRepond404() throws Exception {
        mockMvc.perform(get(CHEMIN + "/987654321").header(HttpHeaders.AUTHORIZATION, jeton(SOPHIE)))
                .andExpect(status().isNotFound());
    }

    @Test
    void sansSessionLAccesEstRefuse() throws Exception {
        mockMvc.perform(get(CHEMIN)).andExpect(status().isUnauthorized());
    }

    @Test
    void ac6LesDevisHabitationDeSophieSontInchanges() throws Exception {
        mockMvc.perform(get("/devis/enregistres").header(HttpHeaders.AUTHORIZATION, jeton(SOPHIE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.adresse == 'Recette US-68 habitation valide')].expire").value(false))
                .andExpect(jsonPath("$[?(@.adresse == 'Recette US-68 habitation expiré')].expire").value(true))
                .andExpect(jsonPath("$[0].dateCreation").exists());
    }

    @Test
    void lePurgeSupprimeLeDevisEtSesDonneesLieesMaisPasCeQuiSertAUnContrat() {
        donneesRecette.run(null);
        long purge = idDuDevis("PURGE");
        long vehicule = jdbc.queryForObject("SELECT vehicule_id FROM devis_auto WHERE id = ?", Long.class, purge);
        long conducteur = jdbc.queryForObject("SELECT conducteur_id FROM devis_auto WHERE id = ?", Long.class, purge);
        long partage = idDuDevis("PURGE PARTAGE");
        long contratVehicule = jdbc.queryForObject(
                "SELECT vehicule_id FROM contrat WHERE numero = 'AE-RECETTE-US68-A'", Long.class);
        long contratConducteur = jdbc.queryForObject(
                "SELECT conducteur_principal_id FROM contrat WHERE numero = 'AE-RECETTE-US68-A'", Long.class);
        long devisContrat = idDuDevis("CONTRAT");
        long valide = idDuDevis("VALIDE");
        long expire = idDuDevis("EXPIRE");

        int supprimes = conservation.supprimerSansContactDepuis3Ans(Instant.now());

        assertThat(supprimes).isGreaterThanOrEqualTo(2);
        assertThat(compter("SELECT COUNT(*) FROM devis_auto WHERE id IN (?, ?)", purge, partage)).isZero();
        assertThat(compter("SELECT COUNT(*) FROM souscripteur_auto WHERE devis_auto_id = ?", purge)).isZero();
        assertThat(compter("SELECT COUNT(*) FROM vehicule WHERE id = ?", vehicule)).isZero();
        assertThat(compter("SELECT COUNT(*) FROM conducteur WHERE id = ?", conducteur)).isZero();

        assertThat(compter("SELECT COUNT(*) FROM vehicule WHERE id = ?", contratVehicule)).isEqualTo(1);
        assertThat(compter("SELECT COUNT(*) FROM conducteur WHERE id = ?", contratConducteur)).isEqualTo(1);
        assertThat(compter("SELECT COUNT(*) FROM contrat WHERE numero = 'AE-RECETTE-US68-A'")).isEqualTo(1);
        assertThat(compter("SELECT COUNT(*) FROM devis_auto WHERE id IN (?, ?, ?)", devisContrat, valide, expire))
                .isEqualTo(3);
        assertThat(compter("SELECT COUNT(*) FROM souscripteur_auto WHERE devis_auto_id = ?", devisContrat))
                .isEqualTo(1);
    }

    @Test
    void lePurgeSupprimeAussiLeDevisEnregistreEtLesOptionsDUnDevisAutoHistorique() {
        long compte = compteId(SOPHIE);
        long devisEnregistre = jdbc.queryForObject("""
                INSERT INTO devis_enregistre (compte_id, produit, statut_devis, date_creation, date_fin_validite,
                                              date_dernier_contact)
                VALUES (?, 'AUTO', 'RECAP_VALIDE', NOW() - INTERVAL '4 years', CURRENT_DATE - 1400,
                        NOW() - INTERVAL '4 years')
                RETURNING id""", Long.class, compte);
        jdbc.update("INSERT INTO devis_option (devis_id, code_option, prix_mensuel_ttc) VALUES (?, 'RC', 12.00)",
                devisEnregistre);
        long vehicule = jdbc.queryForObject("""
                INSERT INTO vehicule (marque, modele, energie, source) VALUES ('Fiat', 'Panda', 'ESSENCE', 'PLAQUE')
                RETURNING id""", Long.class);
        long conducteur = jdbc.queryForObject(
                "INSERT INTO conducteur (est_souscripteur) VALUES (TRUE) RETURNING id", Long.class);
        jdbc.update("""
                INSERT INTO devis_auto (devis_id, vehicule_id, conducteur_id, date_creation, date_modification)
                VALUES (?, ?, ?, NOW() - INTERVAL '4 years', NOW() - INTERVAL '4 years')""",
                devisEnregistre, vehicule, conducteur);

        conservation.supprimerSansContactDepuis3Ans(Instant.now());

        assertThat(compter("SELECT COUNT(*) FROM devis_enregistre WHERE id = ?", devisEnregistre)).isZero();
        assertThat(compter("SELECT COUNT(*) FROM devis_option WHERE devis_id = ?", devisEnregistre)).isZero();
        assertThat(compter("SELECT COUNT(*) FROM vehicule WHERE id = ?", vehicule)).isZero();
        assertThat(compter("SELECT COUNT(*) FROM conducteur WHERE id = ?", conducteur)).isZero();
    }

    @Test
    void lePurgeNeToucheJamaisUnDevisDevenuContratMemeTresAncien() {
        donneesRecette.run(null);
        long devisContrat = idDuDevis("CONTRAT");
        jdbc.update("UPDATE devis_auto SET date_modification = NOW() - INTERVAL '10 years' WHERE id = ?", devisContrat);

        conservation.supprimerSansContactDepuis3Ans(Instant.now());

        assertThat(compter("SELECT COUNT(*) FROM devis_auto WHERE id = ?", devisContrat)).isEqualTo(1);
        jdbc.update("UPDATE devis_auto SET date_modification = NOW() - INTERVAL '12 days' WHERE id = ?", devisContrat);
    }

    private void verifierContratSigneNormalement() {
        long contrat = jdbc.queryForObject("SELECT id FROM contrat WHERE numero = 'AE-RECETTE-US68-A'", Long.class);
        int jour = compter("SELECT jour_prelevement FROM contrat WHERE id = ?", contrat);
        assertThat(jour).isIn(5, 10, 15);
        assertThat(compter("SELECT EXTRACT(DAY FROM date_effet)::INT FROM contrat WHERE id = ?", contrat))
                .isEqualTo(jour);
        assertThat(compter("""
                SELECT m.jour_prelevement FROM mandat_sepa m JOIN contrat c ON c.mandat_sepa_id = m.id
                WHERE c.id = ?""", contrat)).isEqualTo(jour);
        // 12 échéances de l'année d'assurance, toutes un 5, 10 ou 15, mensuelles, 28,40 € TTC chacune.
        assertThat(compter("SELECT COUNT(*) FROM echeance WHERE contrat_id = ?", contrat)).isEqualTo(12);
        assertThat(compter("SELECT COUNT(*) FROM echeance WHERE contrat_id = ? AND EXTRACT(DAY FROM date_echeance) = ?",
                contrat, jour)).isEqualTo(12);
        assertThat(compter("SELECT COUNT(DISTINCT date_echeance) FROM echeance WHERE contrat_id = ?", contrat))
                .isEqualTo(12);
        assertThat(compter("SELECT COUNT(*) FROM echeance WHERE contrat_id = ? AND montant_ttc = 28.40", contrat))
                .isEqualTo(12);
        assertThat(compter("""
                SELECT COUNT(*) FROM echeance WHERE contrat_id = ?
                AND statut = CASE WHEN date_echeance <= CURRENT_DATE THEN 'PAYEE' ELSE 'A_VENIR' END""", contrat))
                .isEqualTo(12);
        assertThat(compter("SELECT COUNT(*) FROM echeance WHERE contrat_id = ? AND date_echeance = "
                + "(SELECT date_effet FROM contrat WHERE id = ?)", contrat, contrat)).isEqualTo(1);
        verifierFactures(contrat);
        assertThat(compter("SELECT COUNT(*) FROM echeancier_annuel WHERE contrat_id = ? AND origine = 'SIGNATURE'",
                contrat)).isEqualTo(1);
        // Le contrat est signé avant son effet, et son devis avant sa signature.
        assertThat(compter("SELECT COUNT(*) FROM contrat WHERE id = ? AND signe_le::DATE < date_effet", contrat))
                .isEqualTo(1);
        assertThat(compter("""
                SELECT COUNT(*) FROM contrat c JOIN devis_auto d ON d.id = c.devis_auto_id
                WHERE c.id = ? AND d.date_creation < c.signe_le""", contrat)).isEqualTo(1);
        // Sur le tableau de bord, la prochaine échéance est donc elle aussi un 5, un 10 ou un 15.
        LocalDate effet = jdbc.queryForObject("SELECT date_effet FROM contrat WHERE id = ?", LocalDate.class, contrat);
        assertThat(EcheanceAnnuelle.prochaine(effet, null, LocalDate.now()).getDayOfMonth()).isEqualTo(jour);
    }

    /** Une facture par échéance payée, comme après un prélèvement accepté ; aucune pour les échéances à venir. */
    private void verifierFactures(long contrat) {
        assertThat(compter("SELECT COUNT(*) FROM echeance WHERE contrat_id = ? AND statut = 'PAYEE'", contrat))
                .isEqualTo(3);
        assertThat(compter("SELECT COUNT(*) FROM facture WHERE contrat_id = ?", contrat)).isEqualTo(3);
        assertThat(compter("""
                SELECT COUNT(*) FROM facture f JOIN echeance e ON e.contrat_id = f.contrat_id
                  AND e.date_echeance = f.periode_debut AND e.statut = 'PAYEE'
                WHERE f.contrat_id = ? AND f.periode_fin = f.periode_debut + INTERVAL '1 month' - INTERVAL '1 day'
                  AND f.montant_ttc = e.montant_ttc AND f.montant_ht = 24.07 AND f.taxe = 4.33
                  AND f.montant_ttc = f.montant_ht + f.taxe""", contrat)).isEqualTo(3);
        assertThat(compter("""
                SELECT COUNT(*) FROM facture f JOIN document d ON d.id = f.document_id
                WHERE f.contrat_id = ? AND d.type = 'FACTURE' AND d.reference = f.numero AND d.contrat_id = f.contrat_id
                  AND f.numero ~ '^FAC-2026-[0-9]{6}
        donneesRecette.run(null);

        verifierContratSigneNormalement();
    }

    @Test
    void unContratChargeAvantLaCorrectionEstRemisEnEtatSansEtreRecree() {
        donneesRecette.run(null);
        long contrat = jdbc.queryForObject("SELECT id FROM contrat WHERE numero = 'AE-RECETTE-US68-A'", Long.class);
        jdbc.update("DELETE FROM echeancier_annuel WHERE contrat_id = ?", contrat);
        jdbc.update("DELETE FROM echeance WHERE contrat_id = ?", contrat);
        jdbc.update("UPDATE contrat SET date_effet = DATE '2026-11-27', jour_prelevement = 5 WHERE id = ?", contrat);
        // État réel d'une base locale : l'application a créé un échéancier de « rattrapage » (effet un 27, 12 échéances).
        jdbc.update("INSERT INTO echeancier_annuel (contrat_id, debut_annee, origine) VALUES (?, DATE '2026-11-27', "
                + "'RATTRAPAGE')", contrat);
        jdbc.update("""
                INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut)
                SELECT ?, DATE '2026-12-05' + MAKE_INTERVAL(months => n), 21.40, 7.00, 28.40, 'A_VENIR'
                FROM GENERATE_SERIES(0, 11) AS n""", contrat);

        donneesRecette.run(null);
        donneesRecette.run(null);

        verifierContratSigneNormalement();
        assertThat(compter("SELECT COUNT(*) FROM contrat WHERE numero = 'AE-RECETTE-US68-A'")).isEqualTo(1);
    }

    @Test
    void lesFacturesManquantesSontAjouteesSurUneBaseDejaChargeeSansDoublon() {
        donneesRecette.run(null);
        long contrat = jdbc.queryForObject("SELECT id FROM contrat WHERE numero = 'AE-RECETTE-US68-A'", Long.class);
        jdbc.update("UPDATE facture SET document_id = NULL WHERE contrat_id = ?", contrat);
        jdbc.update("DELETE FROM document WHERE contrat_id = ? AND type = 'FACTURE'", contrat);
        jdbc.update("DELETE FROM facture WHERE contrat_id = ?", contrat);
        jdbc.update("UPDATE echeance SET montant_ht = 21.40, taxe = 7.00 WHERE contrat_id = ?", contrat);

        donneesRecette.run(null);
        donneesRecette.run(null);

        verifierFactures(contrat);
        assertThat(compter("SELECT COUNT(*) FROM echeance WHERE contrat_id = ? AND montant_ht = 24.07 AND taxe = 4.33",
                contrat)).isEqualTo(12);
    }

    @Test
    void leScriptDeRecetteEstRejouableSansDoublon() {
        donneesRecette.run(null);
        donneesRecette.run(null);

        for (String cas : List.of("VALIDE", "EXPIRE", "CONTRAT", "AUTRE")) {
            assertThat(compter("SELECT COUNT(*) FROM devis_auto WHERE ancien_assureur = ?", MARQUEUR + cas))
                    .as(cas).isEqualTo(1);
        }
        assertThat(compter("SELECT COUNT(*) FROM contrat WHERE numero = 'AE-RECETTE-US68-A'")).isEqualTo(1);
        assertThat(compter("SELECT COUNT(*) FROM compte WHERE email IN (?, ?)", SOPHIE, PAUL)).isEqualTo(2);
        assertThat(compter("SELECT COUNT(*) FROM devis_enregistre WHERE adresse LIKE 'Recette US-68 habitation%'"))
                .isEqualTo(2);
    }
}
""", contrat)).isEqualTo(3);
        assertThat(compter("SELECT COUNT(DISTINCT numero) FROM facture WHERE contrat_id = ?", contrat)).isEqualTo(3);
    }

    @Test
    void leContratDeRecetteEstCommeUnContratSigneNormalement() {
        donneesRecette.run(null);

        verifierContratSigneNormalement();
    }

    @Test
    void unContratChargeAvantLaCorrectionEstRemisEnEtatSansEtreRecree() {
        donneesRecette.run(null);
        long contrat = jdbc.queryForObject("SELECT id FROM contrat WHERE numero = 'AE-RECETTE-US68-A'", Long.class);
        jdbc.update("DELETE FROM echeancier_annuel WHERE contrat_id = ?", contrat);
        jdbc.update("DELETE FROM echeance WHERE contrat_id = ?", contrat);
        jdbc.update("UPDATE contrat SET date_effet = DATE '2026-11-27', jour_prelevement = 5 WHERE id = ?", contrat);
        // État réel d'une base locale : l'application a créé un échéancier de « rattrapage » (effet un 27, 12 échéances).
        jdbc.update("INSERT INTO echeancier_annuel (contrat_id, debut_annee, origine) VALUES (?, DATE '2026-11-27', "
                + "'RATTRAPAGE')", contrat);
        jdbc.update("""
                INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut)
                SELECT ?, DATE '2026-12-05' + MAKE_INTERVAL(months => n), 21.40, 7.00, 28.40, 'A_VENIR'
                FROM GENERATE_SERIES(0, 11) AS n""", contrat);

        donneesRecette.run(null);
        donneesRecette.run(null);

        verifierContratSigneNormalement();
        assertThat(compter("SELECT COUNT(*) FROM contrat WHERE numero = 'AE-RECETTE-US68-A'")).isEqualTo(1);
    }

    @Test
    void leScriptDeRecetteEstRejouableSansDoublon() {
        donneesRecette.run(null);
        donneesRecette.run(null);

        for (String cas : List.of("VALIDE", "EXPIRE", "CONTRAT", "AUTRE")) {
            assertThat(compter("SELECT COUNT(*) FROM devis_auto WHERE ancien_assureur = ?", MARQUEUR + cas))
                    .as(cas).isEqualTo(1);
        }
        assertThat(compter("SELECT COUNT(*) FROM contrat WHERE numero = 'AE-RECETTE-US68-A'")).isEqualTo(1);
        assertThat(compter("SELECT COUNT(*) FROM compte WHERE email IN (?, ?)", SOPHIE, PAUL)).isEqualTo(2);
        assertThat(compter("SELECT COUNT(*) FROM devis_enregistre WHERE adresse LIKE 'Recette US-68 habitation%'"))
                .isEqualTo(2);
    }
}
