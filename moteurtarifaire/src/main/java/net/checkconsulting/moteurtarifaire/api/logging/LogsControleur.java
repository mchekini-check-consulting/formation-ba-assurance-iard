package net.checkconsulting.moteurtarifaire.api.logging;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

@Component
public class LogsControleur implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(LogsControleur.class);
    private static final String ATTRIBUT_DEBUT = LogsControleur.class.getName() + ".debut";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        request.setAttribute(ATTRIBUT_DEBUT, System.nanoTime());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
            Exception ex) {
        if (!(handler instanceof HandlerMethod methode) || !methode.hasMethodAnnotation(LogMetier.class)) {
            return;
        }
        long dureeMs = request.getAttribute(ATTRIBUT_DEBUT) instanceof Long debut
                ? Duration.ofNanos(System.nanoTime() - debut).toMillis()
                : 0;
        Object modele = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        int statut = ex != null && response.getStatus() < 500 ? 500 : response.getStatus();
        @SuppressWarnings("unchecked")
        Map<String, String> valeurs = request.getAttribute(LogsMetierAspect.ATTRIBUT_CHAMPS) instanceof Map<?, ?> m
                ? (Map<String, String>) m
                : Map.of();
        // L'aspect @Around ne se déclenche que si la méthode du controller est entrée. En cas de 401 (auth)
        // ou 400 (validation @Valid), on retombe sur l'annotation déclarée pour garder une phrase métier.
        LogMetier annotation = methode.getMethodAnnotation(LogMetier.class);
        String action = request.getAttribute(LogsMetierAspect.ATTRIBUT_ACTION) instanceof String a && !a.isEmpty()
                ? a
                : annotation.action();
        Niveau niveau = request.getAttribute(LogsMetierAspect.ATTRIBUT_NIVEAU) instanceof Niveau n
                ? n
                : annotation.niveau();
        Niveau niveauEchec = request.getAttribute(LogsMetierAspect.ATTRIBUT_NIVEAU_ECHEC) instanceof Niveau ne
                ? ne
                : annotation.niveauEchec();

        ContexteMdc contexte = ContexteMdc.ouvrir()
                .avec("layer", "controller")
                .avec("method", request.getMethod())
                .avec("route", modele != null ? modele.toString() : "unmatched")
                .avec("status", String.valueOf(statut))
                .avec("durationMs", String.valueOf(dureeMs))
                .avec(valeurs);
        try (contexte) {
            if (statut >= 500) {
                ecrireAu(niveauEchec == Niveau.AUTO ? Niveau.ERROR : niveauEchec,
                        action.isEmpty() ? "http request failed" : action + " — échec");
            } else if (statut >= 400) {
                ecrireAu(niveauEchec == Niveau.AUTO ? Niveau.WARN : niveauEchec,
                        action.isEmpty() ? "http request failed" : action + " — échec");
            } else {
                ecrireAu(niveau == Niveau.AUTO ? Niveau.INFO : niveau,
                        action.isEmpty() ? "http request handled" : action);
            }
        }
    }

    private static void ecrireAu(Niveau niveau, String message) {
        switch (niveau) {
            case DEBUG -> log.debug(message);
            case INFO -> log.info(message);
            case WARN -> log.warn(message);
            case ERROR -> log.error(message);
            case AUTO -> log.info(message);
        }
    }
}
