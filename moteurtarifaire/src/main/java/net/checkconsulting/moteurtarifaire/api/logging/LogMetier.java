package net.checkconsulting.moteurtarifaire.api.logging;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface LogMetier {

    /**
     * Phrase métier en français écrite comme msg de la ligne (ex. "Consultation du contrat"). Vide : msg par
     * défaut ("http request handled", "service call completed"…). Convention : impératif ou nom d'action,
     * jamais de donnée personnelle ni d'identifiant.
     */
    String action() default "";

    /**
     * Niveau de la ligne en cas de succès. {@link Niveau#AUTO} = INFO pour un contrôleur, DEBUG pour un service
     * ou un repository (convention plateforme). Utiliser INFO pour un job planifié qu'on veut suivre en
     * qualif/prod.
     */
    Niveau niveau() default Niveau.AUTO;

    /**
     * Niveau de la ligne en cas d'échec. {@link Niveau#AUTO} = WARN (convention plateforme). Utiliser ERROR
     * pour un échec métier critique à surveiller (job planifié raté).
     */
    Niveau niveauEchec() default Niveau.AUTO;

    /**
     * Rétrograde le niveau à DEBUG en cas de succès si le résultat est vide : {@code null}, Collection vide,
     * Optional vide, nombre à zéro. Évite le bruit INFO pour un job qui ne trouve rien à traiter (purge horaire
     * sans brouillon à supprimer).
     */
    boolean debugSiVide() default false;

    /**
     * Chemins {@code <paramètre>.<propriété>...} ou {@code resultat.<propriété>...} (taille : nombre d'éléments
     * d'une liste), vers une valeur simple. Jamais de donnée personnelle : vérifié par LogMetierConventionTest.
     */
    String[] champs() default {};
}
