package net.checkconsulting.assuranceiard.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import net.checkconsulting.assuranceiard.api.service.CourrielsPrelevement;
import net.checkconsulting.assuranceiard.api.service.ScriptsDonneesTestAcces;
import net.checkconsulting.assuranceiard.api.service.facture.EcheancierService;
import net.checkconsulting.assuranceiard.api.service.facture.EnregistrementEcheances;
import net.checkconsulting.assuranceiard.api.service.facture.EnregistrementEcheances.Origine;
import net.checkconsulting.assuranceiard.api.service.prelevement.TraitementPrelevements;
import net.checkconsulting.assuranceiard.api.utils.JoursOuvres;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/** US-64 sur une vraie base : prélèvements, rejets, idempotence, rattrapage et nouvelle année d'assurance. */
@Import({TestcontainersConfiguration.class, PrelevementsIT.Horloge.class})
@SpringBootTest(properties = {
    "assurance.donnees-test.actif=true",
    "assurance.prelevements.cron=-",
    "assurance.justificatifs.dossier=target/justificatifs-prelevements"
})
class PrelevementsIT {

    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    /** Une horloge que chaque test place au jour voulu. */
    static final class HorlogeReglable extends Clock {
        private Instant maintenant = Instant.now();

        void placer(LocalDate jour) {
            maintenant = jour.atTime(10, 0).atZone(FRANCE).toInstant();
        }

        @Override
        public Instant instant() {
            return maintenant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(maintenant, zone);
        }
    }

    @TestConfiguration
    static class Horloge {
        @Bean
        @Primary
        HorlogeReglable horlogeReglable() {
            return new HorlogeReglable();
        }
    }

    @Autowired
    private HorlogeReglable horloge;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TraitementPrelevements traitement;
    @Autowired
    private EnregistrementEcheances enregistrement;
    @Autowired
    private net.checkconsulting.assuranceiard.api.service.prelevement.EcheancierALaSignature signature;
    @Autowired
    private EcheancierService echeancier;
    @Autowired
    private DonneesContratRepository donneesContrat;
    @Autowired
    private TransactionTemplate transaction;
    @MockitoBean
    private CourrielsPrelevement courriels;

    private LocalDate jourOuvre;

    @BeforeEach
    void placerUnJourOuvre() {
        jourOuvre = LocalDate.now(FRANCE);
        while (!JoursOuvres.estOuvre(jourOuvre)) {
            jourOuvre = jourOuvre.plusDays(1);
        }
        horloge.placer(jourOuvre);
    }

    private long id(String numero) {
        return jdbc.queryForObject("SELECT id FROM contrat WHERE numero = ?", Long.class, numero);
    }

    private int compter(String requete, Object... valeurs) {
        return jdbc.queryForObject(requete, Integer.class, valeurs);
    }

    private String statut(String numero) {
        return jdbc.queryForObject("SELECT statut FROM contrat WHERE numero = ?", String.class, numero);
    }

    private int prelevements(String numero) {
        return compter("SELECT COUNT(*) FROM prelevement WHERE contrat_id = ?", id(numero));
    }

    /** Une copie des contrats de recette US-64, sous un autre préfixe. */
    private void copierLaRecette(String prefixe, String immatriculation) {
        jdbc.execute(ScriptsDonneesTestAcces.lire("db/donnees-test/donnees_recette_us64.sql")
                .replace("RECETTE-US64-", prefixe)
                .replace("'US-0'", "'" + immatriculation + "'"));
    }

    @Test
    void ac3Ac4Rg4PrelevementsRejetsFacturesSansDoublon() {
        copierLaRecette("TRT-", "UA-0");

        traitement.executer();
        traitement.executer();

        for (String code : new String[] {"H05", "A10"}) {
            String numero = "AE-TRT-" + code;
            assertThat(prelevements(numero)).isEqualTo(1);
            assertThat(statut(numero)).isEqualTo("ACTIF");
            assertThat(compter("SELECT COUNT(*) FROM facture WHERE contrat_id = ?", id(numero))).isEqualTo(1);
            assertThat(compter("SELECT COUNT(*) FROM prelevement WHERE contrat_id = ? AND notifie_le IS NOT NULL",
                    id(numero))).isEqualTo(1);
        }
        for (String code : new String[] {"H10", "H15", "A05", "A15"}) {
            String numero = "AE-TRT-" + code;
            assertThat(statut(numero)).isEqualTo("IMPAYE");
            assertThat(compter("SELECT COUNT(*) FROM echeance WHERE contrat_id = ? AND statut = 'IMPAYEE'",
                    id(numero))).isEqualTo(1);
            assertThat(compter("SELECT COUNT(*) FROM facture WHERE contrat_id = ?", id(numero))).isZero();
        }
        verify(courriels, times(1)).envoyerRejet(anyString(), anyString(), contains("AE-TRT-H10"), any(), any());
        verify(courriels, times(1)).envoyerFacture(anyString(), anyString(), contains("AE-TRT-H05"), anyString(),
                any(), any(), any());

        // Un mois plus tard : provision insuffisante prélevée à nouveau, mandat révoqué plus jamais.
        LocalDate plusTard = jourOuvre.plusMonths(1).plusDays(1);
        while (!JoursOuvres.estOuvre(plusTard)) {
            plusTard = plusTard.plusDays(1);
        }
        horloge.placer(plusTard);
        traitement.executer();

        assertThat(prelevements("AE-TRT-H10")).isEqualTo(2);
        assertThat(prelevements("AE-TRT-H15")).isEqualTo(1);
        assertThat(prelevements("AE-TRT-A05")).isEqualTo(1);
    }

