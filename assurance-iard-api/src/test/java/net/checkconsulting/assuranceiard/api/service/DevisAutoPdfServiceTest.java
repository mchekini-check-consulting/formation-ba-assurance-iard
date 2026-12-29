package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import net.checkconsulting.assuranceiard.api.config.DocumentsProperties;
import net.checkconsulting.assuranceiard.api.dto.DevisAutoDetailResponse;
import net.checkconsulting.assuranceiard.api.model.SouscripteurAuto;
import net.checkconsulting.assuranceiard.api.service.document.GabaritPdf;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class DevisAutoPdfServiceTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-02T10:00:00Z");
    private static final DocumentsProperties REGLAGES = new DocumentsProperties(
            new DocumentsProperties.Assureur("Assur'Easy SA", "1 rue de la Paix, 75002 Paris", "RCS Paris 123 456 789",
                    "Contrôlée par l'ACPR"),
            null, null, null, null, null);

    private final DevisAutoPdfService service =
            new DevisAutoPdfService(new GabaritPdf(), REGLAGES, Clock.fixed(MAINTENANT, ZoneOffset.UTC));

    private static DevisAutoDetailResponse detail(List<String> options) {
        return new DevisAutoDetailResponse(42L, "DA-2026-000042",
                new DevisAutoDetailResponse.Vehicule("Peugeot", "208", "PureTech", "AB-123-CD"),
                new DevisAutoDetailResponse.Conducteur("Sophie Leroy", LocalDate.of(2009, 6, 15),
                        new BigDecimal("0.80")),
                "Intermédiaire", List.of("Responsabilité civile (obligatoire).", "Bris de glace."), options,
                "400 € (selon votre formule)", new BigDecimal("39.90"), new BigDecimal("478.80"),
                Instant.parse("2026-11-27T10:00:00Z"), LocalDate.of(2026, 12, 27), false, false, null);
    }

    private static SouscripteurAuto souscripteur() {
        SouscripteurAuto fiche = new SouscripteurAuto();
        fiche.setCivilite("madame");
        fiche.setPrenom("Sophie");
        fiche.setNom("Leroy");
        fiche.setDateNaissance(LocalDate.of(1990, 9, 23));
        fiche.setAdresse("14 rue des Tulipes");
        fiche.setCodePostal("69003");
        fiche.setVille("Lyon");
        return fiche;
    }

    private static String texte(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    @Test
    void ac4LePdfContientToutCeQueLeTicketDemande() throws IOException {
        byte[] pdf = service.generer(new DevisAutoClientService.Dossier(detail(List.of("Bris de glace")),
                souscripteur()));

        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        net.checkconsulting.assuranceiard.api.service.document.FormatA4.verifier(pdf); // page A4, fond blanc, bande pleine largeur
        String contenu = texte(pdf);
        assertThat(contenu).contains("Mon devis d'assurance auto", "DA-2026-000042", "27/11/2026", "27/12/2026",
                "Madame Sophie Leroy", "14 rue des Tulipes", "Peugeot 208 PureTech", "AB-123-CD",
                "15/06/2009", "0,80", "Formule Intermédiaire", "400 € (selon votre formule)",
                "Responsabilité civile", "Bris de glace", "39,90 € par mois", "478,80 € par an",
                "Assur'Easy SA", "Ce document n'est pas un contrat d'assurance.", "Devis auto");
    }

    @Test
    void leBonusMalusEstEcritAvecUneVirguleSurDeuxDecimales() throws IOException {
        DevisAutoDetailResponse detail = detail(List.of());
        DevisAutoDetailResponse avec = new DevisAutoDetailResponse(detail.id(), detail.numero(), detail.vehicule(),
                new DevisAutoDetailResponse.Conducteur("Sophie Leroy", LocalDate.of(2009, 6, 15),
                        new BigDecimal("0.95")),
                detail.formule(), detail.garanties(), detail.options(), detail.franchise(), detail.prixMensuel(),
                detail.prixAnnuel(), detail.dateCreation(), detail.dateFinValidite(), false, false, null);

        String contenu = texte(service.generer(new DevisAutoClientService.Dossier(avec, souscripteur())));
        String entier = texte(service.generer(new DevisAutoClientService.Dossier(
                new DevisAutoDetailResponse(detail.id(), detail.numero(), detail.vehicule(),
                        new DevisAutoDetailResponse.Conducteur("Sophie Leroy", null, BigDecimal.ONE),
                        detail.formule(), detail.garanties(), detail.options(), detail.franchise(),
                        detail.prixMensuel(), detail.prixAnnuel(), detail.dateCreation(), detail.dateFinValidite(),
                        false, false, null), souscripteur())));

        assertThat(contenu).contains("Coefficient bonus-malus : 0,95").doesNotContain("0.95");
        assertThat(entier).contains("Coefficient bonus-malus : 1,00");
    }

    @Test
    void laCotisationTTCNeSeCoupeJamaisEntreDeuxPages() throws IOException {
        boolean cotisationPasseeALaPageSuivante = false;
        for (int garanties = 1; garanties <= 40; garanties++) {
            List<String> beaucoup = java.util.stream.IntStream.rangeClosed(1, garanties)
                    .mapToObj(rang -> "Garantie numéro " + rang).toList();
            DevisAutoDetailResponse modele = detail(List.of());
            DevisAutoDetailResponse devis = new DevisAutoDetailResponse(modele.id(), modele.numero(),
                    modele.vehicule(), modele.conducteur(), modele.formule(), beaucoup, modele.options(),
                    modele.franchise(), modele.prixMensuel(), modele.prixAnnuel(), modele.dateCreation(),
                    modele.dateFinValidite(), false, false, null);
            byte[] pdf = service.generer(new DevisAutoClientService.Dossier(devis, souscripteur()));

            try (PDDocument document = Loader.loadPDF(pdf)) {
                for (int page = 1; page <= document.getNumberOfPages(); page++) {
                    PDFTextStripper extracteur = new PDFTextStripper();
                    extracteur.setStartPage(page);
                    extracteur.setEndPage(page);
                    String texte = extracteur.getText(document);
                    boolean titre = texte.contains("Cotisation TTC");
                    boolean mensuel = texte.contains("39,90 € par mois");
                    boolean annuel = texte.contains("478,80 € par an");
                    assertThat(titre == mensuel && mensuel == annuel)
                            .as("titre, mensuel et annuel ensemble (%d garanties, page %d)", garanties, page)
                            .isTrue();
                    cotisationPasseeALaPageSuivante |= titre && page > 1;
                }
            }
        }
        assertThat(cotisationPasseeALaPageSuivante).as("le cas du saut de page est bien exercé").isTrue();
    }

    @Test
    void minimisationDesDonneesLePdfNAPasLaDateDeNaissance() throws IOException {
        String contenu = texte(service.generer(new DevisAutoClientService.Dossier(detail(List.of()),
                souscripteur())));

        assertThat(contenu).doesNotContain("23/09/1990").doesNotContain("1990");
        assertThat(contenu).contains("Aucune option");
    }

    @Test
    void unVehiculeSansVersionNiImmatriculationEtSansBonusMalusSontAffichesProprement() throws IOException {
        DevisAutoDetailResponse sansDetail = new DevisAutoDetailResponse(7L, "DA-2026-000007",
                new DevisAutoDetailResponse.Vehicule("Dacia", "Sandero", " ", null),
                new DevisAutoDetailResponse.Conducteur("Sophie Leroy", null, null),
                "Tiers", List.of("Responsabilité civile (obligatoire)."), List.of(), "Aucune franchise",
                new BigDecimal("28.40"), new BigDecimal("340.80"), Instant.parse("2026-11-27T10:00:00Z"),
                LocalDate.of(2026, 12, 27), false, false, null);

        String contenu = texte(service.generer(new DevisAutoClientService.Dossier(sansDetail, souscripteur())));

        assertThat(contenu).contains("Dacia Sandero", "non renseignée", "non renseigné");
    }
}
