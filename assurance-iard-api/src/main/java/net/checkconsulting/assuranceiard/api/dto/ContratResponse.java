package net.checkconsulting.assuranceiard.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** US-04, RG4 : l'IBAN n'est jamais renvoyé, seulement ses 4 derniers caractères (ibanFin). */
public record ContratResponse(
        String numero,
        String statut,
        String civilite,
        String prenom,
        String nom,
        String telephone,
        String adresseLogement,
        String codePostal,
        String ville,
        String typeLogement,
        Integer surface,
        String formule,
        List<String> options,
        Integer franchise,
        BigDecimal cotisationMensuelle,
        BigDecimal cotisationAnnuelle,
        Integer jourPrelevement,
        String ibanFin,
        String rum,
        LocalDate datePremierPrelevement,
        LocalDate dateEffet,
        Boolean resiliationHamon,
        LocalDate dateCreation,
        // US-17, AC1-AC3 : jour de la signature (vide avant), date limite de renonciation (RG1 : signature + 14 jours).
        LocalDate dateSignature,
        LocalDate dateLimiteRenonciation,
        // US-17, AC2 : documents du contrat ; un document pas encore créé vaut null.
        Documents documents) {

    /** US-17, AC2 : identifiants des documents, ouverts depuis « Mes documents » (/espace-client/documents/{id}). */
    public record Documents(Long conditionsParticulieres, Long attestation, Long conditionsGenerales,
            Long mandatSepa, Long ficheConseil) {
    }
}
