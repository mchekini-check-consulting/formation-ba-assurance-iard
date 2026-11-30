package net.checkconsulting.assuranceiard.api.service;

import java.time.LocalDate;
import java.util.List;

/**
 * US-17, AC2 : e-mail de confirmation d'une souscription habitation, avec les documents du contrat en pièces jointes
 * (support durable) et un lien vers le contrat dans l'espace client.
 */
public interface EnvoiConfirmationHabitation {

    /** Ce que l'e-mail annonce ; le lien mène à la fiche du contrat (« Mes contrats »). */
    record Confirmation(String email, String prenom, String numeroContrat, LocalDate dateEffet,
            LocalDate dateLimiteRenonciation, boolean resiliationAncienContrat, String lien) {
    }

    void envoyer(Confirmation confirmation, List<GabaritCourriel.PieceJointe> documents);
}
