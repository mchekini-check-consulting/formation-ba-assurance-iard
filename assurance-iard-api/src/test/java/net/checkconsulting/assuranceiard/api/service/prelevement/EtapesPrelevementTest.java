package net.checkconsulting.assuranceiard.api.service.prelevement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.dto.DonneesContrat;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.Echeance;
import net.checkconsulting.assuranceiard.api.model.Facture;
import net.checkconsulting.assuranceiard.api.model.HistoriqueStatutContrat;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DocumentRepository;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import net.checkconsulting.assuranceiard.api.repository.EcheanceRepository;
import net.checkconsulting.assuranceiard.api.repository.HistoriqueStatutContratRepository;
import net.checkconsulting.assuranceiard.api.repository.SuiviPrelevementRepository;
import net.checkconsulting.assuranceiard.api.service.CourrielsPrelevement;
import net.checkconsulting.assuranceiard.api.service.document.DocumentsGeneresService;
import net.checkconsulting.assuranceiard.api.service.facture.CalculFacture;
import net.checkconsulting.assuranceiard.api.service.facture.EcheancierService;
import net.checkconsulting.assuranceiard.api.service.facture.FactureService;
import net.checkconsulting.assuranceiard.api.service.facture.RepartitionTaxe;
import net.checkconsulting.assuranceiard.api.service.prelevement.EtapesPrelevement.Issue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EtapesPrelevementTest {

    private static final long ID = 12L;
    /** Mardi 10/11/2026. */
    private static final LocalDate JOUR = LocalDate.of(2026, 11, 10);
    private static final LocalDate EFFET = LocalDate.of(2026, 3, 1);

    private final SuiviPrelevementRepository suivi = mock(SuiviPrelevementRepository.class);
    private final ContratRepository contrats = mock(ContratRepository.class);
    private final DonneesContratRepository donneesContrat = mock(DonneesContratRepository.class);
    private final EcheanceRepository echeances = mock(EcheanceRepository.class);
    private final HistoriqueStatutContratRepository historique = mock(HistoriqueStatutContratRepository.class);
    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final DocumentsGeneresService documentsGeneres = mock(DocumentsGeneresService.class);
    private final EcheancierService echeancier = mock(EcheancierService.class);
    private final CalculFacture calcul = mock(CalculFacture.class);
    private final FactureService factures = mock(FactureService.class);
    private final CourrielsPrelevement courriels = mock(CourrielsPrelevement.class);

    private final Contrat contrat = new Contrat();
    private final Echeance echeance = new Echeance();
    private final SuiviPrelevementRepository.EcheanceDue due =
            new SuiviPrelevementRepository.EcheanceDue(5L, ID, JOUR);

    private EtapesPrelevement etapes(LocalDate aujourdhui) {
        Clock horloge = Clock.fixed(Instant.parse(aujourdhui + "T10:00:00Z"), ZoneId.of("Europe/Paris"));
        return new EtapesPrelevement(suivi, contrats, donneesContrat, echeances, historique, documents,
                documentsGeneres, echeancier, calcul, factures, new BouchonSepa(), courriels, horloge);
    }

    private static DonneesContrat donnees() {
        return new DonneesContrat(ID, "AE-1", "HABITATION", "confort",
                new DonneesContrat.Souscripteur("madame", "Camille", "Durand"), null, null, null,
                new DonneesContrat.Tarif(null, new BigDecimal("20.00"), null, EFFET, null),
                new DonneesContrat.Paiement("MENSUEL", 10, "FR76 **** 0001", "RUM-1"), null, List.of());
    }

    private void contratPrelevable(String statut, String ibanFin) {
        contrat.setId(ID);
        contrat.setStatut(statut);
        echeance.setMontantTtc(new BigDecimal("18.50"));
        when(suivi.verrouillerEcheanceAPrelever(5L)).thenReturn(true);
        when(contrats.findById(ID)).thenReturn(Optional.of(contrat));
        when(donneesContrat.lire(ID)).thenReturn(Optional.of(donnees()));
        when(suivi.annee(ID, EFFET)).thenReturn(Optional.of(
                new SuiviPrelevementRepository.Annee(1L, ID, EFFET, false, false, null)));
        when(echeancier.de(any(), any())).thenReturn(new EcheancierService.Echeancier(List.of(
                new EcheancierService.LigneEcheance(JOUR, new BigDecimal("20.00"), "A_VENIR", JOUR,
                        JOUR.plusMonths(1))), List.of()));
        when(suivi.mandat(ID)).thenReturn(Optional.of(new SuiviPrelevementRepository.Mandat(7L, ibanFin, null)));
        when(echeances.findById(5L)).thenReturn(Optional.of(echeance));
        when(calcul.detail(any(), any())).thenReturn(new RepartitionTaxe.Detail(List.of(),
                new BigDecimal("18.35"), new BigDecimal("1.65"), new BigDecimal("20.00")));
    }

    @Test
    void ac3PrelevementAccepteLEcheancePasseAPayeeAuMontantEnVigueur() {
        contratPrelevable("ACTIF", "0001");

        assertThat(etapes(JOUR).prelever(due)).isEqualTo(Issue.PAYEE);

        assertThat(echeance.getStatut()).isEqualTo("PAYEE");
        assertThat(echeance.getMontantTtc()).isEqualByComparingTo("20.00");
        verify(suivi).enregistrerPrelevement(eq(due), eq(7L), any(), any(), isNull());
        assertThat(contrat.getStatut()).isEqualTo("ACTIF");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0002", "0003"})
    void ac4RejetEcheanceImpayeeEtContratImpaye(String ibanFin) {
        contratPrelevable("ACTIF", ibanFin);

        assertThat(etapes(JOUR).prelever(due)).isEqualTo(Issue.REJETEE);

        assertThat(echeance.getStatut()).isEqualTo("IMPAYEE");
        assertThat(contrat.getStatut()).isEqualTo("IMPAYE");
        verify(historique).save(any(HistoriqueStatutContrat.class));
    }

    @Test
    void contratDejaImpayeEstPreleveSansNouvelHistorique() {
        contratPrelevable("IMPAYE", "0002");

        assertThat(etapes(JOUR).prelever(due)).isEqualTo(Issue.REJETEE);

        verify(historique, never()).save(any());
    }

    @Test
    void mandatRevoquePlusAucunPrelevement() {
        contratPrelevable("IMPAYE", "0003");
        when(suivi.mandatRevoque(7L)).thenReturn(true);

        assertThat(etapes(JOUR).prelever(due)).isEqualTo(Issue.MANDAT_REVOQUE);

        verify(suivi, never()).enregistrerPrelevement(any(), anyLong(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-11-14", "2026-11-15", "2026-11-11"})
    void rg1RienUnJourNonOuvre(String jour) {
        assertThat(etapes(LocalDate.parse(jour)).prelever(due)).isEqualTo(Issue.NON_PRELEVEE);

        verifyNoInteractions(suivi, contrats);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUSPENDU", "RESILIE", "RENONCE", "EN_ATTENTE_DE_SIGNATURE"})
    void rg5StatutsSansPrelevement(String statut) {
        contratPrelevable(statut, "0001");

        assertThat(etapes(JOUR).prelever(due)).isEqualTo(Issue.NON_PRELEVEE);

        verify(suivi, never()).enregistrerPrelevement(any(), anyLong(), any(), any(), any());
    }

    @Test
    void rg4EcheanceDejaPreleveeIgnoree() {
        assertThat(etapes(JOUR).prelever(due)).isEqualTo(Issue.NON_PRELEVEE);

        verifyNoInteractions(contrats);
    }

    @Test
    void ac2RienTantQueLEcheancierNEstPasEnvoyeNiAvantLaDateDeReport() {
        contratPrelevable("ACTIF", "0001");
        when(suivi.annee(ID, EFFET)).thenReturn(
                Optional.of(new SuiviPrelevementRepository.Annee(1L, ID, EFFET, true, false, null)),
                Optional.of(new SuiviPrelevementRepository.Annee(1L, ID, EFFET, true, true, JOUR.plusDays(1))));

        assertThat(etapes(JOUR).prelever(due)).isEqualTo(Issue.NON_PRELEVEE);
        assertThat(etapes(JOUR).prelever(due)).isEqualTo(Issue.NON_PRELEVEE);
    }

    private void anneeAEnvoyer(LocalDate premiere) {
        contrat.setStatut("ACTIF");
        when(suivi.verrouillerAEnvoyer(1L)).thenReturn(
                Optional.of(new SuiviPrelevementRepository.Annee(1L, ID, EFFET, true, false, null)));
        when(contrats.findById(ID)).thenReturn(Optional.of(contrat));
        when(donneesContrat.lire(ID)).thenReturn(Optional.of(donnees()));
        when(echeancier.de(any(), any())).thenReturn(new EcheancierService.Echeancier(List.of(
                new EcheancierService.LigneEcheance(premiere, new BigDecimal("20.00"), "A_VENIR", premiere,
                        premiere.plusMonths(1))), List.of()));
        when(suivi.destinataire(ID)).thenReturn(Optional.of(
                new SuiviPrelevementRepository.Destinataire("client@example.com", "Camille")));
    }

    @Test
    void ac2EnvoiAAuMoins14JoursAucunReport() {
        anneeAEnvoyer(JOUR.plusDays(30));

        assertThat(etapes(JOUR).envoyerEcheancier(1L)).isTrue();

        verify(courriels).envoyerEcheancier(eq("client@example.com"), eq("Camille"), any());
        verify(suivi).marquerEnvoyee(eq(1L), any(), isNull());
    }

    @Test
    void ac2EnvoiTardifLePrelevementEstRepousseDe14Jours() {
        anneeAEnvoyer(JOUR.plusDays(3));

        etapes(JOUR).envoyerEcheancier(1L);

        verify(suivi).marquerEnvoyee(eq(1L), any(), eq(JOUR.plusDays(14)));
    }

    @Test
    void ac2RienSiDejaEnvoyeSiLeContratEstExcluOuSansEcheance() {
        assertThat(etapes(JOUR).envoyerEcheancier(1L)).isFalse();
        anneeAEnvoyer(EFFET.minusYears(2));
        assertThat(etapes(JOUR).envoyerEcheancier(1L)).isFalse();
        contrat.setStatut("RESILIE");
        assertThat(etapes(JOUR).envoyerEcheancier(1L)).isFalse();

        verifyNoInteractions(courriels);
    }

    private void aNotifier(boolean accepte) {
        when(suivi.verrouillerANotifier(3L)).thenReturn(Optional.of(new SuiviPrelevementRepository.ANotifier(3L, ID,
                JOUR, new BigDecimal("20.00"), accepte)));
        when(suivi.destinataire(ID)).thenReturn(Optional.of(
                new SuiviPrelevementRepository.Destinataire("client@example.com", "Camille")));
        when(donneesContrat.numero(ID)).thenReturn(Optional.of("AE-1"));
    }

    private Document facturePrete(boolean stockee) {
        Facture facture = new Facture();
        facture.setId(9L);
        facture.setNumero("FAC-2026-000009");
        facture.setDocumentId(4L);
        Document document = new Document();
        document.setStocke(stockee);
        when(factures.pourPrelevement(ID, JOUR)).thenReturn(facture);
        when(documents.findById(4L)).thenReturn(Optional.of(document));
        return document;
    }

    @Test
    void ac3LaFactureEstEnvoyeeEnPieceJointe() {
        aNotifier(true);
        facturePrete(true);
        when(documentsGeneres.telecharger(4L)).thenReturn(
                new net.checkconsulting.assuranceiard.api.service.DocumentService.Fichier("f.pdf",
                        "application/pdf", new byte[1]));

        etapes(JOUR).facturer(3L);
        assertThat(etapes(JOUR).notifier(3L)).isTrue();

        verify(courriels).envoyerFacture(eq("client@example.com"), eq("Camille"), eq("AE-1"),
                eq("FAC-2026-000009"), eq(JOUR), any(), any());
        verify(suivi).marquerNotifie(eq(3L), eq(9L), any());
    }

    @Test
    void ac3PdfIndisponibleLEmailAttendUnProchainPassage() {
        aNotifier(true);
        facturePrete(false);

        assertThat(etapes(JOUR).notifier(3L)).isFalse();

        verifyNoInteractions(courriels);
    }

    @Test
    void ac4AvisDeRejetSansFacture() {
        aNotifier(false);

        etapes(JOUR).facturer(3L);
        assertThat(etapes(JOUR).notifier(3L)).isTrue();

        verify(courriels).envoyerRejet(eq("client@example.com"), eq("Camille"), eq("AE-1"), eq(JOUR), any());
        verifyNoInteractions(factures);
    }

    @Test
    void rg4PrelevementDejaNotifieIgnore() {
        assertThat(etapes(JOUR).notifier(3L)).isFalse();
    }
}
