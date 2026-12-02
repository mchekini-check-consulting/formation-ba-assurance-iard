package net.checkconsulting.assuranceiard.api.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** Envoie les e-mails liés au contrat via SMTP (Mailpit en local, Brevo en production). */
@Component
@RequiredArgsConstructor
public class SmtpEnvoiEmailContrat implements EnvoiEmailContrat {

    private static final DateTimeFormatter FORMAT_DATE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRANCE);
    private static final String MIME_PDF = "application/pdf";

    private final JavaMailSender mailSender;

    @Value("${assurance.mail.from:noreply@assureasy.fr}")
    private String mailFrom;

    @Override
    public void envoyer(String destinataire, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(destinataire);
        message.setSubject("Votre code de signature — Assur'Easy");
        message.setText(
                "Bonjour,\n\n"
                + "Votre code de signature est : " + code + "\n\n"
                + "Ce code est valable 10 minutes. Ne le communiquez à personne.\n\n"
                + "L'équipe Assur'Easy");
        mailSender.send(message);
    }

    @Override
    public void envoyerMandatSepa(String destinataire, String civilite, String prenom, String nom,
            String numeroContrat, LocalDate premierPrelevement, BigDecimal montantMensuel,
            byte[] pdfMandatSepa) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(mailFrom);
            helper.setTo(destinataire);
            helper.setSubject("Votre mandat de prélèvement SEPA et votre échéancier – Assur'Easy");

            String montantFormate = String.format(Locale.FRANCE, "%.2f", montantMensuel);
            helper.setText(
                    formuleDappel(civilite, prenom, nom) + "\n\n"
                    + "Vous trouverez ci-joint votre mandat de prélèvement SEPA et\n"
                    + "l'échéancier de vos cotisations pour votre contrat auto n° " + numeroContrat + ".\n"
                    + "Le premier prélèvement aura lieu le " + premierPrelevement.format(FORMAT_DATE)
                    + ", pour un montant de " + montantFormate + " €.\n"
                    + MandatService.MENTION_JOUR_NON_OUVRE + "\n\n"
                    + "Ce document vaut pré-notification des prélèvements SEPA.\n"
                    + "Votre contrat est en attente de signature : retrouvez-le dans votre espace client.\n\n"
                    + "L'équipe Assur'Easy");

            helper.addAttachment("mandat-sepa-echeancier-" + numeroContrat + ".pdf",
                    () -> new java.io.ByteArrayInputStream(pdfMandatSepa), MIME_PDF);
            mailSender.send(message);
        } catch (MessagingException erreur) {
            throw new IllegalStateException("Erreur construction e-mail mandat SEPA", erreur);
        }
    }

    @Override
    public void envoyerConfirmationSignature(String destinataire, String civilite, String prenom, String nom,
            String numeroContrat, byte[] pdfConditionsParticulieres, byte[] pdfMemoVehicule,
            List<String> justificatifs) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(mailFrom);
            helper.setTo(destinataire);
            helper.setSubject("Votre contrat auto est signé – Assur'Easy");
            String listePieces = justificatifs.isEmpty() ? ""
                    : "\nPour activer votre couverture, déposez dans votre espace client :\n"
                    + justificatifs.stream().map(p -> "  • " + p).reduce("", (a, b) -> a + "\n" + b) + "\n";
            helper.setText(
                    formuleDappel(civilite, prenom, nom) + "\n\n"
                    + "Félicitations ! Votre contrat auto n° " + numeroContrat + " est maintenant signé.\n\n"
                    + "Vous trouverez ci-joint :\n"
                    + "  • vos Conditions Particulières\n"
                    + "  • votre Mémo véhicule assuré\n"
                    + listePieces + "\n"
                    + "L'équipe Assur'Easy");
            if (pdfConditionsParticulieres != null) {
                helper.addAttachment("conditions-particulieres-" + numeroContrat + ".pdf",
                        () -> new java.io.ByteArrayInputStream(pdfConditionsParticulieres), MIME_PDF);
            }
            if (pdfMemoVehicule != null) {
                helper.addAttachment("memo-vehicule-" + numeroContrat + ".pdf",
                        () -> new java.io.ByteArrayInputStream(pdfMemoVehicule), MIME_PDF);
            }
            mailSender.send(message);
        } catch (MessagingException erreur) {
            throw new IllegalStateException("Erreur construction e-mail confirmation signature", erreur);
        }
    }

    /**
     * Formule d'appel normalisée alimentée par le souscripteur du contrat.
     * Résultat : « Bonjour Mme Camille Martin, » ou « Bonjour, » si une valeur manque.
     */
    private static String formuleDappel(String civilite, String prenom, String nom) {
        if (civilite == null || civilite.isBlank()
                || prenom == null || prenom.isBlank()
                || nom == null || nom.isBlank()) {
            return "Bonjour,";
        }
        String c = civilite.trim();
        String civ = c.equalsIgnoreCase("mme") || c.equalsIgnoreCase("mme.") ? "Mme"
                   : c.equalsIgnoreCase("m") || c.equalsIgnoreCase("m.") ? "M."
                   : c;
        return "Bonjour " + civ + " " + capitaliser(prenom) + " " + capitaliser(nom) + ",";
    }

    private static String capitaliser(String valeur) {
        if (valeur == null || valeur.isBlank()) return valeur;
        return Character.toUpperCase(valeur.charAt(0)) + valeur.substring(1);
    }
}
