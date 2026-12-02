package net.checkconsulting.assuranceiard.api.service.impaye;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.config.ConnexionProperties;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.HistoriqueStatutContrat;
import net.checkconsulting.assuranceiard.api.model.ProcedureImpaye;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.EcheanceRepository;
import net.checkconsulting.assuranceiard.api.repository.HistoriqueStatutContratRepository;
import net.checkconsulting.assuranceiard.api.repository.ProcedureImpayes;
import net.checkconsulting.assuranceiard.api.repository.SuiviImpayesRepository;
import net.checkconsulting.assuranceiard.api.repository.SuiviImpayesRepository.Destinataire;
import net.checkconsulting.assuranceiard.api.service.document.DemandeDocument;
import net.checkconsulting.assuranceiard.api.service.document.DocumentsGeneresService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-65 : étapes unitaires de la procédure d'impayé, chacune dans sa transaction et protégée par un verrou SQL
 * (idempotence : relancée, elle ne crée pas de doublon).
 */
@Service
@RequiredArgsConstructor
public class EtapesImpaye {

    static final String SUSPENDU = "SUSPENDU";
    static final String RESILIE = "RESILIE";
    static final String ACTIF = "ACTIF";
    static final String IMPAYEE = "IMPAYEE";
    static final String PAYEE = "PAYEE";
    private static final String IMPAYE = "IMPAYE";
    private static final String CHEMIN_CONTRAT = "/espace-client/contrats/";
    private static final String AUTEUR = "SYSTEME";
    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    private final SuiviImpayesRepository suivi;
    private final ContratRepository contrats;
    private final EcheanceRepository echeances;
    private final ProcedureImpayes procedures;
    private final HistoriqueStatutContratRepository historique;
    private final DocumentsGeneresService documentsGeneres;
    private final SmtpEnvoiRelanceImpaye mailRelance;
    private final SmtpEnvoiMiseEnDemeure mailMiseEnDemeure;
    private final SmtpEnvoiSuspensionImpaye mailSuspension;
    private final SmtpEnvoiResiliationImpaye mailResiliation;
    private final SmtpEnvoiRegularisationImpaye mailRegularisation;
    private final ConnexionProperties proprietes;
    private final Clock horloge;

    /** Crée la procédure et envoie la relance pour un contrat IMPAYÉ sans procédure active. */
    @Transactional
    public void relancer(long contratId) {
        suivi.verrouillerContrat(contratId);
        // Idempotence : si une procédure active existe déjà, ne pas en créer une seconde.
        if (procedures.activeParContrat(contratId).isPresent()) {
            return;
        }
        BigDecimal montant = suivi.montantDu(contratId).orElse(BigDecimal.ZERO);
        if (montant.compareTo(BigDecimal.ZERO) == 0) {
            return;
        }
        ProcedureImpaye proc = new ProcedureImpaye();
        proc.setContratId(contratId);
        proc.setMontantDu(montant);
        proc.setRelanceLe(horloge.instant());
        proc.setCreeeLe(horloge.instant());
        procedures.saveAndFlush(proc);

        tracerHistorique(contratId, IMPAYE, IMPAYE, "Relance impayé envoyée");

        Destinataire dest = suivi.destinataire(contratId).orElseThrow();
        Contrat contrat = contrats.findById(contratId).orElseThrow();
        String lien = proprietes.urlFrontend() + CHEMIN_CONTRAT + contrat.getNumero();
        mailRelance.envoyer(dest.email(), dest.prenom(), contrat.getNumero(), montant, lien);
    }

    /** Met en demeure une procédure active : génère le PDF, l'enregistre, envoie l'e-mail. */
    @Transactional
    public void mettreEnDemeure(long procedureId) {
        suivi.verrouillerProcedure(procedureId);
        ProcedureImpaye proc = procedures.findById(procedureId).orElseThrow();
        if (proc.getMiseEnDemeureLe() != null) {
            return; // Idempotence
        }
        suivi.verrouillerContrat(proc.getContratId());
        // Recalcul du montant dû (un 2e rejet a pu s'ajouter).
        suivi.montantDu(proc.getContratId()).ifPresent(proc::setMontantDu);

        Contrat contrat = contrats.findById(proc.getContratId()).orElseThrow();
        Document document = documentsGeneres.generer(DemandeDocument.duContrat(TypeDocument.MISE_EN_DEMEURE,
                proc.getContratId(), "Mise en demeure US-65"));
        proc.setMiseEnDemeureLe(horloge.instant());
        proc.setMiseEnDemereDocId(document.getId());
        procedures.save(proc);

        tracerHistorique(proc.getContratId(), IMPAYE, IMPAYE, "Mise en demeure envoyée");

        Destinataire dest = suivi.destinataire(proc.getContratId()).orElseThrow();
        LocalDate aujourd_hui = LocalDate.ofInstant(horloge.instant(), FRANCE);
        LocalDate dateSuspension = aujourd_hui.plusDays(30);
        LocalDate dateResiliation = dateSuspension.plusDays(10);
        byte[] pdf = Boolean.TRUE.equals(document.getStocke())
                ? documentsGeneres.telecharger(document.getId()).contenu() : null;
        String lien = proprietes.urlFrontend() + CHEMIN_CONTRAT + contrat.getNumero();
        mailMiseEnDemeure.envoyer(dest.email(), dest.prenom(), contrat.getNumero(), proc.getMontantDu(),
                dateSuspension, dateResiliation, lien, pdf);
    }

