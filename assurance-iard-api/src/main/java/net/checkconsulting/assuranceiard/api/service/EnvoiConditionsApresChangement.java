package net.checkconsulting.assuranceiard.api.service;

import java.util.List;

/**
 * US-66, AC5 : envoie au client, en un seul e-mail, les conditions particulières régénérées après un changement de ses
 * coordonnées (PDF joints, support durable).
 */
public interface EnvoiConditionsApresChangement {

    /** Les conditions particulières d'un contrat, à joindre. */
    record Conditions(String numeroContrat, int version, String nomFichier, byte[] pdf) {
    }

    /**
     * @param email destinataire (le client qui a modifié ses informations)
     * @param prenom prénom du client, pour la formule d'appel
     * @param conditions un PDF par contrat, au moins un
     */
    void envoyer(String email, String prenom, List<Conditions> conditions);
}
