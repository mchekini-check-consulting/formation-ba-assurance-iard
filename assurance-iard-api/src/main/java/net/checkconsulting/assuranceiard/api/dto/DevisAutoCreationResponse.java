package net.checkconsulting.assuranceiard.api.dto;

import java.util.UUID;

/** US-28 / US-59 : réponse à la création d'un devis auto (étape 1.4). */
public record DevisAutoCreationResponse(
        Long devisAutoId,
        UUID tokenPdf,
        String statutDevis,
        boolean eligibleEnLigne) {
}
