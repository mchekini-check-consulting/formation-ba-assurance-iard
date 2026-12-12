package net.checkconsulting.moteurtarifaire.api.logging;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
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
            Execution exec = new Execution(debut, null,
                    Champs.extraire(champs, methode, point.getArgs(), resultat, true),
                    debugSiVide && estVide(resultat));
            ecrire(couche, nom, action, niveau, niveauEchec, exec);
            return resultat;
        } catch (Throwable erreur) {
            Execution exec = new Execution(debut, erreur,
                    Champs.extraire(champs, methode, point.getArgs(), null, false), false);
            ecrire(couche, nom, action, niveau, niveauEchec, exec);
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
        memoriserMetadonnees(action, niveau, niveauEchec);
        try {
            Object resultat = point.proceed();
            memoriserChamps(Champs.extraire(champs, methode, point.getArgs(), resultat, true));
            return resultat;
        } catch (Throwable erreur) {
            memoriserChamps(Champs.extraire(champs, methode, point.getArgs(), null, false));
            throw erreur;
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
        try (contexte) {
            if (exec.erreur() != null) {
                ecrireAu(resoudre(niveauEchec, Niveau.WARN),
                        action.isEmpty() ? couche + " call failed" : action + " — échec");
            } else if ("db".equals(couche) && dureeMs >= seuilDbLentMs) {
                log.warn(action.isEmpty() ? "slow db call" : action + " — lent");
            } else {
                Niveau defautSucces = "controller".equals(couche) ? Niveau.INFO : Niveau.DEBUG;
                Niveau niveauReel = exec.resultatVide() ? Niveau.DEBUG : resoudre(niveau, defautSucces);
                ecrireAu(niveauReel, action.isEmpty() ? couche + " call completed" : action);
            }
        }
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
