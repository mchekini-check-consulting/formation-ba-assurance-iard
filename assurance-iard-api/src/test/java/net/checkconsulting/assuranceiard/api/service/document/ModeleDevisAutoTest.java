package net.checkconsulting.assuranceiard.api.service.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.stream.Collectors;
import net.checkconsulting.assuranceiard.api.model.Conducteur;
import net.checkconsulting.assuranceiard.api.model.DevisAuto;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.model.Vehicule;
import net.checkconsulting.assuranceiard.api.repository.ConducteurRepository;
import net.checkconsulting.assuranceiard.api.repository.DevisAutoRepository;
import net.checkconsulting.assuranceiard.api.repository.VehiculeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ModeleDevisAutoTest {

    private final DevisAutoRepository devisAutos = mock(DevisAutoRepository.class);
    private final VehiculeRepository vehicules = mock(VehiculeRepository.class);
    private final ConducteurRepository conducteurs = mock(ConducteurRepository.class);
    private final ModeleDevisAuto modele = new ModeleDevisAuto(devisAutos, vehicules, conducteurs);

    private DevisAuto devisAuto;
    private Vehicule vehicule;
    private Conducteur conducteur;

    @BeforeEach
    void setUp() {
        vehicule = new Vehicule();
        vehicule.setId(10L);
        vehicule.setMarque("Peugeot");
        vehicule.setModele("308");
        vehicule.setEnergie("ESSENCE");
        vehicule.setValeurEstimee(new BigDecimal("12000.00"));

        conducteur = new Conducteur();
        conducteur.setId(20L);
        conducteur.setDateNaissance(LocalDate.of(1990, 6, 15));
        conducteur.setDatePermis(LocalDate.of(2010, 3, 20));
        conducteur.setCoefficientBonusMalus(new BigDecimal("0.90"));

        devisAuto = new DevisAuto();
        devisAuto.setId(7L);
        devisAuto.setVehiculeId(10L);
        devisAuto.setConducteurId(20L);
        devisAuto.setFormuleChoisie("INTER");
        devisAuto.setOptionsChoisies("ASSISTANCE_0KM");
        devisAuto.setChoixDifferentDuConseil(false);
        devisAuto.setPrixMensuelTtc(new BigDecimal("55.00"));
        devisAuto.setPrixAnnuelTtc(new BigDecimal("660.00"));
        devisAuto.setDateFinValidite(LocalDate.of(2027, 1, 1));

        when(devisAutos.findById(7L)).thenReturn(Optional.of(devisAuto));
        when(vehicules.findById(10L)).thenReturn(Optional.of(vehicule));
        when(conducteurs.findById(20L)).thenReturn(Optional.of(conducteur));
    }

    @Test
    void typeEstDEVIS() {
        assertThat(modele.type()).isEqualTo(TypeDocument.DEVIS);
    }

    @Test
    void convientA_referenceNullRetourneFalse() {
        Document doc = new Document();
        doc.setReference(null);
        assertThat(modele.convientA(doc)).isFalse();
    }

    @Test
    void convientA_referenceNumeriqueRetourneTrue() {
        Document doc = new Document();
        doc.setReference("7");
        assertThat(modele.convientA(doc)).isTrue();
    }

    @Test
    void rediger_produireUneRubriqueDevisAvecReference() {
        Document doc = new Document();
        doc.setReference("7");

        ContenuDocument contenu = modele.rediger(doc);
        FormatA4.verifier(contenu); // page A4, fond blanc, bande pleine largeur

        assertThat(contenu.titre()).contains("Devis assurance automobile");
        assertThat(contenu.numero()).isEqualTo("DEVIS-AUTO-7");
        String texteDevis = sectionTexte(contenu, "Devis");
        assertThat(texteDevis).contains("Référence : 7");
    }

    @Test
    void rediger_contientLaFormuleChoisie() {
        Document doc = new Document();
        doc.setReference("7");

        ContenuDocument contenu = modele.rediger(doc);

        String texteFormule = sectionTexte(contenu, "Formule choisie");
        assertThat(texteFormule).contains("Intermédiaire");
    }

    @Test
    void rediger_contientLesOptions() {
        Document doc = new Document();
        doc.setReference("7");

        ContenuDocument contenu = modele.rediger(doc);

        String texteOptions = sectionTexte(contenu, "Options");
        assertThat(texteOptions).contains("Assistance");
    }

    @Test
    void rediger_contientLaFranchiseInterMediaire() {
        Document doc = new Document();
        doc.setReference("7");

        ContenuDocument contenu = modele.rediger(doc);

        String texteFranchise = sectionTexte(contenu, "Franchise");
        assertThat(texteFranchise).contains("400");
    }

    @Test
    void rediger_sansOptionsFranchiseTiers() {
        devisAuto.setFormuleChoisie("TIERS");
        devisAuto.setOptionsChoisies(null);
        Document doc = new Document();
        doc.setReference("7");

        ContenuDocument contenu = modele.rediger(doc);

        assertThat(sectionTexte(contenu, "Options")).contains("Aucune option");
        assertThat(sectionTexte(contenu, "Franchise")).contains("Tiers");
    }

    @Test
    void rediger_contientTotalTtcMensuelEtAnnuel() {
        Document doc = new Document();
        doc.setReference("7");

        ContenuDocument contenu = modele.rediger(doc);

        String texteTarif = sectionTexte(contenu, "Tarif TTC");
        assertThat(texteTarif).contains("55");
        assertThat(texteTarif).contains("660");
    }

    @Test
    void rediger_contientDateDeValidite() {
        Document doc = new Document();
        doc.setReference("7");

        ContenuDocument contenu = modele.rediger(doc);

        String texteDevis = sectionTexte(contenu, "Devis");
        assertThat(texteDevis).contains("01/01/2027");
    }

    @Test
    void rediger_sansDateFinValiditeAffiche30Jours() {
        devisAuto.setDateFinValidite(null);
        Document doc = new Document();
        doc.setReference("7");

        ContenuDocument contenu = modele.rediger(doc);

        assertThat(sectionTexte(contenu, "Devis")).contains("30 jours");
    }

    @Test
    void rediger_contientVehiculeEtConducteur() {
        Document doc = new Document();
        doc.setReference("7");

        ContenuDocument contenu = modele.rediger(doc);

        assertThat(sectionTexte(contenu, "Véhicule")).contains("Peugeot").contains("308");
        assertThat(sectionTexte(contenu, "Conducteur principal")).contains("15/06/1990");
    }

    @Test
    void rediger_leveExceptionSiDevisIntrouvable() {
        when(devisAutos.findById(99L)).thenReturn(Optional.empty());
        Document doc = new Document();
        doc.setReference("99");

        assertThatThrownBy(() -> modele.rediger(doc))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("99");
    }

    @Test
    void rediger_formuleNullNeLevePasDeNpe() {
        devisAuto.setFormuleChoisie(null);
        devisAuto.setOptionsChoisies(null);
        Document doc = new Document();
        doc.setReference("7");

        ContenuDocument contenu = modele.rediger(doc);

        assertThat(sectionTexte(contenu, "Formule choisie")).contains("non renseignée");
        assertThat(sectionTexte(contenu, "Franchise")).contains("non encore choisie");
    }

    @Test
    void rediger_franchiseTrEst500Euros() {
        devisAuto.setFormuleChoisie("TR");
        Document doc = new Document();
        doc.setReference("7");

        ContenuDocument contenu = modele.rediger(doc);

        assertThat(sectionTexte(contenu, "Franchise")).contains("500");
    }

    private String sectionTexte(ContenuDocument contenu, String titre) {
        return contenu.sections().stream()
                .filter(s -> s.titre().equals(titre))
                .flatMap(s -> s.lignes().stream())
                .collect(Collectors.joining(" "));
    }
}
