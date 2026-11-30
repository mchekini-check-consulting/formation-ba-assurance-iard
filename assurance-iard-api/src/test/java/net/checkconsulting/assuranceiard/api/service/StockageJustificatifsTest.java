package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.config.JustificatifsProperties;
import net.checkconsulting.assuranceiard.api.model.Justificatif;
import net.checkconsulting.assuranceiard.api.model.JustificatifContenu;
import net.checkconsulting.assuranceiard.api.repository.JustificatifContenuRepository;
import net.checkconsulting.assuranceiard.api.service.sinistre.PiecesJointesSinistreService;
import net.checkconsulting.assuranceiard.api.utils.TypesFichier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

/** IA-241 : le fichier d'un justificatif est rangé en base ; l'ancien dossier n'est plus que lu, pour la reprise. */
class StockageJustificatifsTest {

    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-', '1'};

    @TempDir
    private Path dossier;

    private final JustificatifContenuRepository contenus = mock(JustificatifContenuRepository.class);
    private StockageJustificatifs stockage;
    private Justificatif justificatif;

    @BeforeEach
    void preparer() {
        stockage = new StockageJustificatifs(contenus, new JustificatifsProperties(dossier.toString()));
        justificatif = new Justificatif();
        justificatif.setId(12L);
        justificatif.setCleStockage("ancienne.pdf");
        justificatif.setStatut(Justificatif.FICHIER_PERDU);
        justificatif.setDatePerte(java.time.Instant.parse("2026-11-20T10:00:00Z"));
    }

    @Test
    void rangeLeFichierEnBaseAvecSonEmpreinteEtLeRendDisponible() {
        when(contenus.findByJustificatifId(12L)).thenReturn(Optional.empty());

        stockage.stocker(justificatif, PDF);

        ArgumentCaptor<JustificatifContenu> ligne = ArgumentCaptor.forClass(JustificatifContenu.class);
        verify(contenus).save(ligne.capture());
        assertThat(ligne.getValue().getJustificatifId()).isEqualTo(12L);
        assertThat(ligne.getValue().getContenu()).isEqualTo(PDF);
        assertThat(ligne.getValue().getTailleOctets()).isEqualTo(PDF.length);
        assertThat(justificatif.getCleStockage()).isEqualTo("base:justificatif_contenu/12");
        assertThat(justificatif.getEmpreinte()).isEqualTo(PiecesJointesSinistreService.empreinte(PDF));
        assertThat(justificatif.getStatut()).isEqualTo(Justificatif.DISPONIBLE);
        assertThat(justificatif.getDatePerte()).as("US-17 : plus de relance après un nouveau dépôt").isNull();
    }

    @Test
    void unNouveauDepotRemplaceLeContenuExistant() {
        JustificatifContenu existant = new JustificatifContenu();
        existant.setJustificatifId(12L);
        existant.setContenu(new byte[] {9});
        when(contenus.findByJustificatifId(12L)).thenReturn(Optional.of(existant));

        stockage.stocker(justificatif, PDF);

        verify(contenus).save(existant);
        assertThat(existant.getContenu()).isEqualTo(PDF);
    }

    @Test
    void litLeFichierEnBase() {
        JustificatifContenu ligne = new JustificatifContenu();
        ligne.setContenu(PDF);
        when(contenus.findByJustificatifId(12L)).thenReturn(Optional.of(ligne));

        assertThat(stockage.lire(justificatif)).contains(PDF);
        when(contenus.findByJustificatifId(any())).thenReturn(Optional.empty());
        assertThat(stockage.lire(justificatif)).isEmpty();
    }

    @Test
    void litUnAncienFichierEncorePresent() throws IOException {
        Files.write(dossier.resolve("ancienne.pdf"), PDF);

        assertThat(stockage.lireAncienFichier("ancienne.pdf")).contains(PDF);
    }

    @Test
    void neLitJamaisUnFichierAbsentVideTropGrosOuHorsDuDossier() throws IOException {
        Files.write(dossier.resolve("vide.pdf"), new byte[0]);
        Files.write(dossier.resolve("trop-gros.pdf"), new byte[(int) TypesFichier.TAILLE_MAX + 1]);
        Files.createDirectory(dossier.resolve("sous-dossier"));
        Path dehors = Files.write(dossier.getParent().resolve("dehors-ia241.pdf"), PDF);
        try {
            assertThat(stockage.lireAncienFichier("absente.pdf")).isEmpty();
            assertThat(stockage.lireAncienFichier("vide.pdf")).isEmpty();
            assertThat(stockage.lireAncienFichier("trop-gros.pdf")).isEmpty();
            assertThat(stockage.lireAncienFichier("sous-dossier")).isEmpty();
            assertThat(stockage.lireAncienFichier("../dehors-ia241.pdf")).isEmpty();
            assertThat(stockage.lireAncienFichier("base:justificatif_contenu/12")).isEmpty();
            assertThat(stockage.lireAncienFichier(null)).isEmpty();
            assertThat(stockage.lireAncienFichier(" ")).isEmpty();
        } finally {
            Files.deleteIfExists(dehors);
        }
    }
}
