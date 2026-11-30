package net.checkconsulting.assuranceiard.api.service.document;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import net.checkconsulting.assuranceiard.api.config.DocumentsProperties;
import net.checkconsulting.assuranceiard.api.dto.DonneesContrat;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import org.springframework.stereotype.Component;

/** US-17, AC1-AC2, RG2 : attestation d'assurance habitation, disponible dès la signature. */
@Component
public class ModeleAttestationHabitation implements ModeleDocument {

    private final DonneesContratRepository contrats;
    private final DocumentsProperties reglages;

    public ModeleAttestationHabitation(DonneesContratRepository contrats, DocumentsProperties reglages) {
        this.contrats = contrats;
        this.reglages = reglages;
    }

    @Override
    public TypeDocument type() {
        return TypeDocument.ATTESTATION;
    }

    @Override
    public boolean convientA(Document document) {
        return document.getContratId() != null
                && DonneesContrat.HABITATION.equals(contrats.produit(document.getContratId()).orElse(null));
    }

    @Override
    public ContenuDocument rediger(Document document) {
        DonneesContrat contrat = contrats.lire(document.getContratId())
                .orElseThrow(() -> new IllegalStateException("Contrat introuvable : " + document.getContratId()));
        DonneesContrat.Souscripteur souscripteur = contrat.souscripteur();
        DonneesContrat.Logement logement = contrat.logement();
        LocalDate effet = contrat.tarif().dateEffet();
        LocalDate fin = contrat.tarif().dateFin() != null ? contrat.tarif().dateFin()
                : effet.plusYears(1).minusDays(1);

        List<ContenuDocument.Section> sections = new ArrayList<>();
        sections.add(new ContenuDocument.Section("Assuré",
                MiseEnForme.personne(souscripteur.civilite(), souscripteur.prenom(), souscripteur.nom())));
        sections.add(new ContenuDocument.Section("Logement assuré",
                logement.adresse() + ", " + logement.codePostal() + " " + logement.ville()));
        sections.add(new ContenuDocument.Section("Contrat",
                "Contrat d'assurance habitation n° " + contrat.numero(),
                "Formule : " + MiseEnForme.formule(contrat.formule())));
        sections.add(new ContenuDocument.Section("Garanties", reglages.garantiesDe(contrat.formule())));
        sections.add(new ContenuDocument.Section("Période de validité",
                "Du " + MiseEnForme.date(effet) + " au " + MiseEnForme.date(fin) + ", sous réserve du paiement "
                        + "des cotisations.",
                "La présente attestation ne peut engager l'assureur au-delà des conditions du contrat."));
        return new ContenuDocument("Attestation d'assurance habitation", contrat.numero(), sections);
    }
}
