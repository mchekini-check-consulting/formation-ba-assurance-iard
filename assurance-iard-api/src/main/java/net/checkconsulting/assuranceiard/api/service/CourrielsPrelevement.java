package net.checkconsulting.assuranceiard.api.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** US-64 : e-mails de l'échéancier annuel (AC2), de la facture du mois (AC3) et du rejet (AC4). */
@Component
public class CourrielsPrelevement {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRANCE);

    private final JavaMailSender mailSender;
    private final String expediteur;

    public CourrielsPrelevement(JavaMailSender mailSender,
            @Value("${assurance.mail.from:noreply@assureasy.fr}") String expediteur) {
        this.mailSender = mailSender;
        this.expediteur = expediteur;
    }

    public record Ligne(LocalDate date, BigDecimal montantTtc) {
    }

    public record Echeancier(String numeroContrat, List<Ligne> lignes, String ibanMasque, String rum) {
    }

    public void envoyerEcheancier(String email, String prenom, Echeancier echeancier) {
        String lignes = echeancier.lignes().stream()
                .map(ligne -> DATE.format(ligne.date()) + " : " + euros(ligne.montantTtc()))
                .collect(Collectors.joining("\n"));
        envoyer(email, prenom, "Votre échéancier de prélèvements – Assur'Easy", null,
                "Voici l'échéancier des prélèvements de votre contrat n° " + echeancier.numeroContrat() + ".",
                lignes,
                MandatService.MENTION_JOUR_NON_OUVRE,
                "IBAN : " + echeancier.ibanMasque() + "\nRéférence unique de mandat (RUM) : " + echeancier.rum()
                        + "\nIdentifiant créancier SEPA (ICS) : " + MandatService.ICS,
                "Ce message vaut pré-notification de ces prélèvements : aucun avis ne sera envoyé avant chacun"
                        + " d'eux.");
    }

    public void envoyerFacture(String email, String prenom, String numeroContrat, String numeroFacture,
            LocalDate date, BigDecimal montantTtc, byte[] pdf) {
        envoyer(email, prenom, "Votre facture " + numeroFacture + " – Assur'Easy",
                new GabaritCourriel.PieceJointe(numeroFacture + ".pdf", pdf),
                "Le prélèvement de " + euros(montantTtc) + " du " + DATE.format(date) + " pour votre contrat n° "
                        + numeroContrat + " a bien été effectué.",
                "Vous trouverez votre facture en pièce jointe.");
    }

    /** AC4 : aucun bouton ni lien de paiement. */
    public void envoyerRejet(String email, String prenom, String numeroContrat, LocalDate date,
            BigDecimal montantTtc) {
        envoyer(email, prenom, "Prélèvement rejeté – Assur'Easy", null,
                "Le prélèvement du " + DATE.format(date) + " pour votre contrat n° " + numeroContrat
                        + " a été rejeté.",
                "Montant dû : " + euros(montantTtc) + ".",
                "Un courrier suivra avec les modalités de régularisation.");
    }

    private void envoyer(String email, String prenom, String objet, GabaritCourriel.PieceJointe piece,
            String... paragraphes) {
        String texte = GabaritCourriel.salutation(prenom) + "\n\n" + String.join("\n\n", paragraphes) + "\n\n"
                + GabaritCourriel.SIGNATURE;
        String[] html = new String[paragraphes.length];
        for (int i = 0; i < paragraphes.length; i++) {
            html[i] = HtmlUtils.htmlEscape(paragraphes[i], "UTF-8").replace("\n", "<br>");
        }
        GabaritCourriel.envoyer(mailSender, expediteur,
                new GabaritCourriel.Courriel(email, objet, texte, GabaritCourriel.html(prenom, html),
                        piece == null ? null : piece.nomFichier(), piece == null ? null : piece.pdf()));
    }

    private static String euros(BigDecimal montant) {
        return String.format(Locale.FRANCE, "%.2f €", montant);
    }
}
