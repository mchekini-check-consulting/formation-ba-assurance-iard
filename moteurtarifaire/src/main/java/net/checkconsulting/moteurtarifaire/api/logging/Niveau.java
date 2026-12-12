package net.checkconsulting.moteurtarifaire.api.logging;

/**
 * Niveau de log d'une méthode annotée {@link LogMetier}. {@link #AUTO} = comportement par défaut (INFO pour un
 * contrôleur, DEBUG pour un service ou un repository). Pour un job planifié qui doit rester visible en qualif et
 * prod : {@code niveau = INFO}. Pour signaler un échec métier critique : {@code niveauEchec = ERROR}.
 */
public enum Niveau {
    AUTO,
    DEBUG,
    INFO,
    WARN,
    ERROR
}
