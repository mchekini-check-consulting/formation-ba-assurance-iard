package net.checkconsulting.assuranceiard.api.service.facture;

import static net.checkconsulting.assuranceiard.api.service.facture.ContratsFictifs.ID;
import static net.checkconsulting.assuranceiard.api.service.facture.ContratsFictifs.habitation;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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
import net.checkconsulting.assuranceiard.api.model.Echeance;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import net.checkconsulting.assuranceiard.api.repository.EcheanceRepository;
import net.checkconsulting.assuranceiard.api.repository.SuiviPrelevementRepository;
import net.checkconsulting.assuranceiard.api.service.facture.EnregistrementEcheances.Origine;
import net.checkconsulting.assuranceiard.api.service.facture.EnregistrementEcheances.Resultat;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class EnregistrementEcheancesTest {

    /** Aujourd'hui : 25/11/2026. */
    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-11-25T10:00:00Z"),
            ZoneId.of("Europe/Paris"));
    private static final LocalDate EFFET = LocalDate.of(2026, 3, 1);

    private final ContratRepository contrats = mock(ContratRepository.class);
    private final DonneesContratRepository donneesContrat = mock(DonneesContratRepository.class);
    private final EcheanceRepository echeances = mock(EcheanceRepository.class);
    private final SuiviPrelevementRepository suivi = mock(SuiviPrelevementRepository.class);
    private final EcheancierService echeancier = mock(EcheancierService.class);
    private final CalculFacture calcul = mock(CalculFacture.class);
    private final EnregistrementEcheances service = new EnregistrementEcheances(contrats, donneesContrat, echeances,
            suivi, echeancier, calcul, HORLOGE);

    private static LocalDate date(int annee, int mois, int jour) {
        return LocalDate.of(annee, mois, jour);
    }

    private static EcheancierService.LigneEcheance ligne(LocalDate date, String statut) {
        return new EcheancierService.LigneEcheance(date, new BigDecimal("18.50"), statut, date,
                date.plusMonths(1).minusDays(1));
    }

    private static Echeance enBase(LocalDate date) {
        Echeance echeance = new Echeance();
        echeance.setDateEcheance(date);
        echeance.setStatut("A_VENIR");
        return echeance;
    }

    private void contrat(String statut, DonneesContrat donnees) {
        Contrat contrat = new Contrat();
        contrat.setId(ID);
        contrat.setStatut(statut);
        when(contrats.findById(ID)).thenReturn(Optional.of(contrat));
        when(donneesContrat.lire(ID)).thenReturn(Optional.of(donnees));
        when(calcul.detail(any(), any())).thenReturn(new RepartitionTaxe.Detail(List.of(),
                new BigDecimal("16.97"), new BigDecimal("1.53"), new BigDecimal("18.50")));
    }

    private void calculees(EcheancierService.LigneEcheance... lignes) {
        when(echeancier.de(any(), any()))
                .thenReturn(new EcheancierService.Echeancier(List.of(lignes), List.of()));
    }

    @Test
    void ac1ALaSignatureHabitationEnregistreLAnneeEtDemandeLEnvoi() {
        contrat("ACTIF", habitation(EFFET, null, 10));
        calculees(ligne(date(2026, 12, 10), "A_VENIR"), ligne(date(2027, 1, 10), "A_VENIR"));

        assertThat(service.enregistrer(ID, Origine.SIGNATURE)).isEqualTo(Resultat.ENREGISTRE);

        verify(echeances, times(2)).save(any());
        verify(suivi).enregistrerAnnee(ID, EFFET, "SIGNATURE", true, HORLOGE.instant());
    }

    @Test
    void ac6AuRattrapageLePasseEstPayeSansEnvoiEtRienAvantLePremierAnnonceEnAuto() {
        contrat("ACTIF", ContratsFictifs.contrat("AUTO", date(2025, 3, 1), null, "MENSUEL", 10, "18.50", List.of()));
        Echeance passee = enBase(date(2026, 4, 10));
        when(echeances.findByContratIdOrderByDateEcheanceDescIdDesc(ID)).thenReturn(List.of(passee));
        when(suivi.mandat(ID)).thenReturn(Optional.of(
                new SuiviPrelevementRepository.Mandat(1L, "0001", date(2026, 4, 10))));
        calculees(ligne(date(2026, 12, 10), "A_VENIR"), ligne(date(2026, 4, 10), "A_VENIR"),
                ligne(date(2026, 3, 10), "PAYEE"), ligne(date(2025, 3, 10), "PAYEE"));

        service.enregistrer(ID, Origine.RATTRAPAGE);

        assertThat(passee.getStatut()).isEqualTo("PAYEE");
        ArgumentCaptor<Echeance> saved = ArgumentCaptor.forClass(Echeance.class);
        verify(echeances, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(Echeance::getDateEcheance)
                .containsExactly(date(2026, 4, 10), date(2026, 12, 10));
        verify(suivi).enregistrerAnnee(ID, date(2025, 3, 1), "RATTRAPAGE", false, HORLOGE.instant());
        verify(suivi).enregistrerAnnee(ID, date(2026, 3, 1), "RATTRAPAGE", false, HORLOGE.instant());
    }

    private List<BigDecimal> montantsEnregistres(LocalDate premiere, Origine origine) {
        contrat("ACTIF", habitation(EFFET, null, 10));
        when(calcul.detail(any(), any())).thenAnswer(appel -> new RepartitionTaxe.Detail(List.of(),
                appel.getArgument(1), BigDecimal.ZERO, appel.getArgument(1)));
        calculees(ligne(premiere.plusMonths(1), "A_VENIR"), ligne(premiere, "A_VENIR"));

        service.enregistrer(ID, origine);

        ArgumentCaptor<Echeance> saved = ArgumentCaptor.forClass(Echeance.class);
        verify(echeances, times(2)).save(saved.capture());
        return saved.getAllValues().stream().map(Echeance::getMontantTtc).toList();
    }

    @Test
    void decisionPoPremierPrelevementRepousseIlRegroupeLeMoisNonPreleve() {
        // Effet le 01/03, premier prélèvement le 10/04 : le 10/03 n'est pas prélevé.
        assertThat(montantsEnregistres(date(2026, 4, 10), Origine.SIGNATURE))
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("18.50"), new BigDecimal("37.00"));
    }

    @Test
    void decisionPoAucunRegroupementDansLePremierMois() {
        assertThat(montantsEnregistres(date(2026, 3, 10), Origine.SIGNATURE))
                .containsOnly(new BigDecimal("18.50"));
    }

    @Test
    void decisionPoLeRattrapageNeRegroupeRien() {
        assertThat(montantsEnregistres(date(2026, 4, 10), Origine.RATTRAPAGE))
                .containsOnly(new BigDecimal("18.50"));
    }

    @Test
    void ac6UneSeuleFois() {
        when(suivi.estEnregistre(ID)).thenReturn(true);

        assertThat(service.enregistrer(ID, Origine.RATTRAPAGE)).isEqualTo(Resultat.DEJA_FAIT);

        verify(echeances, never()).save(any());
    }

    @Test
    void paiementAnnuelHorsPerimetreEtContratNonSigneIgnore() {
        contrat("ACTIF", ContratsFictifs.contrat("HABITATION", EFFET, null, "ANNUEL", 10, "18.50", List.of()));
        assertThat(service.enregistrer(ID, Origine.RATTRAPAGE)).isEqualTo(Resultat.ANNUEL);
        assertThat(service.renouveler(ID)).isZero();

        contrat("EN_ATTENTE_DE_SIGNATURE", habitation(EFFET, null, 10));
        assertThat(service.enregistrer(ID, Origine.RATTRAPAGE)).isEqualTo(Resultat.IGNORE);
        assertThat(service.renouveler(ID)).isZero();

        contrat("ACTIF", habitation(EFFET, null, null));
        assertThat(service.enregistrer(ID, Origine.RATTRAPAGE)).isEqualTo(Resultat.IGNORE);
    }

    @Test
    void ac2NouvelleAnneeEnregistreeAPartirDe30JoursAvantSonPremierPrelevement() {
        // Effet le 20/12/2025 : la nouvelle année commence le 20/12/2026, premier prélèvement le 25/12.
        LocalDate effet = date(2025, 12, 20);
        contrat("ACTIF", habitation(effet, null, 25));
        when(suivi.annee(ID, effet)).thenReturn(Optional.empty());
        when(echeancier.anneeComplete(any(), any(), any()))
                .thenReturn(List.of(ligne(date(2026, 12, 25), "A_VENIR")));

        assertThat(service.renouveler(ID)).isEqualTo(1);

        verify(suivi).enregistrerAnnee(ID, date(2026, 12, 20), "RENOUVELLEMENT", true, HORLOGE.instant());
        verify(echeances).save(any());
    }

    @Test
    void ac2RienTropTotNiSiDejaEnregistreeNiApresLaFin() {
        LocalDate effet = date(2025, 12, 20);
        contrat("ACTIF", habitation(effet, null, 25));
        when(echeancier.anneeComplete(any(), any(), any()))
                .thenReturn(List.of(ligne(date(2027, 1, 25), "A_VENIR")));
        assertThat(service.renouveler(ID)).isZero();

        when(suivi.annee(ID, date(2026, 12, 20))).thenReturn(Optional.of(
                new SuiviPrelevementRepository.Annee(1L, ID, date(2026, 12, 20), true, true, null)));
        assertThat(service.renouveler(ID)).isZero();

        contrat("ACTIF", habitation(effet, date(2026, 12, 1), 25));
        assertThat(service.renouveler(ID)).isZero();

        verify(suivi, never()).enregistrerAnnee(anyLong(), any(), anyString(), anyBoolean(), any());
    }
}
