package net.checkconsulting.assuranceiard.api.service.facture;

import net.checkconsulting.assuranceiard.api.service.PremierPrelevementService;
import java.util.Comparator;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.dto.DonneesContrat;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.Echeance;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import net.checkconsulting.assuranceiard.api.repository.EcheanceRepository;
import net.checkconsulting.assuranceiard.api.repository.SuiviPrelevementRepository;
import net.checkconsulting.assuranceiard.api.service.facture.EcheancierService.LigneEcheance;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-64 : enregistre les échéances d'un contrat (AC1, AC6) et de chaque nouvelle année d'assurance (AC2), avec le
 * calcul de l'échéancier d'US-22.
 */
@Service
@RequiredArgsConstructor
public class EnregistrementEcheances {

    /** AC2 et décision BA : l'échéancier d'une nouvelle année part 30 jours avant son premier prélèvement. */
    static final int AVANCE_ENVOI_JOURS = 30;
    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    private final ContratRepository contrats;
    private final DonneesContratRepository donneesContrat;
    private final EcheanceRepository echeances;
    private final SuiviPrelevementRepository suivi;
    private final EcheancierService echeancier;
    private final CalculFacture calcul;
    private final Clock horloge;

    public enum Origine { SIGNATURE, RATTRAPAGE }

    /** IGNORE : contrat non signé ou sans mandat ; ANNUEL : paiement annuel, hors périmètre. */
    public enum Resultat { ENREGISTRE, DEJA_FAIT, ANNUEL, IGNORE }

    /**
     * Premier enregistrement d'un contrat, une seule fois. Au rattrapage, les échéances passées sont « Payée », sans
     * prélèvement ni e-mail. À la signature d'un contrat habitation, l'échéancier est à envoyer.
     */
    @Transactional
    public Resultat enregistrer(long contratId, Origine origine) {
        suivi.verrouillerContrat(contratId);
        if (suivi.estEnregistre(contratId)) {
            return Resultat.DEJA_FAIT;
        }
        Contrat contrat = contrats.findById(contratId).orElseThrow();
        DonneesContrat donnees = donneesContrat.lire(contratId).orElseThrow();
        if (EcheancierService.ANNUEL.equals(donnees.paiement().frequence())) {
            return Resultat.ANNUEL;
        }
        if (EcheancierService.EN_ATTENTE_DE_SIGNATURE.equals(contrat.getStatut()) || !prelevable(donnees)) {
            return Resultat.IGNORE;
        }
        LocalDate aujourdhui = aujourdhui();
        LocalDate effet = donnees.tarif().dateEffet();
        List<LigneEcheance> calculees = echeancier.de(contrat.getStatut(), donnees).echeances();
        List<Echeance> enBase = echeances.findByContratIdOrderByDateEcheanceDescIdDesc(contratId);
        if (origine == Origine.RATTRAPAGE) {
            enBase.stream()
                    .filter(echeance -> echeance.getDateEcheance().isBefore(aujourdhui)
                            && EcheancierService.A_VENIR.equals(echeance.getStatut()))
                    .forEach(echeance -> {
                        echeance.setStatut(EcheancierService.PAYEE);
                        echeances.save(echeance);
                    });
        }
        // Décision PO, nouveaux contrats seulement (en auto, les échéances sont créées ainsi dès la génération).
        List<LigneEcheance> lignes = origine == Origine.SIGNATURE && enBase.isEmpty()
                ? premiereRegroupee(donnees, calculees) : calculees;
        // Décision BA : en auto, avec des échéances déjà annoncées, aucun mois n'est ajouté avant le premier annoncé.
        LocalDate premierAnnonce = enBase.isEmpty() || !DonneesContrat.AUTO.equals(donnees.produit()) ? null
                : suivi.mandat(contratId).map(SuiviPrelevementRepository.Mandat::premierPrelevement).orElse(null);
        List<LigneEcheance> retenues = lignes.stream()
                .filter(ligne -> premierAnnonce == null || !ligne.date().isBefore(premierAnnonce))
                .toList();
        inserer(donnees, retenues, enBase);
        LocalDate courante = EcheancierService.debutAnnee(effet, aujourdhui.isAfter(effet) ? aujourdhui : effet);
        List<LocalDate> annees = new ArrayList<>(lignes.stream()
                .map(ligne -> EcheancierService.debutAnnee(effet, ligne.date()))
                .filter(debut -> debut.isBefore(courante))
                .distinct()
                .toList());
        annees.add(courante);
        boolean aEnvoyer = origine == Origine.SIGNATURE && DonneesContrat.HABITATION.equals(donnees.produit());
        annees.forEach(debut -> suivi.enregistrerAnnee(contratId, debut, origine.name(),
                aEnvoyer && debut.equals(courante), horloge.instant()));
        return Resultat.ENREGISTRE;
    }

