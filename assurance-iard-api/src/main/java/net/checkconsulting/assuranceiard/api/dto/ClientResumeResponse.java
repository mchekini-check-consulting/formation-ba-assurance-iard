package net.checkconsulting.assuranceiard.api.dto;

/**
 * US-04 : un client dans la liste du back-office. US-17, AC7 : {@code piecesManquantesDepuisPlusDe30Jours} vrai si
 * l'un de ses contrats a encore des pièces à fournir 30 jours après le départ des relances.
 */
public record ClientResumeResponse(Long id, String prenom, String nom, String email, String profil,
        boolean piecesManquantesDepuisPlusDe30Jours) {
}
