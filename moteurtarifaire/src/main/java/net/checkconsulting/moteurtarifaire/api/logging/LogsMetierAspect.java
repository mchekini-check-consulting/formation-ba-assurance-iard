package net.checkconsulting.moteurtarifaire.api.logging;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.data.repository.Repository;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

@Aspect
@Component
public class LogsMetierAspect {

    static final long SEUIL_DB_LENT_MS = 200;
    static final String ATTRIBUT_CHAMPS = LogsMetierAspect.class.getName() + ".champs";
    static final String ATTRIBUT_ACTION = LogsMetierAspect.class.getName() + ".action";
    static final String ATTRIBUT_NIVEAU = LogsMetierAspect.class.getName() + ".niveau";
    static final String ATTRIBUT_NIVEAU_ECHEC = LogsMetierAspect.class.getName() + ".niveauEchec";
    static final String ATTRIBUT_ERREUR = LogsMetierAspect.class.getName() + ".erreur";

    private static final Logger log = LoggerFactory.getLogger(LogsMetierAspect.class);

    @Value("${logs.seuil-db-lent-ms:" + SEUIL_DB_LENT_MS + "}")
    private long seuilDbLentMs = SEUIL_DB_LENT_MS;

    @Around("@annotation(net.checkconsulting.moteurtarifaire.api.logging.LogMetier)")
    public Object journaliser(ProceedingJoinPoint point) throws Throwable {
        Object cible = point.getTarget();
        Method methode = methodeAnnotee(((MethodSignature) point.getSignature()).getMethod(), cible);
        LogMetier logMetier = methode.getAnnotation(LogMetier.class);
        String[] champs = logMetier == null ? new String[0] : logMetier.champs();
        String action = logMetier == null ? "" : logMetier.action();
        Niveau niveau = logMetier == null ? Niveau.AUTO : logMetier.niveau();
        Niveau niveauEchec = logMetier == null ? Niveau.AUTO : logMetier.niveauEchec();
        boolean debugSiVide = logMetier != null && logMetier.debugSiVide();

        if (AnnotatedElementUtils.hasAnnotation(AopUtils.getTargetClass(cible), RestController.class)) {
            return confierAuControleur(point, methode, champs, action, niveau, niveauEchec);
        }
        String couche = cible instanceof Repository<?, ?> ? "db" : "service";
        String nom = methode.getDeclaringClass().getSimpleName() + "." + methode.getName();

        long debut = System.nanoTime();
        try {
            Object resultat = point.proceed();
            Map<String, String> valeursMdc = Champs.extraire(champs, methode, point.getArgs(), resultat, true);
            String actionResolue = resoudrePlaceholders(action, methode, point.getArgs(), resultat, true, nom);
            Execution exec = new Execution(debut, null, valeursMdc, debugSiVide && estVide(resultat));
            ecrire(couche, nom, actionResolue, niveau, niveauEchec, exec);
            return resultat;
        } catch (Throwable erreur) {
            Map<String, String> valeursMdc = Champs.extraire(champs, methode, point.getArgs(), null, false);
            String actionResolue = resoudrePlaceholders(action, methode, point.getArgs(), null, false, nom);
            Execution exec = new Execution(debut, erreur, valeursMdc, false);
            ecrire(couche, nom, actionResolue, niveau, niveauEchec, exec);
            throw erreur;
        }
    }

    private record Execution(long debut, Throwable erreur, Map<String, String> valeurs, boolean resultatVide) {
    }

    private static Method methodeAnnotee(Method appelee, Object cible) {
        Method specifique = AopUtils.getMostSpecificMethod(appelee, AopUtils.getTargetClass(cible));
        return specifique.isAnnotationPresent(LogMetier.class) ? specifique : appelee;
    }

    private Object confierAuControleur(ProceedingJoinPoint point, Method methode, String[] champs, String action,
            Niveau niveau, Niveau niveauEchec) throws Throwable {
        memoriserMetadonnees("", niveau, niveauEchec);
        String nom = methode.getDeclaringClass().getSimpleName() + "." + methode.getName();
        try {
            Object resultat = point.proceed();
            memoriserChamps(Champs.extraire(champs, methode, point.getArgs(), resultat, true));
            String actionResolue = resoudrePlaceholders(action, methode, point.getArgs(), resultat, true, nom);
            memoriserMetadonnees(actionResolue, niveau, niveauEchec);
            return resultat;
        } catch (Throwable erreur) {
            memoriserChamps(Champs.extraire(champs, methode, point.getArgs(), null, false));
            String actionResolue = resoudrePlaceholders(action, methode, point.getArgs(), null, false, nom);
            memoriserMetadonnees(actionResolue, niveau, niveauEchec);
            memoriserErreur(erreur);
            throw erreur;
        }
    }

    private static void memoriserErreur(Throwable erreur) {
        RequestAttributes requete = RequestContextHolder.getRequestAttributes();
        if (requete != null) {
            requete.setAttribute(ATTRIBUT_ERREUR, erreur, RequestAttributes.SCOPE_REQUEST);
        }
    }

    private static void memoriserChamps(Map<String, String> valeurs) {
        RequestAttributes requete = RequestContextHolder.getRequestAttributes();
        if (requete != null) {
            requete.setAttribute(ATTRIBUT_CHAMPS, valeurs, RequestAttributes.SCOPE_REQUEST);
        }
    }

