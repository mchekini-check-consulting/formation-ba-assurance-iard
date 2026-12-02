package net.checkconsulting.assuranceiard.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** US-68 : une ligne de « Mes devis » pour un devis auto. */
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
        boolean devenuContrat) {
}