    /** La première échéance porte aussi les mensualités des mois d'assurance qui ne sont pas prélevés. */
    private static List<LigneEcheance> premiereRegroupee(DonneesContrat donnees, List<LigneEcheance> lignes) {
        Optional<LigneEcheance> premiere = lignes.stream().min(Comparator.comparing(LigneEcheance::date));
        if (premiere.isEmpty()) {
            return lignes;
        }
        int mensualites = PremierPrelevementService.mensualitesDuPremier(donnees.tarif().dateEffet(),
                donnees.paiement().jourPrelevement(), premiere.get().date());
        return lignes.stream()
                .map(ligne -> ligne.date().equals(premiere.get().date())
                        ? new LigneEcheance(ligne.date(),
                                ligne.montantTtc().multiply(BigDecimal.valueOf(mensualites)), ligne.statut(),
                                ligne.periodeDebut(), ligne.periodeFin())
                        : ligne)
                .toList();
    }

    /**
     * AC2 : enregistre l'année d'assurance en cours si elle manque, et la suivante à partir de 30 jours avant son
     * premier prélèvement. Renvoie le nombre d'années ajoutées, chacune avec un échéancier à envoyer.
     */
    @Transactional
    public int renouveler(long contratId) {
        suivi.verrouillerContrat(contratId);
        Contrat contrat = contrats.findById(contratId).orElseThrow();
        DonneesContrat donnees = donneesContrat.lire(contratId).orElseThrow();
        if (StatutsPrelevement.EXCLUS.contains(contrat.getStatut()) || !prelevable(donnees)
                || EcheancierService.ANNUEL.equals(donnees.paiement().frequence())) {
            return 0;
        }
        LocalDate aujourdhui = aujourdhui();
        LocalDate effet = donnees.tarif().dateEffet();
        LocalDate courante = EcheancierService.debutAnnee(effet, aujourdhui.isAfter(effet) ? aujourdhui : effet);
        LocalDate suivante = EcheancierService.debutAnnee(effet,
                EcheancierService.finAnnee(effet, courante).plusDays(1));
        int ajoutees = 0;
        for (LocalDate debut : List.of(courante, suivante)) {
            if (renouveler(donnees, debut, aujourdhui)) {
                ajoutees++;
            }
        }
        return ajoutees;
    }

    private boolean renouveler(DonneesContrat donnees, LocalDate debut, LocalDate aujourdhui) {
        LocalDate effet = donnees.tarif().dateEffet();
        LocalDate fin = donnees.tarif().dateFin();
        if (!debut.isAfter(effet) || fin != null && !debut.isBefore(fin)
                || suivi.annee(donnees.id(), debut).isPresent()) {
            return false;
        }
        List<Echeance> enBase = echeances.findByContratIdOrderByDateEcheanceDescIdDesc(donnees.id());
        List<LigneEcheance> lignes = echeancier.anneeComplete(donnees, debut, enBase);
        Optional<LocalDate> premiere = lignes.stream().map(LigneEcheance::date).min(LocalDate::compareTo);
        if (premiere.isEmpty() || aujourdhui.isBefore(premiere.get().minusDays(AVANCE_ENVOI_JOURS))) {
            return false;
        }
        // Une échéance dépassée d'une nouvelle année reste à prélever (traitement interrompu).
        inserer(donnees, lignes.stream()
                .map(ligne -> new LigneEcheance(ligne.date(), ligne.montantTtc(), EcheancierService.A_VENIR,
                        ligne.periodeDebut(), ligne.periodeFin()))
                .toList(), enBase);
        suivi.enregistrerAnnee(donnees.id(), debut, "RENOUVELLEMENT", true, horloge.instant());
        return true;
    }

    private void inserer(DonneesContrat donnees, List<LigneEcheance> lignes, List<Echeance> enBase) {
        Set<LocalDate> dejaLa = enBase.stream().map(Echeance::getDateEcheance).collect(Collectors.toSet());
        lignes.stream().filter(ligne -> !dejaLa.contains(ligne.date())).forEach(ligne -> {
            BigDecimal ttc = ligne.montantTtc();
            RepartitionTaxe.Detail detail = calcul.detail(donnees, ttc);
            Echeance echeance = new Echeance();
            echeance.setContratId(donnees.id());
            echeance.setDateEcheance(ligne.date());
            echeance.setMontantHt(detail.montantHt());
            echeance.setTaxe(detail.taxe());
            echeance.setMontantTtc(detail.montantTtc());
            echeance.setStatut(ligne.statut());
            echeances.save(echeance);
        });
    }

    /** Un échéancier mensuel prélevable : date d'effet, jour, cotisation et mandat SEPA. */
    private static boolean prelevable(DonneesContrat donnees) {
        return donnees.tarif().dateEffet() != null && donnees.tarif().cotisationMensuelle() != null
                && donnees.paiement().jourPrelevement() != null && donnees.paiement().rum() != null;
    }

    private LocalDate aujourdhui() {
        return LocalDate.ofInstant(horloge.instant(), FRANCE);
    }
}
