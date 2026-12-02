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
 * US-65 : envoie la notification de suspension de contrat pour impayé par e-mail.
 * Aucune donnée personnelle dans les logs.
 */
@Component
@RequiredArgsConstructor
public class SmtpEnvoiSuspensionImpaye {

    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRANCE);

    private final JavaMailSender mailSender;

    @Value("${assurance.mail.from:noreply@assureasy.fr}")
    private String mailFrom;

    public void envoyer(String email, String prenom, String numeroContrat, BigDecimal montant,
            LocalDate dateResiliation, String lien) {
        String objet = "Votre contrat " + numeroContrat + " est suspendu – Assur'Easy";
        GabaritCourriel.envoyer(mailSender, mailFrom, new GabaritCourriel.Courriel(email, objet,
                texte(prenom, numeroContrat, montant, dateResiliation, lien),
                html(prenom, numeroContrat, montant, dateResiliation, lien),
                null, null));
    }

    static String texte(String prenom, String numeroContrat, BigDecimal montant,
            LocalDate dateResiliation, String lien) {
        return GabaritCourriel.salutation(prenom) + "\n\n"
                + "En raison d'un impayé de " + String.format(Locale.FRANCE, "%.2f €", montant)
                + ", votre contrat " + numeroContrat + " est suspendu. Vos garanties ne sont plus en vigueur.\n\n"
                + "Sans régularisation, votre contrat sera résilié le " + dateResiliation.format(FORMAT_DATE) + ".\n\n"
                + "Pour régulariser votre situation, rendez-vous dans votre espace client :\n" + lien + "\n\n"
                + GabaritCourriel.SIGNATURE;
    }

    static String html(String prenom, String numeroContrat, BigDecimal montant,
            LocalDate dateResiliation, String lien) {
        return GabaritCourriel.html(prenom,
                "En raison d'un impayé de <strong>" + String.format(Locale.FRANCE, "%.2f €", montant)
                        + "</strong>, votre contrat <strong>" + HtmlUtils.htmlEscape(numeroContrat)
                        + "</strong> est suspendu. Vos garanties ne sont plus en vigueur.",
                "Sans régularisation, votre contrat sera résilié le <strong>"
                        + dateResiliation.format(FORMAT_DATE) + "</strong>.",
                "Pour régulariser votre situation, rendez-vous dans "
                        + GabaritCourriel.lienEspaceClient(lien) + ".");
    }
}
