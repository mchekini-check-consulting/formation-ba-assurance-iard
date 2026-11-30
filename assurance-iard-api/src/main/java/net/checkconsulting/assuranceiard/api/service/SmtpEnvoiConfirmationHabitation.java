package net.checkconsulting.assuranceiard.api.service;

import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.service.document.MiseEnForme;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * US-17, AC2 à AC4 : confirmation de souscription habitation via SMTP (Mailpit en local, dev et qualif), documents
 * joints ({@link GabaritCourriel}). Aucune donnée personnelle dans les logs.
 */
@Component
@RequiredArgsConstructor
public class SmtpEnvoiConfirmationHabitation implements EnvoiConfirmationHabitation {

    static final String OBJET = "Votre logement est assuré – Assur'Easy";
    private static final String ANCIEN_CONTRAT = "Assur'Easy se charge de résilier votre ancien contrat ; nous vous "
            + "informerons de sa date de fin.";

    private final JavaMailSender mailSender;

    @Value("${assurance.mail.from:noreply@assureasy.fr}")
    private String mailFrom;

    @Override
    public void envoyer(Confirmation confirmation, List<GabaritCourriel.PieceJointe> documents) {
        GabaritCourriel.envoyer(mailSender, mailFrom, new GabaritCourriel.Courriel(confirmation.email(), OBJET,
                texte(confirmation), html(confirmation), null, null), documents);
    }

    static String texte(Confirmation c) {
        StringBuilder texte = new StringBuilder(GabaritCourriel.salutation(c.prenom())).append("\n\n")
                .append("Votre contrat d'assurance habitation n° ").append(c.numeroContrat())
                .append(" est signé. Il prend effet le ").append(MiseEnForme.date(c.dateEffet())).append(".\n\n")
                .append("Vous trouverez ci-joint votre contrat signé, votre attestation, les conditions générales, "
                        + "votre mandat SEPA et votre fiche conseil. Ils sont aussi dans votre espace client :\n")
                .append(c.lien()).append("\n\n")
                .append(renonciation(c)).append("\n\n");
        if (c.resiliationAncienContrat()) {
            texte.append(ANCIEN_CONTRAT).append("\n\n");
        }
        return texte.append(GabaritCourriel.SIGNATURE).toString();
    }

    static String html(Confirmation c) {
        List<String> paragraphes = new ArrayList<>(List.of(
                "Votre contrat d'assurance habitation n° <strong>" + HtmlUtils.htmlEscape(c.numeroContrat())
                        + "</strong> est signé. Il prend effet le <strong>" + MiseEnForme.date(c.dateEffet())
                        + "</strong>.",
                "Vous trouverez ci-joint votre contrat signé, votre attestation, les conditions générales, votre "
                        + "mandat SEPA et votre fiche conseil. Ils sont aussi dans "
                        + GabaritCourriel.lienEspaceClient(c.lien()) + ".",
                HtmlUtils.htmlEscape(renonciation(c))));
        if (c.resiliationAncienContrat()) {
            paragraphes.add(HtmlUtils.htmlEscape(ANCIEN_CONTRAT));
        }
        return GabaritCourriel.html(c.prenom(), paragraphes.toArray(new String[0]));
    }

    /** AC3, RG1 : délai de renonciation de 14 jours calendaires (article L112-2-1 du Code des assurances). */
    private static String renonciation(Confirmation c) {
        return "Vous pouvez encore changer d'avis : vous pouvez renoncer à votre contrat jusqu'au "
                + MiseEnForme.date(c.dateLimiteRenonciation())
                + " inclus (article L112-2-1 du Code des assurances).";
    }
}
