package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.checkconsulting.assuranceiard.api.dto.DonneesDevisPdf;
import net.checkconsulting.assuranceiard.api.dto.LogementDevis;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;

/** T-03 : la charte est partagée avec les documents générés ; le PDF du devis habitation reste identique. */
class DevisPdfNonRegressionTest {

    private static final String TEXTE_ATTENDU = String.join("\n",
            "Assur'Easy",
            "Mon devis d'assurance habitation",
            "Logement",
            "Appartement de 60 m²",
            "12 rue des Lilas, 75001 Paris",
            "Formule",
            "Sérénité - franchise 300 €",
            "Options",
            "Objets de valeur",
            "Protection juridique",
            "Tarif TTC",
            "18,50 € par mois",
            "222,00 € par an",
            "Validité",
            "Devis valable jusqu'au 05/12/2026 : prix garanti jusqu'à cette date.",
            "Ce document n'est pas un contrat d'assurance.");

    private static DonneesDevisPdf donnees() {
        LogementDevis logement = new LogementDevis("locataire", "principale", "appartement", "12 rue des Lilas",
                "75001", "Paris", "60", "3", null, null, null, null, null, null, null, null);
        return new DonneesDevisPdf(logement, "serenite", List.of("objets-valeur", "protection-juridique"), "300",
                new BigDecimal("18.50"), new BigDecimal("222.00"), LocalDate.of(2026, 12, 5));
    }

    @Test
    void leTexteEtSaMiseEnPageSontInchanges() throws IOException {
        byte[] pdf = new DevisPdfService().generer(donnees());

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            PDFTextStripper extracteur = new PDFTextStripper();
            extracteur.setLineSeparator("\n");
            assertThat(extracteur.getText(document).strip()).isEqualTo(TEXTE_ATTENDU);

            Positions positions = new Positions();
            positions.getText(document);
            assertThat(String.join(" | ", positions.lignes)).isEqualTo(POSITIONS_ATTENDUES);
        }
    }

    /** Relevé « texte@x,y-taille » du début de chaque ligne (marges de 18 mm, interligne 1,4). */
    private static final String POSITIONS_ATTENDUES = String.join(" | ",
            "Assur'Easy@51.0,46.0-18.0",
            "Mon devis d'assurance habitation@51.0,131.0-18.0",
            "Logement@51.0,160.4-13.0",
            "Appartement de 60 m²@51.0,182.8-11.0",
            "12 rue des Lilas, 75001 Paris@51.0,198.2-11.0",
            "Formule@51.0,227.6-13.0",
            "Sérénité - franchise 300 €@51.0,250.0-11.0",
            "Options@51.0,279.4-13.0",
            "Objets de valeur@51.0,301.8-11.0",
            "Protection juridique@51.0,317.2-11.0",
            "Tarif TTC@51.0,346.6-13.0",
            "18,50 € par mois@51.0,369.0-11.0",
            "222,00 € par an@51.0,384.4-11.0",
            "Validité@51.0,413.8-13.0",
            "Devis valable jusqu'au 05/12/2026 : prix garanti jusqu'à cette date.@51.0,436.2-11.0",
            "Ce document n'est pas un contrat d'assurance.@51.0,451.6-11.0");

    /** Position et taille du début de chaque ligne : la mise en page n'a pas bougé. */
    private static final class Positions extends PDFTextStripper {
        private final List<String> lignes = new ArrayList<>();

        private Positions() throws IOException {
            super();
        }

        @Override
        protected void writeString(String texte, List<TextPosition> lettres) {
            lignes.add(position(texte, lettres.get(0)));
        }

        private static String position(String texte, TextPosition lettre) {
            return String.format(Locale.ROOT, "%s@%.1f,%.1f-%.1f", texte, lettre.getXDirAdj(), lettre.getYDirAdj(),
                    lettre.getFontSizeInPt());
        }
    }
}
