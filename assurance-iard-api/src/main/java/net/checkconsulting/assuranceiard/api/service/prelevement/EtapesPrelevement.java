package net.checkconsulting.assuranceiard.api.service.prelevement;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.dto.DonneesContrat;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.Echeance;
import net.checkconsulting.assuranceiard.api.model.Facture;
import net.checkconsulting.assuranceiard.api.model.HistoriqueStatutContrat;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DocumentRepository;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import net.checkconsulting.assuranceiard.api.repository.EcheanceRepository;
import net.checkconsulting.assuranceiard.api.repository.HistoriqueStatutContratRepository;
import net.checkconsulting.assuranceiard.api.repository.SuiviPrelevementRepository;
import net.checkconsulting.assuranceiard.api.repository.SuiviPrelevementRepository.Annee;
import net.checkconsulting.assuranceiard.api.repository.SuiviPrelevementRepository.EcheanceDue;
import net.checkconsulting.assuranceiard.api.service.CourrielsPrelevement;
import net.checkconsulting.assuranceiard.api.service.document.DocumentsGeneresService;
import net.checkconsulting.assuranceiard.api.service.facture.CalculFacture;
import net.checkconsulting.assuranceiard.api.service.facture.EcheancierService;
import net.checkconsulting.assuranceiard.api.service.facture.EcheancierService.LigneEcheance;
import net.checkconsulting.assuranceiard.api.service.facture.FactureService;
import net.checkconsulting.assuranceiard.api.service.facture.RepartitionTaxe;
import net.checkconsulting.assuranceiard.api.service.facture.StatutsPrelevement;
import net.checkconsulting.assuranceiard.api.utils.JoursOuvres;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-64 : les étapes unitaires du traitement, chacune dans sa transaction et protégée par un verrou (RG4 : relancée,
 * elle ne prélève, ne facture ni n'envoie deux fois).
 */
@Service
@RequiredArgsConstructor
public class EtapesPrelevement {

    static final String IMPAYE = "IMPAYE";
    static final String MOTIF_IMPAYE = "Prélèvement rejeté";
    private static final int PREAVIS_JOURS = 14;
    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    private final SuiviPrelevementRepository suivi;
    private final ContratRepository contrats;
    private final DonneesContratRepository donneesContrat;
    private final EcheanceRepository echeances;
    private final HistoriqueStatutContratRepository historique;
    private final DocumentRepository documents;
    private final DocumentsGeneresService documentsGeneres;
    private final EcheancierService echeancier;
    private final CalculFacture calcul;
    private final FactureService factures;
    private final BouchonSepa bouchon;
    private final CourrielsPrelevement courriels;
    private final Clock horloge;

    public enum Issue { PAYEE, REJETEE, MANDAT_REVOQUE, NON_PRELEVEE }

    /** AC3, AC4 : prélève une échéance arrivée à sa date, un jour ouvré seulement (RG1). */
    @Transactional
    public Issue prelever(EcheanceDue due) {
        LocalDate aujourdhui = aujourdhui();
        if (!JoursOuvres.estOuvre(aujourdhui)) {
            return Issue.NON_PRELEVEE;
        }
        suivi.verrouillerContrat(due.contratId());
        if (!suivi.verrouillerEcheanceAPrelever(due.echeanceId())) {
            return Issue.NON_PRELEVEE;
        }
        Contrat contrat = contrats.findById(due.contratId()).orElseThrow();
        DonneesContrat donnees = donneesContrat.lire(due.contratId()).orElseThrow();
        if (StatutsPrelevement.EXCLUS.contains(contrat.getStatut()) || !anneePermet(donnees, due, aujourdhui)) {
            return Issue.NON_PRELEVEE;
        }
        // La ligne d'US-22 : absente hors période du contrat, au montant en vigueur après avenant.
        Optional<LigneEcheance> ligne = echeancier.de(contrat.getStatut(), donnees).echeances().stream()
                .filter(candidate -> candidate.date().equals(due.date()))
                .findFirst();
        Optional<SuiviPrelevementRepository.Mandat> mandat = suivi.mandat(due.contratId());
        if (ligne.isEmpty() || mandat.isEmpty()) {
            return Issue.NON_PRELEVEE;
        }
        if (suivi.mandatRevoque(mandat.get().id())) {
            return Issue.MANDAT_REVOQUE;
        }
        Optional<String> rejet = bouchon.prelever(mandat.get().ibanFin());
        Echeance echeance = echeances.findById(due.echeanceId()).orElseThrow();
        if (echeance.getMontantTtc().compareTo(ligne.get().montantTtc()) != 0) {
            RepartitionTaxe.Detail detail = calcul.detail(donnees, ligne.get().montantTtc());
            echeance.setMontantHt(detail.montantHt());
            echeance.setTaxe(detail.taxe());
            echeance.setMontantTtc(detail.montantTtc());
        }
        echeance.setStatut(rejet.isPresent() ? "IMPAYEE" : EcheancierService.PAYEE);
        echeances.saveAndFlush(echeance);
        suivi.enregistrerPrelevement(due, mandat.get().id(), ligne.get().montantTtc(), horloge.instant(),
                rejet.orElse(null));
        if (rejet.isEmpty()) {
            return Issue.PAYEE;
        }
        passerImpaye(contrat);
        return Issue.REJETEE;
    }

    /** AC2 : envoie l'échéancier d'une année ; à moins de 14 jours du premier prélèvement, celui-ci est repoussé. */
    @Transactional
    public boolean envoyerEcheancier(long anneeId) {
        Optional<Annee> annee = suivi.verrouillerAEnvoyer(anneeId);
        if (annee.isEmpty()) {
            return false;
        }
        long contratId = annee.get().contratId();
        Contrat contrat = contrats.findById(contratId).orElseThrow();
        if (StatutsPrelevement.EXCLUS.contains(contrat.getStatut())) {
            return false;
        }
        DonneesContrat donnees = donneesContrat.lire(contratId).orElseThrow();
        LocalDate debut = annee.get().debut();
        LocalDate suivante = debut.plusYears(1);
        List<CourrielsPrelevement.Ligne> lignes = echeancier.de(contrat.getStatut(), donnees).echeances().stream()
                .filter(ligne -> !ligne.date().isBefore(debut) && ligne.date().isBefore(suivante))
                .map(ligne -> new CourrielsPrelevement.Ligne(ligne.date(), ligne.montantTtc()))
                .sorted(java.util.Comparator.comparing(CourrielsPrelevement.Ligne::date))
                .toList();
        if (lignes.isEmpty()) {
            return false;
        }
        SuiviPrelevementRepository.Destinataire client = suivi.destinataire(contratId).orElseThrow();
        courriels.envoyerEcheancier(client.email(), client.prenom(), new CourrielsPrelevement.Echeancier(
                donnees.numero(), lignes, donnees.paiement().ibanMasque(), donnees.paiement().rum()));
        LocalDate auPlusTot = aujourdhui().plusDays(PREAVIS_JOURS);
        suivi.marquerEnvoyee(anneeId, horloge.instant(),
                lignes.getFirst().date().isBefore(auPlusTot) ? auPlusTot : null);
        return true;
    }

    /** AC3 : génère la facture du mois d'un prélèvement accepté, conservée même si l'e-mail échoue ensuite. */
    @Transactional
    public void facturer(long prelevementId) {
        suivi.verrouillerANotifier(prelevementId)
                .filter(SuiviPrelevementRepository.ANotifier::accepte)
                .ifPresent(prelevement -> factures.pourPrelevement(prelevement.contratId(),
                        prelevement.dateEcheance()));
    }

    /** AC3, AC4 : e-mail d'un prélèvement ; accepté, avec la facture du mois en pièce jointe. */
    @Transactional
    public boolean notifier(long prelevementId) {
        Optional<SuiviPrelevementRepository.ANotifier> trouve = suivi.verrouillerANotifier(prelevementId);
        if (trouve.isEmpty()) {
            return false;
        }
        SuiviPrelevementRepository.ANotifier prelevement = trouve.get();
        SuiviPrelevementRepository.Destinataire client = suivi.destinataire(prelevement.contratId()).orElseThrow();
        String numero = donneesContrat.numero(prelevement.contratId()).orElseThrow();
        Long factureId = null;
        if (prelevement.accepte()) {
            Facture facture = factures.pourPrelevement(prelevement.contratId(), prelevement.dateEcheance());
            factureId = facture.getId();
            boolean stockee = facture.getDocumentId() != null && documents.findById(facture.getDocumentId())
                    .map(Document::getStocke).orElse(false);
            if (!stockee) {
                // PDF pas encore disponible : la facture reste enregistrée, l'e-mail partira à un prochain passage.
                return false;
            }
            courriels.envoyerFacture(client.email(), client.prenom(), numero, facture.getNumero(),
                    prelevement.dateEcheance(), prelevement.montantTtc(),
                    documentsGeneres.telecharger(facture.getDocumentId()).contenu());
        } else {
            courriels.envoyerRejet(client.email(), client.prenom(), numero, prelevement.dateEcheance(),
                    prelevement.montantTtc());
        }
        suivi.marquerNotifie(prelevementId, factureId, horloge.instant());
        return true;
    }

    private boolean anneePermet(DonneesContrat donnees, EcheanceDue due, LocalDate aujourdhui) {
        LocalDate effet = donnees.tarif().dateEffet();
        if (effet == null || due.date().isBefore(effet)) {
            return false;
        }
        return suivi.annee(due.contratId(), EcheancierService.debutAnnee(effet, due.date()))
                .map(annee -> annee.permetDePrelever(aujourdhui))
                .orElse(false);
    }

    private void passerImpaye(Contrat contrat) {
        String avant = contrat.getStatut();
        if (IMPAYE.equals(avant)) {
            return;
        }
        contrat.setStatut(IMPAYE);
        contrats.save(contrat);
        HistoriqueStatutContrat ligne = new HistoriqueStatutContrat();
        ligne.setContratId(contrat.getId());
        ligne.setStatutAvant(avant);
        ligne.setStatutApres(IMPAYE);
        ligne.setChangeLe(horloge.instant());
        ligne.setMotif(MOTIF_IMPAYE);
        ligne.setAuteur("SYSTEME");
        historique.save(ligne);
    }

    private LocalDate aujourdhui() {
        return LocalDate.ofInstant(horloge.instant(), FRANCE);
    }
}
