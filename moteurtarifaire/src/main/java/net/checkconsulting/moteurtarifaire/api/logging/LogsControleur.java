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
        LogMetier annotation = methode.getMethodAnnotation(LogMetier.class);
        int statut = calculerStatut(response, ex);
        String action = extraireAction(request, annotation);
        Throwable erreur = extraireErreur(request, ex);
        String nomMethode = methode.getBeanType().getSimpleName() + "." + methode.getMethod().getName();
        ContexteMdc contexte = ouvrirContexte(request, statut, calculerDuree(request), extraireValeurs(request));
        try (contexte) {
            Decision decision = choisirNiveauEtMessage(statut, action, erreur, extraireNiveau(request, annotation),
                    extraireNiveauEchec(request, annotation));
            ecrireAu(decision.niveau(), decision.message() + " [" + nomMethode + "]");
        }
    }

    private static Throwable extraireErreur(HttpServletRequest request, Exception ex) {
        if (request.getAttribute(LogsMetierAspect.ATTRIBUT_ERREUR) instanceof Throwable t) {
            return t;
        }
        return ex;
    }

    private static long calculerDuree(HttpServletRequest request) {
        return request.getAttribute(ATTRIBUT_DEBUT) instanceof Long debut
                ? Duration.ofNanos(System.nanoTime() - debut).toMillis()
                : 0L;
    }

    private static int calculerStatut(HttpServletResponse response, Exception ex) {
        return ex != null && response.getStatus() < 500 ? 500 : response.getStatus();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> extraireValeurs(HttpServletRequest request) {
        return request.getAttribute(LogsMetierAspect.ATTRIBUT_CHAMPS) instanceof Map<?, ?> m
                ? (Map<String, String>) m
                : Map.of();
    }

    /**
     * L'aspect @Around ne se déclenche que si la méthode du controller est entrée. En cas de 401 (auth) ou 400
     * (validation @Valid), on retombe sur l'annotation déclarée pour garder une phrase métier ; les {@code {...}}
     * placeholders restent non résolus (args et résultat inconnus ici) et sont remplacés par {@code ?}.
     */
    private static String extraireAction(HttpServletRequest request, LogMetier annotation) {
        if (request.getAttribute(LogsMetierAspect.ATTRIBUT_ACTION) instanceof String a && !a.isEmpty()) {
            return a;
        }
        String action = annotation.action();
        return Champs.placeholders(action).isEmpty() ? action : action.replaceAll("\\{[^}]+\\}", "?");
    }

    private static Niveau extraireNiveau(HttpServletRequest request, LogMetier annotation) {
        return request.getAttribute(LogsMetierAspect.ATTRIBUT_NIVEAU) instanceof Niveau n ? n : annotation.niveau();
    }

    private static Niveau extraireNiveauEchec(HttpServletRequest request, LogMetier annotation) {
        return request.getAttribute(LogsMetierAspect.ATTRIBUT_NIVEAU_ECHEC) instanceof Niveau ne
                ? ne
                : annotation.niveauEchec();
    }

    private static ContexteMdc ouvrirContexte(HttpServletRequest request, int statut, long dureeMs,
            Map<String, String> valeurs) {
        Object modele = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return ContexteMdc.ouvrir()
                .avec("layer", "controller")
                .avec("method", request.getMethod())
                .avec("route", modele != null ? modele.toString() : "unmatched")
                .avec("status", String.valueOf(statut))
                .avec("durationMs", String.valueOf(dureeMs))
                .avec(valeurs);
    }

    private static Decision choisirNiveauEtMessage(int statut, String action, Throwable erreur, Niveau niveau,
            Niveau niveauEchec) {
        if (statut >= 500) {
            return new Decision(resoudre(niveauEchec, Niveau.ERROR),
                    messageEchec(action, RaisonsMetier.pour(erreur, statut)));
        }
        if (statut >= 400) {
            return new Decision(resoudre(niveauEchec, Niveau.WARN),
                    messageEchec(action, RaisonsMetier.pour(erreur, statut)));
        }
        return new Decision(resoudre(niveau, Niveau.INFO),
                action.isEmpty() ? "http request handled" : action);
    }

    private static String messageEchec(String action, String raison) {
        String prefix = prefixAction(action);
        return prefix.isEmpty() ? "http request failed : " + raison : prefix + " : " + raison;
    }

    private static String prefixAction(String action) {
        if (action == null || action.isEmpty()) {
            return "";
        }
        int sep = action.indexOf(':');
        return sep < 0 ? action.trim() : action.substring(0, sep).trim();
    }

    private static Niveau resoudre(Niveau niveau, Niveau defaut) {
        return niveau == Niveau.AUTO ? defaut : niveau;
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

    private record Decision(Niveau niveau, String message) {
    }
}
