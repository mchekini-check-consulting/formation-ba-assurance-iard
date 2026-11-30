package net.checkconsulting.assuranceiard.api.service;

import java.util.List;

/** US-17, AC5 : e-mail de relance des pièces à fournir, avec un lien vers « Mes documents ». */
public interface EnvoiRelancePieces {

    /**
     * RG6 : l'e-mail ne cite que le nom des pièces, sans autre donnée personnelle (ni nom, ni numéro de contrat).
     *
     * @param email destinataire (le client propriétaire du contrat)
     * @param pieces noms des pièces à fournir
     * @param lien adresse de « Mes documents »
     */
    void envoyer(String email, List<String> pieces, String lien);
}
