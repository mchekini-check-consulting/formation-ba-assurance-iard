package net.checkconsulting.assuranceiard.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.model.MandatSepa;
import net.checkconsulting.assuranceiard.api.model.Profil;
import net.checkconsulting.assuranceiard.api.model.RecommandationDevis;
import net.checkconsulting.assuranceiard.api.repository.CompteRepository;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DossierSouscriptionRepository;
import net.checkconsulting.assuranceiard.api.repository.MandatSepaRepository;
import net.checkconsulting.assuranceiard.api.repository.ProcedureImpayes;
import net.checkconsulting.assuranceiard.api.repository.RecommandationDevisRepository;
import net.checkconsulting.assuranceiard.api.service.SessionService;
import net.checkconsulting.assuranceiard.api.service.impaye.EtapesImpaye;
import net.checkconsulting.assuranceiard.api.service.impaye.SmtpEnvoiMiseEnDemeure;
import net.checkconsulting.assuranceiard.api.service.impaye.SmtpEnvoiRegularisationImpaye;
import net.checkconsulting.assuranceiard.api.service.impaye.SmtpEnvoiRelanceImpaye;
import net.checkconsulting.assuranceiard.api.service.impaye.SmtpEnvoiResiliationImpaye;
import net.checkconsulting.assuranceiard.api.service.impaye.SmtpEnvoiSuspensionImpaye;
import net.checkconsulting.assuranceiard.api.service.impaye.TraitementImpayes;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** US-65 sur une vraie base : procédure d'impayé, idempotence, régularisation et rattrapage. */
@Import({TestcontainersConfiguration.class, ImpayeIT.Horloge.class})
@SpringBootTest(properties = {
    "assurance.donnees-test.actif=true",
    "assurance.impayes.cron=-",
    "assurance.prelevements.cron=-",
    "assurance.relances-pieces.cron=-",
    "assurance.documents.reprise.active=false",
    "assurance.sinistres.purge.delai-initial=PT24H",
    "assurance.justificatifs.dossier=target/justificatifs-impayes"
})
@AutoConfigureMockMvc
class ImpayeIT {

    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    static final class HorlogeReglable extends Clock {
        private Instant maintenant = Instant.now();

        void placer(LocalDate jour) {
            maintenant = jour.atTime(10, 0).atZone(FRANCE).toInstant();
        }

        @Override public Instant instant() { return maintenant; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(maintenant, zone); }
    }

    @TestConfiguration
    static class Horloge {
        @Bean @Primary
        HorlogeReglable horlogeReglable() { return new HorlogeReglable(); }
    }

    @Autowired private HorlogeReglable horloge;
    @Autowired private TraitementImpayes traitement;
    @Autowired private EtapesImpaye etapes;
    @Autowired private ProcedureImpayes procedures;
    @Autowired private CompteRepository comptes;
    @Autowired private RecommandationDevisRepository recommandations;
    @Autowired private DossierSouscriptionRepository dossiers;
    @Autowired private MandatSepaRepository mandats;
    @Autowired private ContratRepository contrats;
    @Autowired private SessionService sessions;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mockMvc;

    @MockitoBean private SmtpEnvoiRelanceImpaye mailRelance;
    @MockitoBean private SmtpEnvoiMiseEnDemeure mailMiseEnDemeure;
    @MockitoBean private SmtpEnvoiSuspensionImpaye mailSuspension;
    @MockitoBean private SmtpEnvoiResiliationImpaye mailResiliation;
    @MockitoBean private SmtpEnvoiRegularisationImpaye mailRegularisation;

    // ------------------------------------------------- helpers --------------------------------------------------

    private record DonneesTest(Compte compte, Contrat contrat) {}

    private DonneesTest creerContratImpaye(LocalDate dateEcheance) {
        return creerContrat("IMPAYE", dateEcheance, new BigDecimal("42.00"));
    }

