package net.checkconsulting.assuranceiard.api.service;

import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.logging.Niveau;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * US-67 : traitement quotidien des propositions d'acceptation de nouvelles conditions générales, à 2 h (heure de
 * Paris) par défaut. L'heure se règle par PROPOSITION_CG_CRON (ex. « 0 * * * * * » : chaque minute, pour la recette
 * en local) ; le traitement est idempotent, le relancer ne repropose jamais ce qui est déjà proposé.
 */
@Component
@RequiredArgsConstructor
public class TachePropositionCg {

    private final PropositionCgService service;

    @Scheduled(cron = "${assurance.proposition-cg.cron:0 0 2 * * *}", zone = "Europe/Paris")
    @LogMetier(action = "Proposition des nouvelles CG : {resultat|proposition envoyée|propositions envoyées}",
            niveau = Niveau.INFO, niveauEchec = Niveau.ERROR, debugSiVide = true)
    public int executer() {
        return service.executer().proposes();
    }
}
