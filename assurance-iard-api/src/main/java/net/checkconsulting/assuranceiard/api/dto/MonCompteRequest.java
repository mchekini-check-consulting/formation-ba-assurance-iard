package net.checkconsulting.assuranceiard.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * US-66, AC2 et AC3 : informations modifiables de « Mon compte ». Toutes sont obligatoires. Les espaces de début et de
 * fin sont retirés ; le téléphone est accepté avec des espaces et enregistré sans. L'e-mail et la date de naissance ne
 * sont pas modifiables (RG2, RG3) : ils ne font pas partie de la demande.
 */
public record MonCompteRequest(
        @NotNull @Pattern(regexp = "madame|monsieur") String civilite,
        @NotBlank @Size(max = 100) String prenom,
        @NotBlank @Size(max = 100) String nom,
        @NotNull @Pattern(regexp = "0\\d{9}") String telephone,
        @NotBlank @Size(max = 255) String adresse,
        @NotNull @Pattern(regexp = "\\d{5}") String codePostal,
        @NotBlank @Size(max = 100) String ville) {

    public MonCompteRequest {
        prenom = sansBords(prenom);
        nom = sansBords(nom);
        // (?U) : les espaces insécables d'un numéro copié-collé sont retirées aussi.
        telephone = telephone == null ? null : telephone.replaceAll("(?U)\\s", "");
        adresse = sansBords(adresse);
        codePostal = sansBords(codePostal);
        ville = sansBords(ville);
    }

    private static String sansBords(String valeur) {
        return valeur == null ? null : valeur.strip();
    }
}
