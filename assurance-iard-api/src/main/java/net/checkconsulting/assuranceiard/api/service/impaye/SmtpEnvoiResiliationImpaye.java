package net.checkconsulting.assuranceiard.api.service.impaye;

import java.math.BigDecimal;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.service.GabaritCourriel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * US-65 : envoie la notification de résiliation de contrat pour impayé par e-mail.
 * Aucune donnée personnelle dans les logs.
 */
@Component
@RequiredArgsConstructor
public class SmtpEnvoiResiliationImpaye {

    private final JavaMailSender mailSender;

    @Value("${assurance.mail.from:noreply@assureasy.fr}")
    private String mailFrom;

    public void envoyer(String email, String prenom, String numeroContrat, BigDecimal montant, String lien) {
        String objet = "Votre contrat " + numeroContrat + " est résilié – Assur'Easy";
        GabaritCourriel.envoyer(mailSender, mailFrom, new GabaritCourriel.Courriel(email, objet,
                texte(prenom, numeroContrat, montant, lien),
                html(prenom, numeroContrat, montant, lien),
                null, null));
    }

    static String texte(String prenom, String numeroContrat, BigDecimal montant, String lien) {
        return GabaritCourriel.salutation(prenom) + "\n\n"
                + "Faute de règlement, votre contrat " + numeroContrat
                + " a été résilié pour impayé. Le solde restant dû est de "
                + String.format(Locale.FRANCE, "%.2f €", montant) + ".\n\n"
                + "Pour régulariser l'ancien solde, rendez-vous dans votre espace client :\n" + lien + "\n"
                + "ou contactez notre service client.\n\n"
                + GabaritCourriel.SIGNATURE;
    }

    static String html(String prenom, String numeroContrat, BigDecimal montant, String lien) {
        return GabaritCourriel.html(prenom,
                "Faute de règlement, votre contrat <strong>" + HtmlUtils.htmlEscape(numeroContrat)
                        + "</strong> a été résilié pour impayé. Le solde restant dû est de <strong>"
                        + String.format(Locale.FRANCE, "%.2f €", montant) + "</strong>.",
                "Pour régulariser l'ancien solde, rendez-vous dans "
                        + GabaritCourriel.lienEspaceClient(lien)
                        + " ou contactez notre service client.");
    }
}
