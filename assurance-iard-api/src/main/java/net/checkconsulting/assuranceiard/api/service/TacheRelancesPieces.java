package net.checkconsulting.assuranceiard.api.service;

import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.logging.Niveau;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * US-17, RG5 : traitement quotidien des relances de pièces manquantes, à 7 h (heure de Paris) par défaut. L'heure se
 * règle par RELANCES_PIECES_CRON (ex. « 0 * * * * * » : chaque minute, pour la recette en local) ; le traitement est
 * idempotent, le relancer ne renvoie jamais une relance déjà faite.
 */
@Component
@RequiredArgsConstructor
public class TacheRelancesPieces {

    private final RelancesPiecesService service;

    @Scheduled(cron = "${assurance.relances-pieces.cron:0 0 7 * * *}", zone = "Europe/Paris")
    @LogMetier(action = "Relance des pièces manquantes : {resultat|relance envoyée|relances envoyées}",
            niveau = Niveau.INFO, niveauEchec = Niveau.ERROR, debugSiVide = true)
    public int relancer() {
        return service.executer().relances();
    }
}
