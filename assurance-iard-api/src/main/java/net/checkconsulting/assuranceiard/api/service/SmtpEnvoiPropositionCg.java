package net.checkconsulting.assuranceiard.api.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.config.ConnexionProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** US-67 : envoi SMTP des e-mails du cycle d'acceptation des nouvelles conditions générales. */
@Component
@RequiredArgsConstructor
public class SmtpEnvoiPropositionCg implements EnvoiPropositionCg {

    static final String OBJET_RELANCE = "Rappel : vos nouvelles conditions générales attendent votre accord – Assur'Easy";
    static final String OBJET_ACCEPTATION = "Conditions générales acceptées – vos documents à jour – Assur'Easy";
    static final String OBJET_SUPPORT = "[ALERTE] Acceptation CG en échec définitif";

    private final JavaMailSender mailSender;
    private final ConnexionProperties proprietes;

    @Value("${assurance.mail.from:noreply@assureasy.fr}")
    private String mailFrom;

    @Override
    public void envoyerProposition(String email, String prenom, String numeroContrat, String lienContrat,
            String nomFichierCg, byte[] pdfCg) {
        String texte = GabaritCourriel.salutation(prenom) + "\n\n"
                + "De nouvelles conditions générales sont disponibles pour votre contrat " + numeroContrat + ".\n\n"
                + "Merci de les consulter (en pièce jointe) et de les accepter depuis votre espace client :\n"
                + lienContrat + "\n\n"
                + GabaritCourriel.SIGNATURE;
        String html = GabaritCourriel.html(prenom,
                "De nouvelles conditions générales sont disponibles pour votre contrat <strong>"
                        + HtmlUtils.htmlEscape(numeroContrat) + "</strong>.",
                "Merci de les consulter (en pièce jointe) et de les accepter depuis "
                        + GabaritCourriel.lienEspaceClient(lienContrat) + ".");
        GabaritCourriel.envoyer(mailSender, mailFrom,
                new GabaritCourriel.Courriel(email,
                        "Nouvelles conditions générales de votre contrat n° " + numeroContrat, texte, html, null, null),
                List.of(new GabaritCourriel.PieceJointe(nomFichierCg, pdfCg)));
    }

    @Override
    public void envoyerRelance(String email, String prenom, String numeroContrat, String lienContrat,
            String nomFichierCg, byte[] pdfCg) {
        String texte = GabaritCourriel.salutation(prenom) + "\n\n"
                + "Rappel : les nouvelles conditions générales de votre contrat " + numeroContrat
                + " sont en attente de votre accord.\n\n"
                + "Vous pouvez les accepter depuis votre espace client :\n" + lienContrat + "\n\n"
                + GabaritCourriel.SIGNATURE;
        String html = GabaritCourriel.html(prenom,
                "Rappel : les nouvelles conditions générales de votre contrat <strong>"
                        + HtmlUtils.htmlEscape(numeroContrat) + "</strong> sont en attente de votre accord.",
                "Vous pouvez les accepter depuis " + GabaritCourriel.lienEspaceClient(lienContrat) + ".");
        GabaritCourriel.envoyer(mailSender, mailFrom,
                new GabaritCourriel.Courriel(email, OBJET_RELANCE, texte, html, null, null),
                List.of(new GabaritCourriel.PieceJointe(nomFichierCg, pdfCg)));
    }

    @Override
    public void envoyerAcceptation(String email, String prenom, String numeroContrat,
            String nomFichierCp, byte[] pdfCp, String nomFichierCg, byte[] pdfCg) {
        String texte = GabaritCourriel.salutation(prenom) + "\n\n"
                + "Vous avez accepté les nouvelles conditions générales pour votre contrat " + numeroContrat + ".\n\n"
                + "Vos conditions particulières mises à jour et vos nouvelles conditions générales sont jointes.\n\n"
                + GabaritCourriel.SIGNATURE;
        String html = GabaritCourriel.html(prenom,
                "Vous avez accepté les nouvelles conditions générales pour votre contrat <strong>"
                        + HtmlUtils.htmlEscape(numeroContrat) + "</strong>.",
                "Vos conditions particulières mises à jour et vos nouvelles conditions générales sont jointes à ce message.");
        GabaritCourriel.envoyer(mailSender, mailFrom,
                new GabaritCourriel.Courriel(email, OBJET_ACCEPTATION, texte, html, null, null),
                List.of(new GabaritCourriel.PieceJointe(nomFichierCp, pdfCp),
                        new GabaritCourriel.PieceJointe(nomFichierCg, pdfCg)));
    }

    @Override
    public void alerterSupport(String numeroContrat) {
        String corps = "Contrat " + numeroContrat + " : 5 échecs de génération des CP suite à l'acceptation des CG. "
                + "Une intervention manuelle est nécessaire.";
        GabaritCourriel.envoyer(mailSender, mailFrom,
                new GabaritCourriel.Courriel(mailFrom, OBJET_SUPPORT, corps, "<p>" + corps + "</p>", null, null));
    }
}
