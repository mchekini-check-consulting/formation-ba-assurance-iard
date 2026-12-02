package net.checkconsulting.assuranceiard.api.service.impaye;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.service.GabaritCourriel;
import net.checkconsulting.assuranceiard.api.service.GabaritCourriel.PieceJointe;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * US-65 : envoie la mise en demeure par e-mail (montant dû, article L113-3, dates de suspension et résiliation,
 * PDF joint). Aucune donnée personnelle dans les logs.
 */
@Component
@RequiredArgsConstructor
public class SmtpEnvoiMiseEnDemeure {

    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRANCE);

    private final JavaMailSender mailSender;

    @Value("${assurance.mail.from:noreply@assureasy.fr}")
    private String mailFrom;

    public void envoyer(String email, String prenom, String numeroContrat, BigDecimal montant,
            LocalDate dateSuspension, LocalDate dateResiliation, String lien, byte[] pdf) {
        String objet = "Mise en demeure de payer – contrat " + numeroContrat + " – Assur'Easy";
        String nomFichier = "mise-en-demeure-" + numeroContrat + ".pdf";
        List<PieceJointe> pieces = pdf != null ? List.of(new PieceJointe(nomFichier, pdf)) : List.of();
        GabaritCourriel.envoyer(mailSender, mailFrom,
                new GabaritCourriel.Courriel(email, objet,
                        texte(prenom, numeroContrat, montant, dateSuspension, dateResiliation, lien),
                        html(prenom, numeroContrat, montant, dateSuspension, dateResiliation, lien),
                        nomFichier, pdf),
                pieces);
    }

    static String texte(String prenom, String numeroContrat, BigDecimal montant,
            LocalDate dateSuspension, LocalDate dateResiliation, String lien) {
        return GabaritCourriel.salutation(prenom) + "\n\n"
                + "Conformément à l'article L113-3 du Code des assurances, nous vous mettons en demeure de "
                + "régler la somme de " + String.format(Locale.FRANCE, "%.2f €", montant)
                + " due au titre de votre contrat " + numeroContrat + ".\n\n"
                + "Sans règlement de votre part :\n"
                + "- Vos garanties seront suspendues le " + dateSuspension.format(FORMAT_DATE) + ".\n"
                + "- Votre contrat sera résilié le " + dateResiliation.format(FORMAT_DATE) + ".\n\n"
                + "Pour régulariser votre situation, rendez-vous dans votre espace client :\n" + lien + "\n\n"
                + GabaritCourriel.SIGNATURE;
    }

    static String html(String prenom, String numeroContrat, BigDecimal montant,
            LocalDate dateSuspension, LocalDate dateResiliation, String lien) {
        return GabaritCourriel.html(prenom,
                "Conformément à l'article L113-3 du Code des assurances, nous vous mettons en demeure de "
                        + "régler la somme de <strong>" + String.format(Locale.FRANCE, "%.2f €", montant)
                        + "</strong> due au titre de votre contrat <strong>"
                        + HtmlUtils.htmlEscape(numeroContrat) + "</strong>.",
                "Sans règlement de votre part, vos garanties seront suspendues le <strong>"
                        + dateSuspension.format(FORMAT_DATE) + "</strong> et votre contrat sera résilié le <strong>"
                        + dateResiliation.format(FORMAT_DATE) + "</strong>.",
                "Pour régulariser votre situation, rendez-vous dans "
                        + GabaritCourriel.lienEspaceClient(lien) + ".");
    }
}
