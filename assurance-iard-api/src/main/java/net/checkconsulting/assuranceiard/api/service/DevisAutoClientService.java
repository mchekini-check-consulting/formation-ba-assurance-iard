package net.checkconsulting.assuranceiard.api.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.dto.DevisAutoDetailResponse;
import net.checkconsulting.assuranceiard.api.dto.DevisAutoResumeResponse;
import net.checkconsulting.assuranceiard.api.exception.DevisInconnuException;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Conducteur;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.DevisAuto;
import net.checkconsulting.assuranceiard.api.model.SouscripteurAuto;
import net.checkconsulting.assuranceiard.api.model.Vehicule;
import net.checkconsulting.assuranceiard.api.repository.ConducteurRepository;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DevisAutoRepository;
import net.checkconsulting.assuranceiard.api.repository.SouscripteurAutoRepository;
import net.checkconsulting.assuranceiard.api.repository.VehiculeRepository;
import net.checkconsulting.assuranceiard.api.service.document.MiseEnForme;
import net.checkconsulting.assuranceiard.api.service.document.ModeleIPIDauto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-68 : « Mes devis », détail et PDF des devis auto. Un devis auto appartient au compte de son souscripteur
 * (fiche de l'étape 4) ; un autre client ne le voit jamais, même en connaissant son numéro. RG1 : un devis est valable
 * 30 jours (fin de validité enregistrée à l'étape 3) ; le jour de fin est encore valide.
 */
@Service
@RequiredArgsConstructor
public class DevisAutoClientService {

    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");
    private static final BigDecimal MOIS_PAR_AN = BigDecimal.valueOf(12);
    private static final String SANS_FRANCHISE =
            "Aucune franchise (la formule Tiers ne couvre pas les dommages au véhicule)";
    private static final String MENTION_FRANCHISE = " (selon votre formule)";
    private static final Map<String, String> CONDUCTEURS_DU_FOYER = Map.of(
            "ENFANT", "Enfant du souscripteur",
            "CONJOINT", "Conjoint du souscripteur",
            "AUTRE_PERSONNE_FOYER", "Autre personne du foyer");

    private final DevisAutoRepository devisAutos;
    private final SouscripteurAutoRepository souscripteurs;
    private final VehiculeRepository vehicules;
    private final ConducteurRepository conducteurs;
    private final ContratRepository contrats;
    private final SessionService sessionService;
    private final Clock horloge;

    /** Un devis auto et la fiche de son souscripteur : sert à la page de détail et au PDF. */
    public record Dossier(DevisAutoDetailResponse detail, SouscripteurAuto souscripteur) {
    }

    @LogMetier(champs = {"resultat.taille"})
    @Transactional(readOnly = true)
    public List<DevisAutoResumeResponse> lister(String authorization) {
        Compte compte = sessionService.compteConnecte(authorization);
        List<DevisAuto> devis = devisAutos.duCompte(compte.getId());
        if (devis.isEmpty()) {
            return List.of();
        }
        Map<Long, String> contratsDesDevis = new HashMap<>();
        contrats.findByDevisAutoIdIn(devis.stream().map(DevisAuto::getId).toList())
                .forEach(contrat -> contratsDesDevis.putIfAbsent(contrat.getDevisAutoId(), contrat.getNumero()));
        return devis.stream().map(un -> resume(un, contratsDesDevis.get(un.getId()))).toList();
    }

    @LogMetier
    @Transactional(readOnly = true)
    public DevisAutoDetailResponse detail(String authorization, Long id) {
        return dossier(authorization, id).detail();
    }

    @LogMetier
    @Transactional(readOnly = true)
    public Dossier dossier(String authorization, Long id) {
        Compte compte = sessionService.compteConnecte(authorization);
        SouscripteurAuto souscripteur = souscripteurs.findByDevisAutoId(id)
                .filter(fiche -> compte.getId().equals(fiche.getCompteId()))
                .orElseThrow(DevisInconnuException::new);
        DevisAuto devis = devisAutos.findById(id)
                .filter(un -> un.getDateFinValidite() != null && un.getFormuleChoisie() != null)
                .orElseThrow(DevisInconnuException::new);
        Vehicule vehicule = vehicules.findById(devis.getVehiculeId()).orElseThrow(DevisInconnuException::new);
        Conducteur conducteur = conducteurs.findById(devis.getConducteurId()).orElseThrow(DevisInconnuException::new);
        String numeroContrat = contrats.findByDevisAutoId(id).map(Contrat::getNumero).orElse(null);
        return new Dossier(detail(devis, vehicule, conducteur, souscripteur, numeroContrat), souscripteur);
    }

    /** « DA-2026-000042 » : l'année de création et le numéro technique du devis. */
    static String numero(DevisAuto devis) {
        return String.format("DA-%d-%06d", devis.getDateCreation().atZone(FRANCE).getYear(), devis.getId());
    }

    private DevisAutoResumeResponse resume(DevisAuto devis, String numeroContrat) {
        Optional<Vehicule> vehicule = vehicules.findById(devis.getVehiculeId());
        return new DevisAutoResumeResponse(devis.getId(), numero(devis),
                vehicule.map(Vehicule::getMarque).orElse(""), vehicule.map(Vehicule::getModele).orElse(""),
                MiseEnForme.formule(devis.getFormuleChoisie()), devis.getPrixMensuelTtc(), devis.getDateFinValidite(),
                devis.getDateCreation(), estExpire(devis, numeroContrat), numeroContrat != null, numeroContrat);
    }

    private DevisAutoDetailResponse detail(DevisAuto devis, Vehicule vehicule, Conducteur conducteur,
            SouscripteurAuto souscripteur, String numeroContrat) {
        String formule = devis.getFormuleChoisie();
        return new DevisAutoDetailResponse(devis.getId(), numero(devis),
                new DevisAutoDetailResponse.Vehicule(vehicule.getMarque(), vehicule.getModele(), vehicule.getVersion(),
                        vehicule.getImmatriculation()),
                new DevisAutoDetailResponse.Conducteur(nomConducteur(conducteur, souscripteur),
                        conducteur.getDatePermis(), conducteur.getCoefficientBonusMalus()),
                MiseEnForme.formule(formule), ModeleIPIDauto.garantiesPrincipales(formule), options(devis),
                franchise(formule), devis.getPrixMensuelTtc(), annuel(devis), devis.getDateCreation(),
                devis.getDateFinValidite(), estExpire(devis, numeroContrat), numeroContrat != null, numeroContrat);
    }

    /**
     * Le conducteur principal est le souscripteur sauf s'il a indiqué quelqu'un d'autre du foyer : le devis ne garde
     * alors pas son nom, on n'affiche que le lien avec le souscripteur.
     */
    private static String nomConducteur(Conducteur conducteur, SouscripteurAuto souscripteur) {
        String autre = CONDUCTEURS_DU_FOYER.get(conducteur.getConducteurPrincipal());
        return autre == null ? souscripteur.getPrenom() + " " + souscripteur.getNom() : autre;
    }

    /** La franchise vient de la formule choisie : elle n'est enregistrée nulle part pour le devis lui-même. */
    private static String franchise(String formule) {
        BigDecimal montant = FormuleAutoService.franchiseDe(formule);
        return montant == null ? SANS_FRANCHISE : montant.toPlainString() + " €" + MENTION_FRANCHISE;
    }

    private static List<String> options(DevisAuto devis) {
        String codes = devis.getOptionsChoisies();
        if (codes == null || codes.isBlank()) {
            return List.of();
        }
        return Arrays.stream(codes.split(",")).map(String::trim).filter(code -> !code.isEmpty())
                .map(MiseEnForme::option).toList();
    }

    private static BigDecimal annuel(DevisAuto devis) {
        if (devis.getPrixAnnuelTtc() != null) {
            return devis.getPrixAnnuelTtc();
        }
        return devis.getPrixMensuelTtc() == null ? null
                : devis.getPrixMensuelTtc().multiply(MOIS_PAR_AN).setScale(2, RoundingMode.HALF_UP);
    }

    /** Un devis devenu contrat n'est jamais expiré : son prix n'a plus à être garanti. */
    private boolean estExpire(DevisAuto devis, String numeroContrat) {
        return numeroContrat == null
                && LocalDate.ofInstant(horloge.instant(), FRANCE).isAfter(devis.getDateFinValidite());
    }
}
