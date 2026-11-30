package net.checkconsulting.assuranceiard.api.service;

import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * US-17, AC5 : envoie la relance des pièces à fournir via SMTP (Mailpit en local, dev et qualif), sans pièce jointe
 * ({@link GabaritCourriel}). RG6 (précisée par la PO) : seuls le numéro du contrat et les noms des pièces figurent
 * dans l'e-mail (ni nom, ni adresse) ; rien n'est écrit dans les logs.
 */
@Component
@RequiredArgsConstructor
public class SmtpEnvoiRelancePieces implements EnvoiRelancePieces {

    static final String OBJET = "Pièces à fournir pour votre contrat ";

    private final JavaMailSender mailSender;

    @Value("${assurance.mail.from:noreply@assureasy.fr}")
    private String mailFrom;

    @Override
    public void envoyer(String email, String numeroContrat, List<String> pieces, String lien) {
        GabaritCourriel.envoyer(mailSender, mailFrom, new GabaritCourriel.Courriel(email, objet(numeroContrat),
                texte(numeroContrat, pieces, lien), html(numeroContrat, pieces, lien), null, null));
    }

    static String objet(String numeroContrat) {
        return OBJET + numeroContrat;
    }

    static String texte(String numeroContrat, List<String> pieces, String lien) {
        return GabaritCourriel.salutation(null) + "\n\n"
                + "Pour compléter le dossier de votre contrat " + numeroContrat + ", il nous manque encore :\n"
                + pieces.stream().map(piece -> "  • " + piece).collect(Collectors.joining("\n")) + "\n\n"
                + "Vous pouvez les déposer dans « Mes documents » :\n" + lien + "\n\n"
                + GabaritCourriel.SIGNATURE;
    }

    static String html(String numeroContrat, List<String> pieces, String lien) {
        String liste = pieces.stream()
                .map(piece -> "&bull;&nbsp;" + HtmlUtils.htmlEscape(piece))
                .collect(Collectors.joining("<br>"));
        return GabaritCourriel.html(null,
                "Pour compléter le dossier de votre contrat <strong>" + HtmlUtils.htmlEscape(numeroContrat)
                        + "</strong>, il nous manque encore :",
                liste,
                "Vous pouvez les déposer dans <a href=\"" + HtmlUtils.htmlEscape(lien)
                        + "\" style=\"color:#A82B27;\">Mes documents</a>.");
    }
}
