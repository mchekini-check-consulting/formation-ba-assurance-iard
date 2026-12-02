package net.checkconsulting.assuranceiard.api.service.impaye;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.service.GabaritCourriel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * US-65 : envoie la confirmation de régularisation de l'impayé par e-mail (garanties reprises le lendemain à 12h).
 * Aucune donnée personnelle dans les logs.
 */
@Component
@RequiredArgsConstructor
public class SmtpEnvoiRegularisationImpaye {

    static final String OBJET = "Votre paiement a bien été reçu – Assur'Easy";
    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRANCE);

    private final JavaMailSender mailSender;

    @Value("${assurance.mail.from:noreply@assureasy.fr}")
    private String mailFrom;

    public void envoyer(String email, String prenom, String numeroContrat, BigDecimal montant,
            LocalDate garantiesReprisesLe, String lien) {
        GabaritCourriel.envoyer(mailSender, mailFrom, new GabaritCourriel.Courriel(email, OBJET,
                texte(prenom, numeroContrat, montant, garantiesReprisesLe, lien),
                html(prenom, numeroContrat, montant, garantiesReprisesLe, lien),
                null, null));
    }

    static String texte(String prenom, String numeroContrat, BigDecimal montant,
            LocalDate garantiesReprisesLe, String lien) {
        return GabaritCourriel.salutation(prenom) + "\n\n"
                + "Nous avons bien reçu votre paiement de " + String.format(Locale.FRANCE, "%.2f €", montant)
                + " pour le contrat " + numeroContrat + ". Votre situation est régularisée.\n\n"
                + "Vos garanties reprendront le " + garantiesReprisesLe.format(FORMAT_DATE) + " à 12h00.\n\n"
                + "Retrouvez votre contrat dans votre espace client :\n" + lien + "\n\n"
                + GabaritCourriel.SIGNATURE;
    }

    static String html(String prenom, String numeroContrat, BigDecimal montant,
            LocalDate garantiesReprisesLe, String lien) {
        return GabaritCourriel.html(prenom,
                "Nous avons bien reçu votre paiement de <strong>"
                        + String.format(Locale.FRANCE, "%.2f €", montant)
                        + "</strong> pour le contrat <strong>" + HtmlUtils.htmlEscape(numeroContrat)
                        + "</strong>. Votre situation est régularisée.",
                "Vos garanties reprendront le <strong>" + garantiesReprisesLe.format(FORMAT_DATE)
                        + " à 12h00</strong>.",
                "Retrouvez votre contrat dans " + GabaritCourriel.lienEspaceClient(lien) + ".");
    }
}