    private DonneesTest creerContrat(String statut, LocalDate dateEcheance, BigDecimal montant) {
        Compte compte = new Compte();
        compte.setEmail(UUID.randomUUID() + "@impaye-it.fr");
        compte.setMotDePasseHash("hash");
        compte.setProfil(Profil.ASSURE);
        compte.setPrenom("Test");
        compte.setNom("Impaye");
        comptes.save(compte);

        RecommandationDevis reco = new RecommandationDevis();
        reco.setReference(UUID.randomUUID());
        reco.setRemboursement("neuf");
        reco.setPriorite("prix");
        reco.setFormule("confort");
        reco.setRaisons(List.of("test"));
        reco.setOptions(List.of());
        reco.setDateCreation(Instant.now());
        recommandations.save(reco);

        DossierSouscription dossier = new DossierSouscription();
        dossier.setCompte(compte);
        dossier.setReferenceDevis(reco.getReference());
        dossier.setColocataires(List.of());
        dossier.setDateCreation(Instant.now());
        dossiers.save(dossier);

        MandatSepa mandat = new MandatSepa();
        mandat.setDossier(dossier);
        mandat.setCompteId(compte.getId());
        mandat.setRum("AE-IT65-" + UUID.randomUUID().toString().substring(0, 8));
        mandat.setDateCreation(Instant.now());
        mandat.setDateSignature(Instant.now().minus(90, ChronoUnit.DAYS));
        mandats.save(mandat);

        Contrat contrat = new Contrat();
        contrat.setDossier(dossier);
        contrat.setNumero("AE-IT65-" + UUID.randomUUID().toString().substring(0, 8));
        contrat.setStatut(statut);
        contrat.setFranchise(new BigDecimal("300.00"));
        contrat.setCotisationMensuelle(new BigDecimal("42.00"));
        contrat.setCotisationAnnuelle(new BigDecimal("504.00"));
        contrat.setResiliationHamon(false);
        contrat.setDateEffet(LocalDate.now().minusMonths(3));
        contrat.setAdresseLogement("1 rue des Tests IT");
        contrat.setCodePostal("75001");
        contrat.setVille("Paris");
        contrat.setTypeLogement("appartement");
        contrat.setSurface(40);
        contrat.setDateCreation(Instant.now());
        contrat.setSigneLe(Instant.now().minus(90, ChronoUnit.DAYS));
        contrats.save(contrat);

        if (dateEcheance != null) {
            jdbc.update("INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut) " +
                    "VALUES (?, ?, 31.58, 10.42, ?, 'IMPAYEE')", contrat.getId(), dateEcheance, montant);
        }
        return new DonneesTest(compte, contrat);
    }

    private String statut(String numero) {
        return jdbc.queryForObject("SELECT statut FROM contrat WHERE numero = ?", String.class, numero);
    }

    // ------------------------------------------------- tests ----------------------------------------------------

    @Test
    void scenarioPrincipalRelanceProgressionComplete() {
        LocalDate j0 = LocalDate.now(FRANCE);
        horloge.placer(j0);
        DonneesTest dt = creerContratImpaye(j0.minusDays(11));
        long contratId = dt.contrat().getId();

        // J0 : relance
        TraitementImpayes.Bilan b0 = traitement.executer(j0);
        assertThat(b0.relances).isGreaterThanOrEqualTo(1);
        assertThat(procedures.activeParContrat(contratId)).isPresent();
        verify(mailRelance, atLeastOnce()).envoyer(anyString(), anyString(),
                contains(dt.contrat().getNumero()), any(BigDecimal.class), anyString());

        // J1 : mise en demeure (echéance j0-11, relance j0 → eligible dès j0+1)
        LocalDate j1 = j0.plusDays(1);
        horloge.placer(j1);
        TraitementImpayes.Bilan b1 = traitement.executer(j1);
        assertThat(b1.miseEnDemeure).isGreaterThanOrEqualTo(1);
        assertThat(procedures.activeParContrat(contratId).orElseThrow().getMiseEnDemeureLe()).isNotNull();
        verify(mailMiseEnDemeure, atLeastOnce()).envoyer(anyString(), anyString(), anyString(),
                any(BigDecimal.class), any(LocalDate.class), any(LocalDate.class), anyString(), any());

        // J31 : suspension (MED à j1 → j1+30)
        LocalDate j31 = j1.plusDays(30);
        horloge.placer(j31);
        TraitementImpayes.Bilan b31 = traitement.executer(j31);
        assertThat(b31.suspensions).isGreaterThanOrEqualTo(1);
        assertThat(statut(dt.contrat().getNumero())).isEqualTo("SUSPENDU");
        verify(mailSuspension, atLeastOnce()).envoyer(anyString(), anyString(), anyString(),
                any(BigDecimal.class), any(LocalDate.class), anyString());

        // J41 : résiliation (suspension à j31 → j31+10)
        LocalDate j41 = j31.plusDays(10);
        horloge.placer(j41);
        TraitementImpayes.Bilan b41 = traitement.executer(j41);
        assertThat(b41.resiliations).isGreaterThanOrEqualTo(1);
        assertThat(statut(dt.contrat().getNumero())).isEqualTo("RESILIE");
        verify(mailResiliation, atLeastOnce()).envoyer(anyString(), anyString(), anyString(),
                any(BigDecimal.class), anyString());
    }

