package net.checkconsulting.assuranceiard.api.service.document;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import net.checkconsulting.assuranceiard.api.service.document.ContenuDocument.Section;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class GabaritPdfTest {

    private static final GabaritPdf.Pied PIED =
            new GabaritPdf.Pied("Conditions particulières", "AE-2026-000001", 2, LocalDate.of(2026, 11, 23));

    private final GabaritPdf gabarit = new GabaritPdf();

    static String page(byte[] pdf, int numero) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            PDFTextStripper extracteur = new PDFTextStripper();
            extracteur.setStartPage(numero);
            extracteur.setEndPage(numero);
            return extracteur.getText(document);
        }
    }

    static int pages(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return document.getNumberOfPages();
        }
    }

    @Test
    void uneSectionInsecableNeChangePasLEmpreinteDuContenu() {
        ContenuDocument ordinaire = new ContenuDocument("Titre", "AE-1", List.of(new Section("Prix", "1 €", "2 €")));
        ContenuDocument insecable = new ContenuDocument("Titre", "AE-1", List.of(Section.insecable("Prix", "1 €", "2 €")));

        assertThat(GabaritPdf.empreinte(insecable)).isEqualTo(GabaritPdf.empreinte(ordinaire));
        assertThat(insecable.sections().getFirst().insecable()).isTrue();
        assertThat(ordinaire.sections().getFirst().insecable()).isFalse();
    }

    @Test
    void us21LePdfRetientSaDateDeProductionEtLEmpreinteDeSonContenu() {
        ContenuDocument contenu = new ContenuDocument("Conditions particulières", "AE-2026-000001",
                List.of(new Section("Franchise", "300,00 €")));
        java.time.Instant produitLe = java.time.Instant.parse("2026-11-24T09:30:00Z");

        byte[] pdf = gabarit.rendre(contenu, PIED, produitLe);

        assertThat(gabarit.production(pdf)).contains(
                new GabaritPdf.Production(produitLe, GabaritPdf.empreinte(contenu)));
    }

    @Test
    void us21LEmpreinteNeDependQueDuContenuPasDuPiedDePage() {
        ContenuDocument contenu = new ContenuDocument("Titre", "AE-1", List.of(new Section("Franchise", "300,00 €")));
        ContenuDocument autre = new ContenuDocument("Titre", "AE-1", List.of(new Section("Franchise", "500,00 €")));

        assertThat(GabaritPdf.empreinte(contenu))
                .isEqualTo(GabaritPdf.empreinte(new ContenuDocument("Titre", "AE-1",
                        List.of(new Section("Franchise", "300,00 €")))))
                .isNotEqualTo(GabaritPdf.empreinte(autre))
                .hasSize(64);
    }

    @Test
    void us21UnPdfIllisibleNaPasDeProduction() {
        assertThat(gabarit.production(new byte[] {1, 2, 3})).isEmpty();
    }

    @Test
    void unDocumentCourtTientSurUnePageAvecSonPiedDePage() throws IOException {
        byte[] pdf = gabarit.rendre(new ContenuDocument("Mon titre", "AE-2026-000001",
                List.of(new Section("Franchise", "300,00 €"))), PIED);

        assertThat(pages(pdf)).isEqualTo(1);
        assertThat(page(pdf, 1)).contains("Assur'Easy", "Mon titre", "Franchise", "300,00 €")
                .contains("Conditions particulières · n° AE-2026-000001 · version 2 · généré le 23/11/2026 · page 1/1")
                .doesNotContain(GabaritPdf.MENTION_PROVISOIRE);
    }

    @Test
    void unLongDocumentContinueSurDesPagesNumerotees() throws IOException {
        List<String> lignes = Collections.nCopies(120, "Une ligne de garanties assez longue pour remplir la page.");
        byte[] pdf = gabarit.rendre(new ContenuDocument("Titre", "AE-2026-000001",
                List.of(new Section("Garanties", lignes), new Section("Fin", "Dernière ligne"))), PIED);

        int total = pages(pdf);
        assertThat(total).isGreaterThan(2);
        for (int numero = 1; numero <= total; numero++) {
            assertThat(page(pdf, numero)).contains("Assur'Easy").contains("page " + numero + "/" + total);
        }
        assertThat(page(pdf, total)).contains("Dernière ligne");
    }

    @Test
    void chaquePageEstEnA4AvecUnFondBlancEtLaBandeSurToutLaLargeur() {
        List<String> lignes = Collections.nCopies(120, "Une ligne de garanties assez longue pour remplir la page.");
        FormatA4.verifier(new ContenuDocument("Titre", "AE-2026-000001",
                List.of(new Section("Garanties", lignes)), false, false));
        // Projet de contrat (filigrane « PROJET ») : même format.
        FormatA4.verifier(new ContenuDocument("Projet de contrat", "D-2026-000001",
                List.of(new Section("Garanties", lignes)), false, true));
    }

    @Test
    void lesMargesFont18mmEtLeTexte11ptAvecUnInterligneDe1Virgule4() throws IOException {
        byte[] pdf = gabarit.rendre(new ContenuDocument("Titre", "AE-1",
                List.of(new Section("Garanties", "Première ligne", "Deuxième ligne"))), PIED);

        try (PDDocument document = Loader.loadPDF(pdf)) {
            List<org.apache.pdfbox.text.TextPosition> debuts = new java.util.ArrayList<>();
            PDFTextStripper releve = new PDFTextStripper() {
                @Override
                protected void writeString(String texte, List<org.apache.pdfbox.text.TextPosition> lettres) {
                    debuts.add(lettres.getFirst());
                }
            };
            releve.getText(document);
            org.apache.pdfbox.text.TextPosition premiere = debuts.get(3);
            org.apache.pdfbox.text.TextPosition deuxieme = debuts.get(4);
            assertThat(premiere.getXDirAdj()).isCloseTo(18 * 72f / 25.4f, org.assertj.core.api.Assertions.within(0.1f));
            assertThat(premiere.getFontSizeInPt()).isEqualTo(11);
            assertThat(deuxieme.getYDirAdj() - premiere.getYDirAdj())
                    .isCloseTo(11 * 1.4f, org.assertj.core.api.Assertions.within(0.1f));
        }
    }

    @Test
    void unTitreDeSectionNeResteJamaisSeulEnBasDePage() throws IOException {
        // Quel que soit le remplissage de la page, le titre « Suite » est suivi de sa première ligne sur la même page.
        for (int remplissage = 30; remplissage <= 50; remplissage++) {
            byte[] pdf = gabarit.rendre(new ContenuDocument("Titre", "AE-1", List.of(
                    new Section("Début", Collections.nCopies(remplissage, "Ligne.")),
                    new Section("Suite", "Première ligne de la suite"))), PIED);
            for (int numero = 1; numero <= pages(pdf); numero++) {
                String texte = page(pdf, numero);
                if (texte.contains("Suite")) {
                    assertThat(texte).as("remplissage %d", remplissage).contains("Première ligne de la suite");
                }
            }
        }
    }

    @Test
    void unDocumentProvisoirePorteLaMentionSurChaquePage() throws IOException {
        List<String> lignes = Collections.nCopies(80, "Texte provisoire.");
        byte[] pdf = gabarit.rendre(new ContenuDocument("Conditions générales", "CG-AUTO",
                List.of(new Section("Objet", lignes)), true), PIED);

        int total = pages(pdf);
        assertThat(total).isGreaterThan(1);
        for (int numero = 1; numero <= total; numero++) {
            assertThat(page(pdf, numero)).contains(GabaritPdf.MENTION_PROVISOIRE);
        }
    }

    @Test
    void desCaracteresInconnusDeLaPoliceNeBloquentPasLePdf() throws IOException {
        byte[] pdf = gabarit.rendre(new ContenuDocument("Titre 日本", "AE-1",
                List.of(new Section("Adresse", "rue 😀 de l'Œuvre", "IBAN •••• 4821"))), PIED);

        assertThat(page(pdf, 1)).contains("rue ? de l'Œuvre").contains("IBAN •••• 4821");
    }
}
