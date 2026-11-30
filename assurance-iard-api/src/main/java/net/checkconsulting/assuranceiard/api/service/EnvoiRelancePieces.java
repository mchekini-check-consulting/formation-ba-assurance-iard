package net.checkconsulting.assuranceiard.api.service;

import java.util.List;

/** US-17, AC5 : e-mail de relance des pièces à fournir, avec un lien vers « Mes documents ». */
public interface EnvoiRelancePieces {

    /**
     * RG6 (précisée par la PO) : l'e-mail cite le numéro du contrat concerné (objet et texte) et le nom des pièces,
     * sans autre donnée personnelle (ni nom, ni adresse).
     *
     * @param email destinataire (le client propriétaire du contrat)
     * @param numeroContrat numéro du contrat concerné
     * @param pieces noms des pièces à fournir
     * @param lien adresse de « Mes documents »
     */
    void envoyer(String email, String numeroContrat, List<String> pieces, String lien);
}
