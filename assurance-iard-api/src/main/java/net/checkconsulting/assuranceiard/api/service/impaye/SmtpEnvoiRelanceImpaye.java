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
 * US-65 : envoie la relance d'un impayé par e-mail (montant dû, lien de régularisation).
 * Aucune donnée personnelle dans les logs.
 */
@Component
@RequiredArgsConstructor
public class SmtpEnvoiRelanceImpaye {

    static final String OBJET = "Votre paiement est en attente – Assur'Easy";

    private final JavaMailSender mailSender;

    @Value("${assurance.mail.from:noreply@assureasy.fr}")
    private String mailFrom;

    public void envoyer(String email, String prenom, String numeroContrat, BigDecimal montant, String lien) {
        GabaritCourriel.envoyer(mailSender, mailFrom, new GabaritCourriel.Courriel(email, OBJET,
                texte(prenom, numeroContrat, montant, lien),
                html(prenom, numeroContrat, montant, lien),
                null, null));
    }

    static String texte(String prenom, String numeroContrat, BigDecimal montant, String lien) {
        return GabaritCourriel.salutation(prenom) + "\n\n"
                + "Un paiement de " + String.format(Locale.FRANCE, "%.2f €", montant)
                + " est en attente pour votre contrat " + numeroContrat + ".\n\n"
                + "Pour régulariser votre situation, rendez-vous dans votre espace client :\n" + lien + "\n"
                + "ou contactez notre service client.\n\n"
                + GabaritCourriel.SIGNATURE;
    }

    static String html(String prenom, String numeroContrat, BigDecimal montant, String lien) {
        return GabaritCourriel.html(prenom,
                "Un paiement de <strong>" + String.format(Locale.FRANCE, "%.2f €", montant)
                        + "</strong> est en attente pour votre contrat <strong>"
                        + HtmlUtils.htmlEscape(numeroContrat) + "</strong>.",
                "Pour régulariser votre situation, rendez-vous dans "
                        + GabaritCourriel.lienEspaceClient(lien)
                        + " ou contactez notre service client.");
    }
}
