package net.checkconsulting.assuranceiard.api.dto;

import java.util.UUID;

/**
 * US-04 : un document déposé par le client (US-13), sans son contenu. IA-241 : statut DISPONIBLE ou FICHIER_PERDU
 * (à déposer à nouveau).
 */
public record DocumentResponse(
        Long id,
        UUID referenceDevis,
        String categorie,
        String typeDocument,
        String nomFichier,
        String typeFichier,
        int taille,
        String statut,
        /** US-69 : non null pour les justificatifs auto (pas de referenceDevis dans ce cas). */
        String numeroContrat) {
}
