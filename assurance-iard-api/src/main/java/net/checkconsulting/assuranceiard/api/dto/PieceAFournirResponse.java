package net.checkconsulting.assuranceiard.api.dto;

import java.util.UUID;

/**
 * Correctif US-17 : une pièce attendue d'un contrat habitation, jamais déposée (« Document à fournir » dans « Mes
 * documents »). La souscription est identifiée par la référence de son devis, comme les documents déposés.
 */
public record PieceAFournirResponse(UUID referenceDevis, String numeroContrat, String categorie) {
}