    @Test
    void ac2NouvelleAnneeEcheancierEnvoyeUneFois() {
        copierLaRecette("RNV-", "UB-0");
        long contrat = id("AE-RNV-H05");
        LocalDate effet = jdbc.queryForObject("SELECT date_effet FROM contrat WHERE id = ?", LocalDate.class,
                contrat);
        horloge.placer(effet.plusYears(1).minusDays(20));

        traitement.executer();
        traitement.executer();

        assertThat(compter("SELECT COUNT(*) FROM echeancier_annuel WHERE contrat_id = ? AND envoye_le IS NOT NULL",
                contrat)).isEqualTo(1);
        assertThat(compter("SELECT COUNT(*) FROM echeance WHERE contrat_id = ? AND date_echeance >= ?", contrat,
                effet.plusYears(1))).isEqualTo(12);
        verify(courriels, atLeastOnce()).envoyerEcheancier(anyString(), anyString(), any());
    }

    @Test
    void ac2LeContratDeRecetteRecoitSonEcheancierAuProchainPassage() {
        horloge.placer(LocalDate.now(FRANCE));
        copierLaRecette("NEW-", "UD-0");
        long contrat = id("AE-NEW-NVA");

        traitement.executer();

        assertThat(compter("SELECT COUNT(*) FROM echeancier_annuel WHERE contrat_id = ? AND envoye_le IS NOT NULL",
                contrat)).isEqualTo(1);
        assertThat(compter("SELECT COUNT(*) FROM echeance WHERE contrat_id = ?", contrat)).isEqualTo(24);
        verify(courriels, atLeastOnce()).envoyerEcheancier(anyString(), anyString(),
                argThat(envoi -> envoi.numeroContrat().equals("AE-NEW-NVA") && envoi.lignes().size() == 12));
    }