    @Test
    void deuxiemeExecutionMemJourSansEffet() {
        LocalDate j0 = LocalDate.now(FRANCE);
        horloge.placer(j0);
        DonneesTest dt = creerContratImpaye(j0.minusDays(11));

        TraitementImpayes.Bilan b1 = traitement.executer(j0);
        assertThat(b1.relances).isGreaterThanOrEqualTo(1);
        long procedureId = procedures.activeParContrat(dt.contrat().getId()).orElseThrow().getId();

        TraitementImpayes.Bilan b2 = traitement.executer(j0);
        assertThat(b2.erreurs).isZero();
        // Idempotence : même procédure pour ce contrat, pas de doublon
        assertThat(procedures.activeParContrat(dt.contrat().getId()).orElseThrow().getId()).isEqualTo(procedureId);
    }

    @Test
    void paiementPartielResteLmpaye() {
        LocalDate j0 = LocalDate.now(FRANCE);
        horloge.placer(j0);
        // 2 echéances IMPAYEE
        DonneesTest dt = creerContratImpaye(j0.minusDays(11));
        jdbc.update("INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut) " +
                "VALUES (?, ?, 31.58, 10.42, 42.00, 'IMPAYEE')", dt.contrat().getId(), j0.minusDays(11));

        // J0 : relance avec montant 84€
        traitement.executer(j0);

        // Paiement partiel (1 echéance seulement)
        jdbc.update("UPDATE echeance SET statut = 'PAYEE' WHERE contrat_id = ? AND statut = 'IMPAYEE' " +
                "AND id = (SELECT MIN(id) FROM echeance WHERE contrat_id = ? AND statut = 'IMPAYEE')",
                dt.contrat().getId(), dt.contrat().getId());

        // J1 : mise en demeure avec montant mis à jour (42€)
        LocalDate j1 = j0.plusDays(1);
        horloge.placer(j1);
        traitement.executer(j1);

        BigDecimal montantMaj = procedures.activeParContrat(dt.contrat().getId()).orElseThrow().getMontantDu();
        assertThat(montantMaj).isEqualByComparingTo(new BigDecimal("42.00"));
        assertThat(statut(dt.contrat().getNumero())).isEqualTo("IMPAYE");
    }

    @Test
    void regularisationPendantSuspensionRevientActif() {
        LocalDate j0 = LocalDate.now(FRANCE);
        horloge.placer(j0);
        DonneesTest dt = creerContratImpaye(j0.minusDays(55));

        // Avancer jusqu'à la suspension
        traitement.executer(j0);
        traitement.executer(j0.plusDays(1));
        horloge.placer(j0.plusDays(31));
        traitement.executer(j0.plusDays(31));
        assertThat(statut(dt.contrat().getNumero())).isEqualTo("SUSPENDU");

        // Régularisation
        horloge.placer(j0.plusDays(32));
        etapes.regulariser(dt.contrat().getId());

        assertThat(statut(dt.contrat().getNumero())).isEqualTo("ACTIF");
        var proc = procedures.activeParContrat(dt.contrat().getId());
        assertThat(proc).isEmpty(); // procédure clôturée
        verify(mailRegularisation, atLeastOnce()).envoyer(anyString(), anyString(), anyString(),
                any(BigDecimal.class), any(LocalDate.class), anyString());
    }

