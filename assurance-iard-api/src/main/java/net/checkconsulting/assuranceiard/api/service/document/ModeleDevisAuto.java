package net.checkconsulting.assuranceiard.api.service.document;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import net.checkconsulting.assuranceiard.api.model.Conducteur;
import net.checkconsulting.assuranceiard.api.model.DevisAuto;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.model.Vehicule;
import net.checkconsulting.assuranceiard.api.repository.ConducteurRepository;
import net.checkconsulting.assuranceiard.api.repository.DevisAutoRepository;
import net.checkconsulting.assuranceiard.api.repository.VehiculeRepository;
import net.checkconsulting.assuranceiard.api.service.FormuleAutoService;
import org.springframework.stereotype.Component;

/**
 * US-30 AC10 : PDF devis auto (véhicule, conducteur, formule, options, franchise, tarif TTC, date de validité).
 * La référence du document = identifiant du devis auto (converti en chaîne).
 * La franchise est lue depuis la même source que l'étape 3 (FormuleAutoService.franchiseDe).
 */
@Component
public class ModeleDevisAuto implements ModeleDocument {

    private final DevisAutoRepository devisAutos;
    private final VehiculeRepository vehicules;
    private final ConducteurRepository conducteurs;

    public ModeleDevisAuto(DevisAutoRepository devisAutos, VehiculeRepository vehicules,
            ConducteurRepository conducteurs) {
        this.devisAutos = devisAutos;
        this.vehicules = vehicules;
        this.conducteurs = conducteurs;
    }

    @Override
    public TypeDocument type() {
        return TypeDocument.DEVIS;
    }

    @Override
    public boolean convientA(Document document) {
        if (document.getReference() == null) return false;
        try {
            Long.parseLong(document.getReference());
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    @Override
    public ContenuDocument rediger(Document document) {
        Long id = Long.parseLong(document.getReference());
        DevisAuto d = devisAutos.findById(id)
                .orElseThrow(() -> new IllegalStateException("DevisAuto introuvable : id=" + id));
        Vehicule v = vehicules.findById(d.getVehiculeId())
                .orElseThrow(() -> new IllegalStateException("Véhicule introuvable pour le devis " + id));
        Conducteur c = conducteurs.findById(d.getConducteurId())
                .orElseThrow(() -> new IllegalStateException("Conducteur introuvable pour le devis " + id));

        List<ContenuDocument.Section> sections = new ArrayList<>();

        sections.add(new ContenuDocument.Section("Devis",
                "Référence : " + d.getId(),
                "Date : " + MiseEnForme.date(LocalDate.now()),
                "Validité : " + (d.getDateFinValidite() != null
                        ? MiseEnForme.date(d.getDateFinValidite()) : "30 jours")));

        sections.add(vehiculeSection(v));
        sections.add(conducteurSection(c));

        sections.add(new ContenuDocument.Section("Formule choisie",
                "Formule : " + MiseEnForme.formule(d.getFormuleChoisie())));

        sections.add(new ContenuDocument.Section("Options", optionsTexte(d)));

        String formule = d.getFormuleChoisie();
        BigDecimal franchise = FormuleAutoService.franchiseDe(formule);
        String texteFranchise = formule == null ? "Formule non encore choisie"
                : franchise != null ? MiseEnForme.montant(franchise) : "Sans franchise (formule Tiers)";
        sections.add(new ContenuDocument.Section("Franchise", texteFranchise));

        sections.add(new ContenuDocument.Section("Tarif TTC",
                d.getPrixMensuelTtc() != null ? "Mensuel : " + MiseEnForme.montant(d.getPrixMensuelTtc()) : "Prix non calculé",
                d.getPrixAnnuelTtc() != null ? "Annuel : " + MiseEnForme.montant(d.getPrixAnnuelTtc()) : ""));

        return new ContenuDocument("Devis assurance automobile", "DEVIS-AUTO-" + d.getId(), sections);
    }

    private ContenuDocument.Section vehiculeSection(Vehicule v) {
        List<String> lignes = new ArrayList<>();
        String nom = v.getMarque() + " " + v.getModele();
        if (v.getVersion() != null) nom += " – " + v.getVersion();
        lignes.add(nom);
        lignes.add("Énergie : " + v.getEnergie());
        if (v.getImmatriculation() != null) lignes.add("Immatriculation : " + v.getImmatriculation());
        if (v.getValeurEstimee() != null) lignes.add("Valeur estimée : " + MiseEnForme.montant(v.getValeurEstimee()));
        return new ContenuDocument.Section("Véhicule", lignes);
    }

    private ContenuDocument.Section conducteurSection(Conducteur c) {
        List<String> lignes = new ArrayList<>();
        lignes.add("Date de naissance : " + MiseEnForme.date(c.getDateNaissance()));
        lignes.add("Date du permis : " + MiseEnForme.date(c.getDatePermis()));
        if (c.getCoefficientBonusMalus() != null) {
            lignes.add("Bonus-malus : " + c.getCoefficientBonusMalus());
        }
        return new ContenuDocument.Section("Conducteur principal", lignes);
    }

    private String optionsTexte(DevisAuto d) {
        if (d.getOptionsChoisies() == null || d.getOptionsChoisies().isBlank()) return "Aucune option.";
        String[] codes = d.getOptionsChoisies().split(",");
        List<String> libelles = new ArrayList<>();
        for (String code : codes) libelles.add(MiseEnForme.option(code.trim()));
        return String.join(", ", libelles);
    }
}
