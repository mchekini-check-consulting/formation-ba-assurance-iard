package net.checkconsulting.assuranceiard.api.exception;

/** US-67 : aucune proposition CG en cours pour ce contrat (bannière non affichée ou déjà acceptée). */
public class PropositionCgIntrouvableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public PropositionCgIntrouvableException() {
        super("Aucune proposition de conditions générales en cours pour ce contrat.");
    }
}
