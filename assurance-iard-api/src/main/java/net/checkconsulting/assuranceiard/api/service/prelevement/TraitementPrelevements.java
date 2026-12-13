package net.checkconsulting.assuranceiard.api.service.prelevement;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.logging.Niveau;
import net.checkconsulting.assuranceiard.api.repository.SuiviPrelevementRepository;
import net.checkconsulting.assuranceiard.api.service.facture.EnregistrementEcheances;
import net.checkconsulting.assuranceiard.api.service.facture.EnregistrementEcheances.Origine;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * US-64 : traitement quotidien (RG4). Chaque contrat est traité à part : une erreur n'arrête pas les autres. Le
 * journal ne contient que des nombres (RG6).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TraitementPrelevements {

    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    private final SuiviPrelevementRepository suivi;
    private final EnregistrementEcheances enregistrement;
    private final EtapesPrelevement etapes;
    private final Clock horloge;

    /** Les nombres d'un passage. */
    public static final class Bilan {
        int rattrapes;
        int annuelsIgnores;
        int anneesAjoutees;
        int echeanciersEnvoyes;
        int traitees;
        int payees;
        int rejetees;
        int mandatsRevoques;
        int notifications;
        int erreurs;
    }

    /** AC6 : à la mise en ligne (et à chaque démarrage, sans effet ensuite), sans prélèvement ni e-mail. */
    @EventListener(ApplicationReadyEvent.class)
    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    @LogMetier(action = "Rattrapage des échéances au démarrage : "
            + "{resultat|échéance rattrapée|échéances rattrapées}",
            niveau = Niveau.INFO, niveauEchec = Niveau.ERROR)
    public int rattraperAuDemarrage() {
        try {
            Bilan bilan = new Bilan();
            rattraper(bilan);
            return bilan.rattrapes;
        } catch (RuntimeException erreur) {
            log.error("layer=service Rattrapage des échéances non abouti ({})", erreur.getClass().getSimpleName());
            return 0;
        }
    }

    @Scheduled(cron = "${assurance.prelevements.cron:0 0 8 * * *}", zone = "Europe/Paris")
    @LogMetier(action = "Traitement quotidien des prélèvements : {resultat|prélèvement traité|prélèvements traités}",
            niveau = Niveau.INFO, niveauEchec = Niveau.ERROR)
    public int executerChaqueJour() {
        return executer().traitees;
    }

    public Bilan executer() {
        Bilan bilan = new Bilan();
        rattraper(bilan);
        pourChacun(suivi.contratsEnregistres(), bilan,
                contratId -> bilan.anneesAjoutees += enregistrement.renouveler(contratId));
        pourChacun(suivi.anneesAEnvoyer(), bilan, anneeId -> {
            if (etapes.envoyerEcheancier(anneeId)) {
                bilan.echeanciersEnvoyes++;
            }
        });
        pourChacun(suivi.echeancesDues(LocalDate.ofInstant(horloge.instant(), FRANCE)), bilan, due -> {
            switch (etapes.prelever(due)) {
                case PAYEE -> {
                    bilan.traitees++;
                    bilan.payees++;
                }
                case REJETEE -> {
                    bilan.traitees++;
                    bilan.rejetees++;
                }
                case MANDAT_REVOQUE -> bilan.mandatsRevoques++;
                case NON_PRELEVEE -> {
                    // Jour non ouvré, contrat exclu (RG5) ou échéancier pas encore envoyé : rien à compter.
                }
            }
        });
        pourChacun(suivi.prelevementsANotifier(), bilan, id -> {
            etapes.facturer(id);
            if (etapes.notifier(id)) {
                bilan.notifications++;
            }
        });
        log.info("layer=service Traitement des prélèvements : rattrapes={}, anneesAjoutees={}, "
                + "echeanciersEnvoyes={}, traitees={}, payees={}, rejetees={}, mandatsRevoques={}, "
                + "annuelsIgnores={}, notifications={}, erreurs={}", bilan.rattrapes, bilan.anneesAjoutees,
                bilan.echeanciersEnvoyes, bilan.traitees, bilan.payees, bilan.rejetees, bilan.mandatsRevoques,
                bilan.annuelsIgnores, bilan.notifications, bilan.erreurs);
        return bilan;
    }

    private void rattraper(Bilan bilan) {
        pourChacun(suivi.contratsAEnregistrer(), bilan, contratId -> {
            switch (enregistrement.enregistrer(contratId, Origine.RATTRAPAGE)) {
                case ENREGISTRE -> bilan.rattrapes++;
                case ANNUEL -> bilan.annuelsIgnores++;
                case DEJA_FAIT, IGNORE -> {
                    // Rien à compter.
                }
            }
        });
    }

    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    private <T> void pourChacun(List<T> elements, Bilan bilan, Consumer<T> action) {
        for (T element : elements) {
            try {
                action.accept(element);
            } catch (RuntimeException erreur) {
                bilan.erreurs++;
                // Ni message ni donnée : ils pourraient contenir des informations personnelles.
                log.error("layer=service Traitement des prélèvements : élément en erreur ({})",
                        erreur.getClass().getSimpleName());
            }
        }
    }
}
