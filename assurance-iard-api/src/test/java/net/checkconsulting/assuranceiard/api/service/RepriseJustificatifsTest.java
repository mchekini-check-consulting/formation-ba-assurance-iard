package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.model.Justificatif;
import net.checkconsulting.assuranceiard.api.repository.JustificatifRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

/** IA-241 : reprise, au démarrage, des justificatifs déposés avant que leur fichier soit rangé en base. */
class RepriseJustificatifsTest {

    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-', '1'};
    private static final Instant MAINTENANT = Instant.parse("2026-12-01T08:00:00Z");

    private final JustificatifRepository justificatifs = mock(JustificatifRepository.class);
    private final StockageJustificatifs stockage = mock(StockageJustificatifs.class);
    private final RepriseJustificatifs reprise =
            new RepriseJustificatifs(justificatifs, stockage, TransactionOperations.withoutTransaction(),
                    Clock.fixed(MAINTENANT, ZoneOffset.UTC));

    private Justificatif justificatif(long id, String cle) {
        Justificatif justificatif = new Justificatif();
        justificatif.setId(id);
        justificatif.setCleStockage(cle);
        when(justificatifs.findById(id)).thenReturn(Optional.of(justificatif));
        when(stockage.lire(justificatif)).thenReturn(Optional.empty());
        return justificatif;
    }

    @Test
    void importeUnFichierEncoreSurLeDisqueEtPasseLesAutresEnFichierPerdu() {
        Justificatif present = justificatif(1L, "present.pdf");
        Justificatif perdu = justificatif(2L, "perdu.pdf");
        when(justificatifs.sansContenu()).thenReturn(List.of(1L, 2L));
        when(stockage.lireAncienFichier("present.pdf")).thenReturn(Optional.of(PDF));
        when(stockage.lireAncienFichier("perdu.pdf")).thenReturn(Optional.empty());

        RepriseJustificatifs.Bilan bilan = reprise.reprendre();

        assertThat(bilan).isEqualTo(new RepriseJustificatifs.Bilan(1, 1, 0));
        verify(stockage).stocker(present, PDF);
        verify(stockage, never()).stocker(perdu, PDF);
        assertThat(perdu.getStatut()).isEqualTo(Justificatif.FICHIER_PERDU);
        assertThat(perdu.getDatePerte()).isEqualTo(MAINTENANT);
        assertThat(present.getDatePerte()).isNull();
    }

    @Test
    void neRetraiteJamaisUnJustificatifDejaPerduDejaEnBaseOuSupprime() {
        Justificatif dejaPerdu = justificatif(1L, "a.pdf");
        dejaPerdu.setStatut(Justificatif.FICHIER_PERDU);
        Justificatif dejaEnBase = justificatif(2L, "b.pdf");
        when(stockage.lire(dejaEnBase)).thenReturn(Optional.of(PDF));
        when(justificatifs.findById(3L)).thenReturn(Optional.empty());
        when(justificatifs.sansContenu()).thenReturn(List.of(1L, 2L, 3L));

        assertThat(reprise.reprendre()).isEqualTo(new RepriseJustificatifs.Bilan(0, 0, 0));

        verify(stockage, never()).lireAncienFichier(any());
        assertThat(dejaEnBase.getStatut()).isEqualTo(Justificatif.DISPONIBLE);
    }

    @Test
    void uneErreurDeLectureDuDisqueLaisseLeJustificatifPourLeDemarrageSuivant() {
        Justificatif illisible = justificatif(1L, "illisible.pdf");
        Justificatif perdu = justificatif(2L, "perdu.pdf");
        when(justificatifs.sansContenu()).thenReturn(List.of(1L, 2L));
        when(stockage.lireAncienFichier("illisible.pdf"))
                .thenThrow(new UncheckedIOException(new IOException("disque")));
        when(stockage.lireAncienFichier("perdu.pdf")).thenReturn(Optional.empty());

        reprise.run(null);

        assertThat(illisible.getStatut()).isEqualTo(Justificatif.DISPONIBLE);
        assertThat(perdu.getStatut()).isEqualTo(Justificatif.FICHIER_PERDU);
        assertThat(perdu.getDatePerte()).isEqualTo(MAINTENANT);
        assertThat(illisible.getDatePerte()).isNull();
    }

    @Test
    void sansJustificatifAReprendreNeFaitRien() {
        when(justificatifs.sansContenu()).thenReturn(List.of());

        assertThat(reprise.reprendre()).isEqualTo(new RepriseJustificatifs.Bilan(0, 0, 0));
    }
}
