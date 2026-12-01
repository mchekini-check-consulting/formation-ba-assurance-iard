package net.checkconsulting.assuranceiard.api.service.prelevement;

import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import net.checkconsulting.assuranceiard.api.repository.SuiviPrelevementRepository;
import net.checkconsulting.assuranceiard.api.service.facture.EnregistrementEcheances;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * US-64, AC1 : une fois la signature validée, enregistre les échéances puis envoie l'échéancier habitation (en auto, il
 * est parti avec le mandat, US-31). Un échec ne bloque pas la signature : le traitement quotidien reprend.
 */
@Slf4j
@Component
public class EcheancierALaSignature {

    private final EnregistrementEcheances enregistrement;
    private final EtapesPrelevement etapes;
    private final SuiviPrelevementRepository suivi;
    private final TransactionTemplate nouvelleTransaction;

    public EcheancierALaSignature(EnregistrementEcheances enregistrement, EtapesPrelevement etapes,
            SuiviPrelevementRepository suivi, PlatformTransactionManager transactions) {
        this.enregistrement = enregistrement;
        this.etapes = etapes;
        this.suivi = suivi;
        this.nouvelleTransaction = new TransactionTemplate(transactions);
        this.nouvelleTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void apresSignature(long contratId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    enregistrer(contratId);
                }
            });
        } else {
            enregistrer(contratId);
        }
    }

    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    void enregistrer(long contratId) {
        try {
            dansSaTransaction(() -> enregistrement.enregistrer(contratId, EnregistrementEcheances.Origine.SIGNATURE));
            // Seul l'échéancier de ce contrat est envoyé ici.
            dansSaTransaction(() -> suivi.anneeAEnvoyer(contratId).map(etapes::envoyerEcheancier));
        } catch (RuntimeException erreur) {
            log.warn("layer=service Échéancier non enregistré ou non envoyé à la signature ({})",
                    erreur.getClass().getSimpleName());
        }
    }

    private <T> void dansSaTransaction(Supplier<T> action) {
        nouvelleTransaction.executeWithoutResult(etat -> action.get());
    }
}
