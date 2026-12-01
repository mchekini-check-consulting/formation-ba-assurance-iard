package net.checkconsulting.assuranceiard.api.dto;

import java.time.LocalDate;

/**
 * US-66, AC1 : informations personnelles du client connecté. Une information jamais saisie est vide (null). L'e-mail et
 * la date de naissance sont affichés sans pouvoir être modifiés.
 */
public record MonCompteResponse(
        String email,
        LocalDate dateNaissance,
        String civilite,
        String prenom,
        String nom,
        String telephone,
        String adresse,
        String codePostal,
        String ville) {
}
