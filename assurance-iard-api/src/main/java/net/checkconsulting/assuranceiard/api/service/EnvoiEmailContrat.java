package net.checkconsulting.assuranceiard.api.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Envoie les e-mails liés au contrat (US-16, US-31). */
public interface EnvoiEmailContrat {

    void envoyer(String destinataire, String code);

    /**
     * US-31 étape 5, RG6 : remise sur support durable — envoie le mandat SEPA et l'échéancier en PDF.
     * L'e-mail ne contient jamais l'IBAN, même masqué.
     * @param civilite civilité du souscripteur (« M. » / « Mme ») ou null
     */
    void envoyerMandatSepa(String destinataire, String civilite, String prenom, String nom,
            String numeroContrat, LocalDate premierPrelevement, BigDecimal montantMensuel,
            byte[] pdfMandatSepa);

    /**
     * US-33 / US-69 : confirmation de signature — envoie les CP et le mémo véhicule en PJ, et liste
     * les pièces à fournir (depuis la config, RG5 déjà appliqué par l'appelant).
     * @param civilite civilité du souscripteur (« M. » / « Mme ») ou null
     * @param justificatifs libellés des pièces attendues (liste vide si aucune)
     */
    void envoyerConfirmationSignature(String destinataire, String civilite, String prenom, String nom,
            String numeroContrat, byte[] pdfConditionsParticulieres, byte[] pdfMemoVehicule,
            List<String> justificatifs);
}
