package net.checkconsulting.assuranceiard.api.service;

import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.config.ConnexionProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * US-66, AC5 : envoie par SMTP (Mailpit en local, dev et qualif) un seul e-mail avec les conditions particulières à
 * jour de chaque contrat ({@link GabaritCourriel}). Aucune donnée personnelle n'est écrite dans les logs.
 */
@Component
@RequiredArgsConstructor
public class SmtpEnvoiConditionsApresChangement implements EnvoiConditionsApresChangement {

    static final String OBJET = "Vos conditions particulières à jour – Assur'Easy";
    private static final String INTRODUCTION = "Suite au changement de vos coordonnées, vos conditions particulières "
            + "à jour sont jointes à ce message :";

    private final JavaMailSender mailSender;
    private final ConnexionProperties proprietes;

    @Value("${assurance.mail.from:noreply@assureasy.fr}")
    private String mailFrom;

    @Override
    public void envoyer(String email, String prenom, List<Conditions> conditions) {
        String lien = proprietes.urlFrontend() + "/espace-client/contrats";
        List<GabaritCourriel.PieceJointe> piecesJointes = conditions.stream()
                .map(une -> new GabaritCourriel.PieceJointe(une.nomFichier(), une.pdf()))
                .toList();
        GabaritCourriel.envoyer(mailSender, mailFrom, new GabaritCourriel.Courriel(email, OBJET,
                texte(prenom, conditions, lien), html(prenom, conditions, lien), null, null), piecesJointes);
    }

    static String texte(String prenom, List<Conditions> conditions, String lien) {
        return GabaritCourriel.salutation(prenom) + "\n\n"
                + INTRODUCTION + "\n"
                + conditions.stream().map(une -> "- " + ligne(une)).collect(Collectors.joining("\n"))
                + "\n\n"
                + "Vous les retrouvez aussi, avec les versions précédentes, dans votre espace client :\n" + lien
                + "\n\n"
                + GabaritCourriel.SIGNATURE;
    }

    static String html(String prenom, List<Conditions> conditions, String lien) {
        return GabaritCourriel.html(prenom,
                INTRODUCTION,
                conditions.stream().map(une -> HtmlUtils.htmlEscape(ligne(une)))
                        .collect(Collectors.joining("<br>")),
                "Vous les retrouvez aussi, avec les versions précédentes, dans "
                        + GabaritCourriel.lienEspaceClient(lien) + ".");
    }

    private static String ligne(Conditions conditions) {
        return "contrat " + conditions.numeroContrat() + " (version " + conditions.version() + ")";
    }
}
