package net.checkconsulting.assuranceiard.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** US-68, AC3 : page de détail d'un devis auto. Jamais de date de naissance (minimisation des données). */
public record DevisAutoDetailResponse(
        Long id,
        String numero,
        Vehicule vehicule,
        Conducteur conducteur,
        String formule,
        List<String> garanties,
        List<String> options,
        String franchise,
        BigDecimal prixMensuel,
        BigDecimal prixAnnuel,
        Instant dateCreation,
        LocalDate dateFinValidite,
        boolean expire,
        boolean devenuContrat,
        String numeroContrat) {

    public record Vehicule(String marque, String modele, String version, String immatriculation) {
    }

    /** Conducteur principal : nom, date de permis et bonus-malus. */
    public record Conducteur(String nom, LocalDate datePermis, BigDecimal bonusMalus) {
    }
}
