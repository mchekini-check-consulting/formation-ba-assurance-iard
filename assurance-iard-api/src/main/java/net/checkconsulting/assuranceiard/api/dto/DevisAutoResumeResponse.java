package net.checkconsulting.assuranceiard.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * US-68 : une ligne de « Mes devis » pour un devis auto. Un devis devenu contrat n'est jamais « expiré » : il porte le
 * numéro de son contrat.
 */
public record DevisAutoResumeResponse(
        Long id,
        String numero,
        String marque,
        String modele,
        String formule,
        BigDecimal prixMensuel,
        LocalDate dateFinValidite,
        Instant dateCreation,
        boolean expire,
        boolean devenuContrat,
        String numeroContrat) {
}