    @Test
    void regularisation31DecembreReprisePremierJanvier12h() {
        LocalDate le31Dec = LocalDate.of(LocalDate.now(FRANCE).getYear(), 12, 31);
        horloge.placer(le31Dec);
        DonneesTest dt = creerContratImpaye(le31Dec.minusDays(15));

        traitement.executer(le31Dec);
        etapes.regulariser(dt.contrat().getId());

        // On cherche la procédure clôturée (regularisee_le non null)
        Instant garantiesReprisesLe = jdbc.queryForObject(
                "SELECT garanties_reprises_le FROM procedure_impaye WHERE contrat_id = ? " +
                "AND regularisee_le IS NOT NULL ORDER BY id DESC LIMIT 1",
                Instant.class, dt.contrat().getId());
        assertThat(garantiesReprisesLe).isNotNull();

        ZonedDateTime attendu = LocalDate.of(le31Dec.getYear() + 1, 1, 1)
                .atTime(LocalTime.of(12, 0)).atZone(FRANCE);
        assertThat(garantiesReprisesLe).isEqualTo(attendu.toInstant());
    }

    @Test
    void deuxEcheancesUneSeuleProcedureMontantCumule() {
        LocalDate j0 = LocalDate.now(FRANCE);
        horloge.placer(j0);
        DonneesTest dt = creerContratImpaye(j0.minusDays(11));
        jdbc.update("INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut) " +
                "VALUES (?, ?, 31.58, 10.42, 42.00, 'IMPAYEE')", dt.contrat().getId(), j0.minusDays(5));

        traitement.executer(j0);

        var proc = procedures.activeParContrat(dt.contrat().getId()).orElseThrow();
        assertThat(proc.getMontantDu()).isEqualByComparingTo(new BigDecimal("84.00"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM procedure_impaye WHERE contrat_id = ?",
                Integer.class, dt.contrat().getId())).isEqualTo(1);
    }

