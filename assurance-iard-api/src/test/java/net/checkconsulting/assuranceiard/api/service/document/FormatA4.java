package net.checkconsulting.assuranceiard.api.service.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

/**
 * Contrôle commun des PDF générés : chaque page est en A4 portrait (595 × 842 pt, à 1 pt près), avec un fond blanc
 * peint jusqu'aux bords et la bande rouge d'en-tête sur toute la largeur.
 */
public final class FormatA4 {

    private static final float LARGEUR_A4 = 595;
    private static final float HAUTEUR_A4 = 842;
    private static final float TOLERANCE = 1;
    private static final int BLANC = 0xFFFFFFFF;
    private static final int ROUGE = 0xFF000000 | ChartePdf.ROUGE.getRGB();

    private FormatA4() {
    }

    /** Met le contenu en page avec le gabarit commun, puis vérifie le PDF obtenu. */
    public static void verifier(ContenuDocument contenu) {
        verifier(new GabaritPdf().rendre(contenu,
                new GabaritPdf.Pied("Type", contenu.numero(), 1, LocalDate.of(2026, 11, 23))));
    }

    public static void verifier(byte[] pdf) {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isPositive();
            PDFRenderer rendu = new PDFRenderer(document);
            for (int rang = 0; rang < document.getNumberOfPages(); rang++) {
                PDPage page = document.getPage(rang);
                assertThat(page.getMediaBox().getWidth()).as("largeur page %d", rang + 1)
                        .isCloseTo(LARGEUR_A4, within(TOLERANCE));
                assertThat(page.getMediaBox().getHeight()).as("hauteur page %d", rang + 1)
                        .isCloseTo(HAUTEUR_A4, within(TOLERANCE));
                assertThat(page.getRotation()).isZero();
                // Rendu sans fond imposé : un pixel non peint resterait transparent.
                BufferedImage image = rendu.renderImage(rang, 1, ImageType.ARGB);
                int droite = image.getWidth() - 2;
                int bas = image.getHeight() - 2;
                assertThat(image.getRGB(droite, bas)).as("fond blanc en bas à droite").isEqualTo(BLANC);
                assertThat(image.getRGB(1, bas)).as("fond blanc en bas à gauche").isEqualTo(BLANC);
                assertThat(image.getRGB(droite, image.getHeight() / 2)).as("fond blanc à droite").isEqualTo(BLANC);
                assertThat(image.getRGB(1, 2)).as("bande rouge à gauche").isEqualTo(ROUGE);
                assertThat(image.getRGB(droite, 2)).as("bande rouge jusqu'au bord droit").isEqualTo(ROUGE);
            }
        } catch (IOException erreur) {
            throw new UncheckedIOException(erreur);
        }
    }
}
