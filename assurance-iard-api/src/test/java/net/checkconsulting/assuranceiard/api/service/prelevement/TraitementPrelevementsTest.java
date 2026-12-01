package net.checkconsulting.assuranceiard.api.service.prelevement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.repository.SuiviPrelevementRepository;
import net.checkconsulting.assuranceiard.api.service.facture.EnregistrementEcheances;
import net.checkconsulting.assuranceiard.api.service.facture.EnregistrementEcheances.Origine;
import net.checkconsulting.assuranceiard.api.service.facture.EnregistrementEcheances.Resultat;
import net.checkconsulting.assuranceiard.api.service.prelevement.EtapesPrelevement.Issue;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;

class TraitementPrelevementsTest {

    private static final LocalDate JOUR = LocalDate.of(2026, 11, 10);

    private final SuiviPrelevementRepository suivi = mock(SuiviPrelevementRepository.class);
    private final EnregistrementEcheances enregistrement = mock(EnregistrementEcheances.class);
    private final EtapesPrelevement etapes = mock(EtapesPrelevement.class);
    private final TraitementPrelevements traitement = new TraitementPrelevements(suivi, enregistrement, etapes,
            Clock.fixed(Instant.parse("2026-11-10T10:00:00Z"), ZoneId.of("Europe/Paris")));

    private static SuiviPrelevementRepository.EcheanceDue due(long id) {
        return new SuiviPrelevementRepository.EcheanceDue(id, id, JOUR);
    }

    @Test
    void rg4UneErreurNeBloquePasLesAutresEtRg6LeBilanCompte() {
        when(suivi.contratsAEnregistrer()).thenReturn(List.of(1L, 2L, 3L));
        when(enregistrement.enregistrer(1L, Origine.RATTRAPAGE)).thenReturn(Resultat.ENREGISTRE);
        when(enregistrement.enregistrer(2L, Origine.RATTRAPAGE)).thenReturn(Resultat.ANNUEL);
        when(enregistrement.enregistrer(3L, Origine.RATTRAPAGE)).thenReturn(Resultat.IGNORE);
        when(suivi.contratsEnregistres()).thenReturn(List.of(1L));
        when(enregistrement.renouveler(1L)).thenReturn(1);
        when(suivi.anneesAEnvoyer()).thenReturn(List.of(8L));
        when(etapes.envoyerEcheancier(8L)).thenReturn(true);
        when(suivi.echeancesDues(JOUR)).thenReturn(List.of(due(1), due(2), due(3), due(4), due(5)));
        when(etapes.prelever(due(1))).thenThrow(new IllegalStateException("panne"));
        when(etapes.prelever(due(2))).thenReturn(Issue.PAYEE);
        when(etapes.prelever(due(3))).thenReturn(Issue.REJETEE);
        when(etapes.prelever(due(4))).thenReturn(Issue.MANDAT_REVOQUE);
        when(etapes.prelever(due(5))).thenReturn(Issue.NON_PRELEVEE);
        when(suivi.prelevementsANotifier()).thenReturn(List.of(6L));
        when(etapes.notifier(6L)).thenReturn(true);

        TraitementPrelevements.Bilan bilan = traitement.executer();

        assertThat(bilan.erreurs).isEqualTo(1);
        assertThat(bilan.traitees).isEqualTo(2);
        assertThat(bilan.payees).isEqualTo(1);
        assertThat(bilan.rejetees).isEqualTo(1);
        assertThat(bilan.mandatsRevoques).isEqualTo(1);
        assertThat(bilan.rattrapes).isEqualTo(1);
        assertThat(bilan.annuelsIgnores).isEqualTo(1);
        assertThat(bilan.anneesAjoutees).isEqualTo(1);
        assertThat(bilan.echeanciersEnvoyes).isEqualTo(1);
        assertThat(bilan.notifications).isEqualTo(1);
        InOrder ordre = inOrder(etapes);
        ordre.verify(etapes).facturer(6L);
        ordre.verify(etapes).notifier(6L);
    }

    @Test
    void ac6AuDemarrageRattrapageSeulSansPrelevementNiEmail() {
        when(suivi.contratsAEnregistrer()).thenReturn(List.of(1L));
        when(enregistrement.enregistrer(1L, Origine.RATTRAPAGE)).thenReturn(Resultat.DEJA_FAIT);

        traitement.rattraperAuDemarrage();

        verifyNoInteractions(etapes);
        verify(enregistrement, never()).renouveler(anyLong());
    }

    @Test
    void uneErreurAuDemarrageNEmpechePasLApplication() {
        when(suivi.contratsAEnregistrer()).thenThrow(new IllegalStateException("panne"));

        assertThatCode(traitement::rattraperAuDemarrage).doesNotThrowAnyException();
    }

    @Test
    void leTraitementQuotidienExecuteLesEtapes() {
        traitement.executerChaqueJour();

        verify(suivi).echeancesDues(JOUR);
    }

    @Test
    void ac1ALaSignatureEnregistreEtEnvoie() {
        EcheancierALaSignature signature = new EcheancierALaSignature(enregistrement, etapes, suivi,
                mock(PlatformTransactionManager.class));
        when(suivi.anneeAEnvoyer(1L)).thenReturn(Optional.of(8L));

        signature.apresSignature(1L);

        verify(enregistrement).enregistrer(1L, Origine.SIGNATURE);
        verify(etapes).envoyerEcheancier(8L);
    }

    @Test
    void ac1UnEchecALaSignatureNeLaBloquePas() {
        EcheancierALaSignature signature = new EcheancierALaSignature(enregistrement, etapes, suivi,
                mock(PlatformTransactionManager.class));
        when(enregistrement.enregistrer(anyLong(), any())).thenThrow(new IllegalStateException("panne"));

        assertThatCode(() -> signature.apresSignature(1L)).doesNotThrowAnyException();
        verifyNoInteractions(etapes);
    }
}
