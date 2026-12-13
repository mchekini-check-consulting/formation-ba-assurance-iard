package net.checkconsulting.assuranceiard.api.service.impaye;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.logging.Niveau;
import net.checkconsulting.assuranceiard.api.repository.SuiviImpayesRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * US-65 : traitement quotidien des impayés (RG3). Chaque contrat est traité à part : une erreur n'arrête pas les
 * autres. Le journal ne contient que des nombres.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TraitementImpayes {

    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    private final SuiviImpayesRepository suivi;
    private final EtapesImpaye etapes;
    private final Clock horloge;

    /** Les nombres d'un passage. */
    public static final class Bilan {
        public int relances;
        public int miseEnDemeure;
        public int suspensions;
        public int resiliations;
        public int erreurs;
    }

    @Scheduled(cron = "${assurance.impayes.cron:0 0 3 * * *}", zone = "Europe/Paris")
    @LogMetier(action = "Traitement quotidien des impayés : {resultat|impayé traité|impayés traités}",
            niveau = Niveau.INFO, niveauEchec = Niveau.ERROR)
    public int executerChaqueJour() {
        Bilan bilan = executer(LocalDate.ofInstant(horloge.instant(), FRANCE));
        return bilan.relances + bilan.miseEnDemeure + bilan.suspensions + bilan.resiliations;
    }

    public Bilan executer(LocalDate date) {
        Bilan bilan = new Bilan();
        pourChacun(suivi.contratsImpayesSansProcedure(), bilan, id -> { etapes.relancer(id); bilan.relances++; });
        pourChacun(suivi.proceduresAMettreEnDemeure(date), bilan,
                id -> { etapes.mettreEnDemeure(id); bilan.miseEnDemeure++; });
        pourChacun(suivi.proceduresASuspendre(date), bilan, id -> { etapes.suspendre(id); bilan.suspensions++; });
        pourChacun(suivi.proceduresAResilier(date), bilan, id -> { etapes.resilier(id); bilan.resiliations++; });
        log.info("layer=service Traitement des impayés : relances={}, miseEnDemeure={}, suspensions={}, "
                + "resiliations={}, erreurs={}", bilan.relances, bilan.miseEnDemeure, bilan.suspensions,
                bilan.resiliations, bilan.erreurs);
        return bilan;
    }

    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    private <T> void pourChacun(List<T> elements, Bilan bilan, Consumer<T> action) {
        for (T element : elements) {
            try {
                action.accept(element);
            } catch (RuntimeException erreur) {
                bilan.erreurs++;
                log.error("layer=service Traitement des impayés : élément en erreur ({})",
                        erreur.getClass().getSimpleName());
            }
        }
    }
}
