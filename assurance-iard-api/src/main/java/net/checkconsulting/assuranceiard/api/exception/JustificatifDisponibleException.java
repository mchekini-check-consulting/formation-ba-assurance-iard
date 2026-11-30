package net.checkconsulting.assuranceiard.api.exception;

/** IA-241 : seul un justificatif perdu se dépose à nouveau depuis « Mes documents ». */
public class JustificatifDisponibleException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public JustificatifDisponibleException() {
        super("Ce document est déjà disponible : il n'est pas nécessaire de le déposer à nouveau.");
    }
}