    @Test
    void nouvelImpaYeApresRegularisationCreeProcedure() {
        LocalDate j0 = LocalDate.now(FRANCE);
        horloge.placer(j0);
        DonneesTest dt = creerContratImpaye(j0.minusDays(11));

        // Première procédure → régularisation
        traitement.executer(j0);
        etapes.regulariser(dt.contrat().getId());
        assertThat(statut(dt.contrat().getNumero())).isEqualTo("ACTIF");

        // Nouveau rejet simulé
        jdbc.update("UPDATE contrat SET statut = 'IMPAYE' WHERE id = ?", dt.contrat().getId());
        jdbc.update("INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut) " +
                "VALUES (?, ?, 31.58, 10.42, 42.00, 'IMPAYEE')", dt.contrat().getId(), j0.minusDays(2));

        TraitementImpayes.Bilan b = traitement.executer(j0.plusDays(1));
        assertThat(b.relances).isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM procedure_impaye WHERE contrat_id = ?",
                Integer.class, dt.contrat().getId())).isEqualTo(2);
    }

    @Test
    void erreurSmtpNeBloquePassLesAutresContrats() {
        LocalDate j0 = LocalDate.now(FRANCE);
        horloge.placer(j0);
        DonneesTest dt1 = creerContratImpaye(j0.minusDays(11));
        DonneesTest dt2 = creerContratImpaye(j0.minusDays(11));

        // Le premier envoi de mail lance une exception
        doThrow(new RuntimeException("SMTP indisponible")).when(mailRelance)
                .envoyer(anyString(), anyString(), contains(dt1.contrat().getNumero()),
                        any(BigDecimal.class), anyString());

        TraitementImpayes.Bilan bilan = traitement.executer(j0);

        // dt2 est quand même traité
        assertThat(bilan.erreurs).isGreaterThanOrEqualTo(1);
        assertThat(procedures.activeParContrat(dt2.contrat().getId())).isPresent();
    }

    @Test
    void ratrapageAprensTroisJoursSansSkipEtape() {
        LocalDate j0 = LocalDate.now(FRANCE);
        horloge.placer(j0);
        // Echéance depuis 11 j → relance j0, eligible MED dès j1
        DonneesTest dt = creerContratImpaye(j0.minusDays(11));
        traitement.executer(j0);

        // J33 : MED était due depuis j1 (11 j depuis echéance), suspension à j31+MED
        // Les 3 jours de batch manqués sont j1, j2, j3 → on simule en sautant à j3
        LocalDate j3 = j0.plusDays(3);
        horloge.placer(j3);
        TraitementImpayes.Bilan b = traitement.executer(j3);

        // MED se produit sur ce batch (echéance j0-11, relance j0 → premiere+10 <= j3 ✓)
        assertThat(b.miseEnDemeure).isGreaterThanOrEqualTo(1);
        // Pas de suspension ce même jour (MED vient juste d'être posée)
        assertThat(b.suspensions).isZero();

        // Vérifier qu'une 2e exécution le même jour ne suspend pas
        TraitementImpayes.Bilan b2 = traitement.executer(j3);
        assertThat(b2.suspensions).isZero();
    }

    @Test
    void regularisationApresResiliationLanceException() {
        LocalDate j0 = LocalDate.now(FRANCE);
        horloge.placer(j0);
        DonneesTest dt = creerContratImpaye(j0.minusDays(55));

        // Avancer jusqu'à la résiliation
        traitement.executer(j0);
        traitement.executer(j0.plusDays(1));
        horloge.placer(j0.plusDays(31));
        traitement.executer(j0.plusDays(31));
        horloge.placer(j0.plusDays(41));
        traitement.executer(j0.plusDays(41));
        assertThat(statut(dt.contrat().getNumero())).isEqualTo("RESILIE");

        // Pas de procédure active → regulariser lève une exception
        org.assertj.core.api.ThrowableAssert.ThrowingCallable call =
                () -> etapes.regulariser(dt.contrat().getId());
        org.assertj.core.api.Assertions.assertThatThrownBy(call)
                .isInstanceOf(IllegalStateException.class);
        verify(mailRegularisation, never()).envoyer(anyString(), anyString(), anyString(),
                any(), any(), anyString());
    }

    @Test
    void routeRegulariserRefusee401Et403() throws Exception {
        LocalDate j0 = LocalDate.now(FRANCE);
        horloge.placer(j0);
        DonneesTest dt = creerContratImpaye(j0.minusDays(11));
        traitement.executer(j0); // crée la procédure

        // 401 : pas de session
        mockMvc.perform(post("/contrats/{numero}/regulariser", dt.contrat().getNumero()))
                .andExpect(status().isUnauthorized());

        // 403 : autre client
        Compte autreClient = new Compte();
        autreClient.setEmail(UUID.randomUUID() + "@autre.fr");
        autreClient.setMotDePasseHash("hash");
        autreClient.setProfil(Profil.ASSURE);
        autreClient.setPrenom("Autre");
        comptes.save(autreClient);
        String jetonAutre = "Bearer " + sessions.ouvrir(autreClient).jeton();
        mockMvc.perform(post("/contrats/{numero}/regulariser", dt.contrat().getNumero())
                        .header(HttpHeaders.AUTHORIZATION, jetonAutre))
                .andExpect(status().isForbidden());
    }

    @Test
    void bilanNContientQueDesNombres() {
        LocalDate j0 = LocalDate.now(FRANCE);
        horloge.placer(j0);
        creerContratImpaye(j0.minusDays(11));

        TraitementImpayes.Bilan bilan = traitement.executer(j0);

        assertThat(bilan.relances).isGreaterThanOrEqualTo(1);
        assertThat(bilan.erreurs).isZero();
        // Bilan ne contient que des champs int → le journal ne peut pas contenir de données personnelles
        assertThat(TraitementImpayes.Bilan.class.getDeclaredFields()).allMatch(f -> f.getType() == int.class);
    }
}
