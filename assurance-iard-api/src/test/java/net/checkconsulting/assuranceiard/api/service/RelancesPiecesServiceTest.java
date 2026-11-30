package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.config.ConnexionProperties;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.model.RelancePiece;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.RelancePieceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionOperations;

/** US-17, AC5 à AC7, RG4 à RG6 : traitement quotidien des relances de pièces manquantes. */
class RelancesPiecesServiceTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-01T06:00:00Z");
    private static final String LIEN = "https://ecran.exemple/espace-client/documents";
    private static final List<String> PIECES = List.of("Justificatif de domicile");

    private final ContratRepository contrats = mock(ContratRepository.class);
    private final RelancePieceRepository relances = mock(RelancePieceRepository.class);
    private final PiecesManquantes piecesManquantes = mock(PiecesManquantes.class);
    private final EnvoiRelancePieces envoi = mock(EnvoiRelancePieces.class);
    private final RelancesPiecesService service = new RelancesPiecesService(contrats, relances, piecesManquantes,
            envoi, new ConnexionProperties(false, "https://ecran.exemple"), TransactionOperations.withoutTransaction(),
            Clock.fixed(MAINTENANT, ZoneOffset.UTC));

    private Contrat contrat(long id, int joursDepuisLeDepart) {
        Compte client = new Compte();
        client.setEmail("client" + id + "@exemple.fr");
        DossierSouscription dossier = new DossierSouscription();
        dossier.setCompte(client);
        Contrat contrat = new Contrat();
        contrat.setId(id);
        contrat.setNumero("AE-2026-00000" + id);
        contrat.setDossier(dossier);
        when(contrats.findById(id)).thenReturn(Optional.of(contrat));
        when(piecesManquantes.pour(contrat))
                .thenReturn(new PiecesManquantes.Etat(PIECES, depart(joursDepuisLeDepart)));
        return contrat;
    }

    private static Instant depart(int jours) {
        return MAINTENANT.minus(Duration.ofDays(jours));
    }

    @ParameterizedTest(name = "J+{0} : palier {1}")
    @CsvSource({"3, J3", "9, J3", "10, J10", "19, J10", "20, J20", "29, J20"})
    void ac5RelanceParEMailAuDernierPalierAtteint(int jours, String palier) {
        contrat(1L, jours);
        when(contrats.aRelancer()).thenReturn(List.of(1L));

        RelancesPiecesService.Bilan bilan = service.executer();

        assertThat(bilan).isEqualTo(new RelancesPiecesService.Bilan(1, 1, 0, 0));
        verify(envoi).envoyer("client1@exemple.fr", "AE-2026-000001", PIECES, LIEN);
        ArgumentCaptor<RelancePiece> relance = ArgumentCaptor.forClass(RelancePiece.class);
        verify(relances).saveAndFlush(relance.capture());
        assertThat(relance.getValue().getContratId()).isEqualTo(1L);
        assertThat(relance.getValue().getPalier()).isEqualTo(palier);
        assertThat(relance.getValue().getDateDepart()).isEqualTo(depart(jours));
        assertThat(relance.getValue().getDateTraitement()).isEqualTo(MAINTENANT);
    }

    @Test
    void avantJ3RienNEstEnvoye() {
        contrat(1L, 2);
        when(contrats.aRelancer()).thenReturn(List.of(1L));

        assertThat(service.executer()).isEqualTo(new RelancesPiecesService.Bilan(1, 0, 0, 0));
        verify(envoi, never()).envoyer(anyString(), anyString(), anyList(), anyString());
        verify(relances, never()).saveAndFlush(any());
    }

    @Test
    void rg5UneRelanceDejaFaiteNEstJamaisRenvoyee() {
        contrat(1L, 3);
        when(contrats.aRelancer()).thenReturn(List.of(1L));
        when(relances.existsByContratIdAndPalierAndDateDepart(1L, "J3", depart(3))).thenReturn(true);

        assertThat(service.executer()).isEqualTo(new RelancesPiecesService.Bilan(1, 0, 0, 0));
        verify(envoi, never()).envoyer(anyString(), anyString(), anyList(), anyString());
        verify(relances, never()).saveAndFlush(any());
    }

    @Test
    void ac6PlusAucuneRelanceQuandToutesLesPiecesSontDeposees() {
        Contrat contrat = contrat(1L, 10);
        when(piecesManquantes.pour(contrat)).thenReturn(PiecesManquantes.Etat.COMPLET);
        when(contrats.aRelancer()).thenReturn(List.of(1L));

        assertThat(service.executer()).isEqualTo(new RelancesPiecesService.Bilan(1, 0, 0, 0));
        verify(envoi, never()).envoyer(anyString(), anyString(), anyList(), anyString());
    }

    @Test
    void ac7AJ30AlerteLeGestionnaireSansEMailAuClient() {
        contrat(1L, 45);
        when(contrats.aRelancer()).thenReturn(List.of(1L));

        assertThat(service.executer()).isEqualTo(new RelancesPiecesService.Bilan(1, 0, 1, 0));
        verify(envoi, never()).envoyer(anyString(), anyString(), anyList(), anyString());
        ArgumentCaptor<RelancePiece> relance = ArgumentCaptor.forClass(RelancePiece.class);
        verify(relances).saveAndFlush(relance.capture());
        assertThat(relance.getValue().getPalier()).isEqualTo("J30");
    }

    @Test
    void rg5UneErreurSurUnContratNeBloquePasLesAutres() {
        contrat(1L, 3);
        contrat(2L, 10);
        when(contrats.aRelancer()).thenReturn(List.of(1L, 2L, 3L));
        when(contrats.findById(3L)).thenReturn(Optional.empty());
        doThrow(new IllegalStateException("SMTP indisponible"))
                .when(envoi).envoyer(eq("client1@exemple.fr"), anyString(), anyList(), anyString());

        assertThat(service.executer()).isEqualTo(new RelancesPiecesService.Bilan(3, 1, 0, 1));
        verify(envoi).envoyer("client2@exemple.fr", "AE-2026-000002", PIECES, LIEN);
    }

    @Test
    void ac7LAlerteEstActiveSeulementApresJ30EtTantQueDesPiecesManquent() {
        Contrat enAlerte = contrat(1L, 31);
        Contrat sansAlerte = contrat(2L, 31);
        Contrat complet = contrat(3L, 31);
        when(piecesManquantes.pour(complet)).thenReturn(PiecesManquantes.Etat.COMPLET);
        when(relances.existsByContratIdAndPalierAndDateDepart(1L, "J30", depart(31))).thenReturn(true);

        assertThat(service.alerteActive(enAlerte)).isTrue();
        assertThat(service.alerteActive(sansAlerte)).isFalse();
        assertThat(service.alerteActive(complet)).isFalse();
    }

    @Test
    void lesPaliersSuiventLaRegleRg4() {
        assertThat(RelancesPiecesService.Palier.atteint(0)).isEmpty();
        assertThat(RelancesPiecesService.Palier.atteint(30)).contains(RelancesPiecesService.Palier.J30);
    }
}