    @Test
    void chaqueContratDeRecetteADouzeEcheancesDontDeuxPayees() {
        copierLaRecette("DZE-", "UE-0");

        for (String code : new String[] {"H05", "H10", "H15", "A05", "A10", "A15"}) {
            long contrat = id("AE-DZE-" + code);
            assertThat(compter("SELECT COUNT(*) FROM echeance WHERE contrat_id = ?", contrat)).isEqualTo(12);
            assertThat(compter("SELECT COUNT(*) FROM echeance WHERE contrat_id = ? AND statut = 'PAYEE'", contrat))
                    .isEqualTo(2);
            assertThat(compter("SELECT COUNT(*) FROM echeance e JOIN contrat c ON c.id = e.contrat_id "
                    + "WHERE c.id = ? AND e.date_echeance = c.date_effet", contrat)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT SUM(montant_ttc) FROM echeance WHERE contrat_id = ?",
                    java.math.BigDecimal.class, contrat))
                    .isEqualByComparingTo(code.startsWith("H") ? "222.00" : "504.00");
        }
    }

    @Test
    void decisionPoALaSignatureLEcheancierEnvoyeRegroupeLeMoisNonPreleve() {
        copierLaRecette("PO-", "UF-0");
        long contrat = id("AE-PO-H05");
        jdbc.update("DELETE FROM echeancier_annuel WHERE contrat_id = ?", contrat);
        jdbc.update("DELETE FROM echeance WHERE contrat_id = ?", contrat);
        // Effet au prochain 5 du mois, signé deux jours avant : le prélèvement du premier mois tombe à moins de 14 jours.
        LocalDate effet = jourOuvre.withDayOfMonth(5);
        while (!effet.isAfter(jourOuvre)) {
            effet = effet.plusMonths(1);
        }
        jdbc.update("UPDATE contrat SET date_effet = ?, signe_le = ? WHERE id = ?", effet, effet.minusDays(2),
                contrat);

        signature.apresSignature(contrat);

        verify(courriels).envoyerEcheancier(anyString(), anyString(), argThat(envoi ->
                envoi.numeroContrat().equals("AE-PO-H05") && envoi.lignes().size() == 11
                        && envoi.lignes().getFirst().montantTtc().compareTo(new java.math.BigDecimal("37.00")) == 0));
        assertThat(jdbc.queryForObject("SELECT SUM(montant_ttc) FROM echeance WHERE contrat_id = ?",
                java.math.BigDecimal.class, contrat)).isEqualByComparingTo("222.00");

        // La facture de cette échéance regroupée couvre depuis la date d'effet, sur les deux mois.
        LocalDate preleve = effet.plusMonths(1);
        while (!JoursOuvres.estOuvre(preleve)) {
            preleve = preleve.plusDays(1);
        }
        horloge.placer(preleve);
        traitement.executer();

        assertThat(compter("SELECT COUNT(*) FROM facture WHERE contrat_id = ? AND montant_ttc = 37.00 "
                + "AND periode_debut = ? AND periode_fin = ?", contrat, effet,
                effet.plusMonths(2).minusDays(1))).isEqualTo(1);
    }

    @Test
    void rg5ContrasSuspenduEtResilieSontIgnores() {
        copierLaRecette("EXC-", "UH-0");
        jdbc.update("UPDATE contrat SET statut = 'SUSPENDU' WHERE numero = ?", "AE-EXC-H05");
        jdbc.update("UPDATE contrat SET statut = 'RESILIE' WHERE numero = ?", "AE-EXC-A10");

        traitement.executer();

        assertThat(prelevements("AE-EXC-H05")).isZero();
        assertThat(prelevements("AE-EXC-A10")).isZero();
    }

    @Test
    void decisionPoLeContratDeRecetteRegroupeEstPreleveEtFactureSurDeuxMois() {
        copierLaRecette("GR-", "UG-0");
        long contrat = id("AE-GR-GRP");
        LocalDate effet = jdbc.queryForObject("SELECT date_effet FROM contrat WHERE id = ?", LocalDate.class,
                contrat);
        LocalDate premiere = effet.plusMonths(1).withDayOfMonth(5);
        assertThat(compter("SELECT COUNT(*) FROM echeance WHERE contrat_id = ?", contrat)).isEqualTo(11);
        assertThat(jdbc.queryForObject("SELECT SUM(montant_ttc) FROM echeance WHERE contrat_id = ?",
                java.math.BigDecimal.class, contrat)).isEqualByComparingTo("222.00");

        traitement.executer();

        assertThat(compter("SELECT COUNT(*) FROM facture WHERE contrat_id = ? AND montant_ttc = 37.00 "
                + "AND periode_debut = ? AND periode_fin = ?", contrat, effet,
                premiere.plusMonths(1).minusDays(1))).isEqualTo(1);
        assertThat(statut("AE-GR-GRP")).isEqualTo("ACTIF");
    }

    @Test
    void ac5Ac6RattrapageSansPrelevementNiEmailEtAffichageInchange() {
        copierLaRecette("RAT-", "UC-0");
        for (String code : new String[] {"H05", "A10"}) {
            long contrat = id("AE-RAT-" + code);
            jdbc.update("DELETE FROM echeancier_annuel WHERE contrat_id = ?", contrat);
            // Comme avant US-64 : rien en base pour l'habitation, des échéances passées payées en auto.
            if (code.startsWith("H")) {
                jdbc.update("DELETE FROM echeance WHERE contrat_id = ?", contrat);
                jdbc.update("UPDATE contrat SET signe_le = date_effet - 20 WHERE id = ?", contrat);
            } else {
                jdbc.update("UPDATE echeance SET statut = 'PAYEE' WHERE contrat_id = ? AND date_echeance < ?",
                        contrat, jourOuvre);
            }
            var avant = transaction.execute(etat -> echeancier.de("ACTIF", donneesContrat.lire(contrat)
                    .orElseThrow()));

            enregistrement.enregistrer(contrat, Origine.RATTRAPAGE);
            enregistrement.enregistrer(contrat, Origine.RATTRAPAGE);

            var apres = transaction.execute(etat -> echeancier.de("ACTIF", donneesContrat.lire(contrat)
                    .orElseThrow()));
            assertThat(apres).isEqualTo(avant);
            assertThat(compter("SELECT COUNT(*) FROM echeance WHERE contrat_id = ?", contrat))
                    .isEqualTo(apres.echeances().size());
            assertThat(prelevements("AE-RAT-" + code)).isZero();
        }
        verify(courriels, never()).envoyerEcheancier(anyString(), anyString(), any());
    }
}
