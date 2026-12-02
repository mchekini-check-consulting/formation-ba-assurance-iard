package net.checkconsulting.assuranceiard.api.service;

import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.config.DocumentsProperties;
import net.checkconsulting.assuranceiard.api.dto.DevisAutoDetailResponse;
import net.checkconsulting.assuranceiard.api.model.SouscripteurAuto;
import net.checkconsulting.assuranceiard.api.service.DevisAutoClientService.Dossier;
import net.checkconsulting.assuranceiard.api.service.document.ContenuDocument;
import net.checkconsulting.assuranceiard.api.service.document.ContenuDocument.Section;
import net.checkconsulting.assuranceiard.api.service.document.GabaritPdf;
import net.checkconsulting.assuranceiard.api.service.document.MiseEnForme;
import org.springframework.stereotype.Service;

/**
 * US-68, AC4 et RG6 : PDF d'un devis auto avec le gabarit T-03 (bandeau Assur'Easy, mentions de l'assureur, pied de
 * page), comme le devis habitation. Le conducteur principal n'a ni date de naissance ni adresse : nom, date de permis
 * et bonus-malus seulement.
 */
@Service
@RequiredArgsConstructor
public class DevisAutoPdfService {

    static final String MENTION_NON_CONTRACTUELLE = "Ce document n'est pas un contrat d'assurance.";
    static final String TYPE_PIED = "Devis auto";
    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");
    private static final String AUCUNE_OPTION = "Aucune option";
    private static final int VERSION = 1;

    private final GabaritPdf gabarit;
    private final DocumentsProperties reglages;
    private final Clock horloge;

    public byte[] generer(Dossier dossier) {
        DevisAutoDetailResponse devis = dossier.detail();
        ContenuDocument contenu = contenu(devis, dossier.souscripteur());
        Instant maintenant = horloge.instant();
        GabaritPdf.Pied pied = new GabaritPdf.Pied(TYPE_PIED, devis.numero(), VERSION,
                LocalDate.ofInstant(maintenant, FRANCE));
        return gabarit.rendre(contenu, pied, maintenant);
    }

    ContenuDocument contenu(DevisAutoDetailResponse devis, SouscripteurAuto souscripteur) {
        DevisAutoDetailResponse.Vehicule vehicule = devis.vehicule();
        DevisAutoDetailResponse.Conducteur conducteur = devis.conducteur();
        DocumentsProperties.Assureur assureur = reglages.assureur();
        return new ContenuDocument("Mon devis d'assurance auto", devis.numero(), List.of(
                new Section("Devis", "Numéro : " + devis.numero(),
                        "Établi le " + MiseEnForme.date(LocalDate.ofInstant(devis.dateCreation(), FRANCE)),
                        "Valable jusqu'au " + MiseEnForme.date(devis.dateFinValidite())),
                new Section("Souscripteur",
                        MiseEnForme.personne(souscripteur.getCivilite(), souscripteur.getPrenom(),
                                souscripteur.getNom()),
                        souscripteur.getAdresse() + ", " + souscripteur.getCodePostal() + " " + souscripteur.getVille()),
                new Section("Véhicule", libelleVehicule(vehicule),
                        "Immatriculation : " + valeur(vehicule.immatriculation())),
                new Section("Conducteur principal", conducteur.nom(),
                        "Date d'obtention du permis : " + MiseEnForme.date(conducteur.datePermis()),
                        "Coefficient bonus-malus : " + bonusMalus(conducteur)),
                new Section("Formule", "Formule " + devis.formule(), "Franchise : " + devis.franchise()),
                new Section("Garanties incluses", devis.garanties()),
                new Section("Options", devis.options().isEmpty() ? List.of(AUCUNE_OPTION) : devis.options()),
                Section.insecable("Cotisation TTC", MiseEnForme.montant(devis.prixMensuel()) + " par mois",
                        MiseEnForme.montant(devis.prixAnnuel()) + " par an"),
                new Section("Validité",
                        "Prix garanti jusqu'au " + MiseEnForme.date(devis.dateFinValidite()) + ".",
                        MENTION_NON_CONTRACTUELLE),
                new Section("Votre assureur", assureur.nom(), assureur.adresse(), assureur.immatriculation(),
                        assureur.controle())));
    }

    private static String libelleVehicule(DevisAutoDetailResponse.Vehicule vehicule) {
        String version = vehicule.version() == null || vehicule.version().isBlank() ? "" : " " + vehicule.version();
        return vehicule.marque() + " " + vehicule.modele() + version;
    }

    private static String bonusMalus(DevisAutoDetailResponse.Conducteur conducteur) {
        return conducteur.bonusMalus() == null ? "non renseigné" : conducteur.bonusMalus().setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    private static String valeur(String texte) {
        return texte == null || texte.isBlank() ? "non renseignée" : texte;
    }
}