    private static void memoriserMetadonnees(String action, Niveau niveau, Niveau niveauEchec) {
        RequestAttributes requete = RequestContextHolder.getRequestAttributes();
        if (requete == null) {
            return;
        }
        if (!action.isEmpty()) {
            requete.setAttribute(ATTRIBUT_ACTION, action, RequestAttributes.SCOPE_REQUEST);
        }
        requete.setAttribute(ATTRIBUT_NIVEAU, niveau, RequestAttributes.SCOPE_REQUEST);
        requete.setAttribute(ATTRIBUT_NIVEAU_ECHEC, niveauEchec, RequestAttributes.SCOPE_REQUEST);
    }

    private static final Pattern PATTERN_PLACEHOLDER = Pattern.compile("\\{([^}]+)\\}");

    /**
     * Remplace les {@code {chemin}} de {@link LogMetier#action()} par la valeur extraite. Accord au pluriel géré
     * via la syntaxe {@code {chemin|singulier}} (ajoute un {@code s} au-delà de 1) ou
     * {@code {chemin|singulier|pluriel}} (formes explicites). Chemin introuvable à l'exécution → {@code ?} dans le
     * msg + une ligne DEBUG de diagnostic (nom du champ et méthode).
     */
    private static String resoudrePlaceholders(String action, Method methode, Object[] args, Object resultat,
            boolean avecResultat, String nomMethode) {
        if (action.isEmpty()) {
            return action;
        }
        List<String> chemins = Champs.placeholders(action);
        if (chemins.isEmpty()) {
            return action;
        }
        Map<String, String> valeurs = Champs.extraire(chemins.toArray(String[]::new), methode, args, resultat,
                avecResultat);
        Matcher m = PATTERN_PLACEHOLDER.matcher(action);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String contenu = m.group(1);
            int pipe = contenu.indexOf('|');
            String chemin = pipe < 0 ? contenu : contenu.substring(0, pipe);
            String valeur = valeurs.get(chemin);
            if (valeur == null) {
                log.debug("Placeholder non résolu dans @LogMetier.action : champ={} methode={}", chemin, nomMethode);
                valeur = "?";
            }
            m.appendReplacement(sb,
                    Matcher.quoteReplacement(appliquerAccord(valeur, pipe < 0 ? "" : contenu.substring(pipe + 1))));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String appliquerAccord(String valeur, String formes) {
        if (formes.isEmpty()) {
            return valeur;
        }
        String[] parts = formes.split("\\|", 2);
        String singulier = parts[0];
        String pluriel = parts.length > 1 ? parts[1] : singulierAuPluriel(singulier);
        long nb;
        try {
            nb = Long.parseLong(valeur);
        } catch (NumberFormatException e) {
            return valeur + " " + pluriel;
        }
        return valeur + " " + (nb <= 1 && nb >= -1 ? singulier : pluriel);
    }

    private static String singulierAuPluriel(String mot) {
        if (mot.isEmpty() || mot.endsWith("s") || mot.endsWith("x") || mot.endsWith("z")) {
            return mot;
        }
        return mot + "s";
    }

    private void ecrire(String couche, String nom, String action, Niveau niveau, Niveau niveauEchec, Execution exec) {
        long dureeMs = Duration.ofNanos(System.nanoTime() - exec.debut()).toMillis();
        ContexteMdc contexte = ContexteMdc.ouvrir()
                .avec("layer", couche)
                .avec("method", nom)
                .avec("durationMs", String.valueOf(dureeMs))
                .avec(exec.valeurs());
        if (exec.erreur() != null) {
            contexte.avec("err", exec.erreur().getClass().getSimpleName());
        }
        String suffixe = " [" + nom + "]";
        try (contexte) {
            if (exec.erreur() != null) {
                String raison = RaisonsMetier.pour(exec.erreur(), 500);
                ecrireAu(resoudre(niveauEchec, Niveau.WARN), messageEchec(action, couche, raison) + suffixe);
            } else if ("db".equals(couche) && dureeMs >= seuilDbLentMs) {
                log.warn((action.isEmpty() ? "slow db call" : prefixAction(action) + " : lent") + suffixe);
            } else {
                Niveau defautSucces = "controller".equals(couche) ? Niveau.INFO : Niveau.DEBUG;
                Niveau niveauReel = exec.resultatVide() ? Niveau.DEBUG : resoudre(niveau, defautSucces);
                ecrireAu(niveauReel, (action.isEmpty() ? couche + " call completed" : action) + suffixe);
            }
        }
    }

    static String prefixAction(String action) {
        if (action == null || action.isEmpty()) {
            return "";
        }
        int sep = action.indexOf(':');
        return sep < 0 ? action.trim() : action.substring(0, sep).trim();
    }

    private static String messageEchec(String action, String couche, String raison) {
        String prefix = prefixAction(action);
        return prefix.isEmpty() ? couche + " call failed : " + raison : prefix + " : " + raison;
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

    private static boolean estVide(Object resultat) {
        if (resultat == null) {
            return true;
        }
        if (resultat instanceof Optional<?> optionnel) {
            return optionnel.isEmpty();
        }
        if (resultat instanceof Collection<?> collection) {
            return collection.isEmpty();
        }
        if (resultat instanceof Number nombre) {
            return nombre.longValue() == 0L;
        }
        return false;
    }
}
