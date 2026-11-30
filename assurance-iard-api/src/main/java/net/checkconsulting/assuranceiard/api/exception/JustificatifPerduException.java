package net.checkconsulting.assuranceiard.api.exception;

/** IA-241 : le fichier du justificatif a été perdu (ancien dossier temporaire) ; le client doit le déposer à nouveau. */
public class JustificatifPerduException extends RuntimeException {

    public static final String MESSAGE = "Ce document n'est plus disponible. Merci de le déposer à nouveau.";

    private static final long serialVersionUID = 1L;

    public JustificatifPerduException() {
        super(MESSAGE);
    }
}