    /** Suspend le contrat d'une procédure dont la mise en demeure date de plus de 30 jours. */
    @Transactional
    public void suspendre(long procedureId) {
        suivi.verrouillerProcedure(procedureId);
        ProcedureImpaye proc = procedures.findById(procedureId).orElseThrow();
        if (proc.getSuspensionLe() != null) {
            return;
        }
        suivi.verrouillerContrat(proc.getContratId());
        suivi.montantDu(proc.getContratId()).ifPresent(proc::setMontantDu);

        Contrat contrat = contrats.findById(proc.getContratId()).orElseThrow();
        String avant = contrat.getStatut();
        contrat.setStatut(SUSPENDU);
        contrats.save(contrat);
        proc.setSuspensionLe(horloge.instant());
        procedures.save(proc);

        tracerHistorique(proc.getContratId(), avant, SUSPENDU, "Suspension pour impayé");

        Destinataire dest = suivi.destinataire(proc.getContratId()).orElseThrow();
        LocalDate dateResiliation = LocalDate.ofInstant(horloge.instant(), FRANCE).plusDays(10);
        String lien = proprietes.urlFrontend() + CHEMIN_CONTRAT + contrat.getNumero();
        mailSuspension.envoyer(dest.email(), dest.prenom(), contrat.getNumero(), proc.getMontantDu(),
                dateResiliation, lien);
    }

    /** Résilie le contrat d'une procédure suspendue depuis plus de 10 jours. */
    @Transactional
    public void resilier(long procedureId) {
        suivi.verrouillerProcedure(procedureId);
        ProcedureImpaye proc = procedures.findById(procedureId).orElseThrow();
        if (proc.getResiliationLe() != null) {
            return;
        }
        suivi.verrouillerContrat(proc.getContratId());

        Contrat contrat = contrats.findById(proc.getContratId()).orElseThrow();
        String avant = contrat.getStatut();
        contrat.setStatut(RESILIE);
        contrats.save(contrat);
        proc.setResiliationLe(horloge.instant());
        procedures.save(proc);

        tracerHistorique(proc.getContratId(), avant, RESILIE, "Résiliation pour impayé");

        Destinataire dest = suivi.destinataire(proc.getContratId()).orElseThrow();
        String lien = proprietes.urlFrontend() + CHEMIN_CONTRAT + contrat.getNumero();
        mailResiliation.envoyer(dest.email(), dest.prenom(), contrat.getNumero(), proc.getMontantDu(), lien);
    }

    /**
     * AC5 : régularisation (bouchon) — passe les échéances IMPAYÉE à PAYÉE, remet le contrat à ACTIF,
     * clôt la procédure et fixe la reprise des garanties au lendemain à 12h (Europe/Paris, informatif).
     * Ne vérifie pas le montant (bouchon : tout paiement est accepté).
     */
    @Transactional
    public void regulariser(long contratId) {
        suivi.verrouillerContrat(contratId);
        ProcedureImpaye proc = procedures.activeParContrat(contratId)
                .orElseThrow(() -> new IllegalStateException("Pas de procédure active pour le contrat " + contratId));

        // Passer toutes les échéances IMPAYÉE à PAYÉE.
        echeances.findByContratIdOrderByDateEcheanceAscIdAsc(contratId).stream()
                .filter(e -> IMPAYEE.equals(e.getStatut()))
                .forEach(e -> { e.setStatut(PAYEE); echeances.save(e); });

        Contrat contrat = contrats.findById(contratId).orElseThrow();
        String avant = contrat.getStatut();
        contrat.setStatut(ACTIF);
        contrats.save(contrat);

        // Garanties reprises le lendemain à 12h Europe/Paris.
        ZonedDateTime lendemain12h = LocalDate.ofInstant(horloge.instant(), FRANCE)
                .plusDays(1).atTime(LocalTime.of(12, 0)).atZone(FRANCE);
        proc.setRegulariseeLe(horloge.instant());
        proc.setGarantiesReprisesLe(lendemain12h.toInstant());
        procedures.save(proc);

        tracerHistorique(contratId, avant, ACTIF, "Régularisation impayé");

        Destinataire dest = suivi.destinataire(contratId).orElseThrow();
        String lien = proprietes.urlFrontend() + CHEMIN_CONTRAT + contrat.getNumero();
        mailRegularisation.envoyer(dest.email(), dest.prenom(), contrat.getNumero(),
                proc.getMontantDu(), lendemain12h.toLocalDate(), lien);
    }

    private void tracerHistorique(long contratId, String avant, String apres, String motif) {
        HistoriqueStatutContrat h = new HistoriqueStatutContrat();
        h.setContratId(contratId);
        h.setStatutAvant(avant);
        h.setStatutApres(apres);
        h.setChangeLe(horloge.instant());
        h.setMotif(motif);
        h.setAuteur(AUTEUR);
        historique.save(h);
    }

}
