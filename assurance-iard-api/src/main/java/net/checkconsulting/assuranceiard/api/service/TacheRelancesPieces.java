package net.checkconsulting.assuranceiard.api.service;

import lombok.RequiredArgsConstructor;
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
    public void relancer() {
        service.executer();
    }
}
