package net.checkconsulting.assuranceiard.api.service;

/** US-67 : e-mails du cycle de proposition d'acceptation des nouvelles conditions générales. */
public interface EnvoiPropositionCg {

    /**
     * Proposition initiale : CG jointe, lien vers la fiche du contrat.
     * @param lienContrat URL de la fiche dans l'espace client
     * @param nomFichierCg nom du PDF des CG
     * @param pdfCg contenu du PDF des CG
     */
    void envoyerProposition(String email, String prenom, String numeroContrat, String lienContrat,
            String nomFichierCg, byte[] pdfCg);

    /**
     * Relance (J+15 ou J+30) : même structure que la proposition.
     */
    void envoyerRelance(String email, String prenom, String numeroContrat, String lienContrat,
            String nomFichierCg, byte[] pdfCg);

    /**
     * Confirmation d'acceptation : CP et CG jointes (support durable, art. L112-2-1).
     * @param nomFichierCp nom du PDF des CP régénérées
     * @param pdfCp contenu du PDF des CP
     * @param nomFichierCg nom du PDF des CG
     * @param pdfCg contenu du PDF des CG
     */
    void envoyerAcceptation(String email, String prenom, String numeroContrat,
            String nomFichierCp, byte[] pdfCp, String nomFichierCg, byte[] pdfCg);

    /**
     * Alerte support après 5 échecs de génération CP : seul le numéro de contrat est transmis (RGPD).
     * @param numeroContrat numéro du contrat en échec
     */
    void alerterSupport(String numeroContrat);
}
