package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import net.checkconsulting.assuranceiard.api.config.ConnexionProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

class SmtpEnvoiConditionsApresChangementTest {

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));

    /** Toutes les parties « feuilles » du message (texte, HTML, pièces jointes). */
    private static List<Part> parties(Part part) throws Exception {
        List<Part> resultat = new ArrayList<>();
        if (part.getContent() instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                resultat.addAll(parties(multipart.getBodyPart(i)));
            }
        } else {
            resultat.add(part);
        }
        return resultat;
    }

    @Test
    void ac5UnEmailAvecUnPdfParContratLaMentionEtLeLienVersLesContrats() throws Exception {
        SmtpEnvoiConditionsApresChangement service = new SmtpEnvoiConditionsApresChangement(mailSender,
                new ConnexionProperties(false, "https://frontend.exemple.test"));
        ReflectionTestUtils.setField(service, "mailFrom", "noreply@assureasy.fr");
        when(mailSender.createMimeMessage()).thenReturn(message);
        byte[] pdf = {'%', 'P', 'D', 'F'};

        service.envoyer("camille@exemple.fr", "Camille", List.of(
                new EnvoiConditionsApresChangement.Conditions("AE-RECETTE-A03", 2, "a03-v2.pdf", pdf),
                new EnvoiConditionsApresChangement.Conditions("AE-RECETTE-H01", 3, "h01-v3.pdf", pdf)));

        verify(mailSender).send(message);
        message.saveChanges();
        assertThat(message.getAllRecipients()).extracting(Object::toString).containsExactly("camille@exemple.fr");
        assertThat(message.getSubject()).isEqualTo(SmtpEnvoiConditionsApresChangement.OBJET);
        List<Part> parties = parties(message);
        List<String> fichiers = new ArrayList<>();
        StringBuilder texte = new StringBuilder();
        for (Part part : parties) {
            if (part.getFileName() != null) {
                fichiers.add(part.getFileName());
            } else {
                texte.append(part.getContent());
            }
        }
        assertThat(fichiers).containsExactly("a03-v2.pdf", "h01-v3.pdf");
        assertThat(texte.toString()).contains("Bonjour Camille,", "Suite au changement de vos coordonnées",
                "contrat AE-RECETTE-A03 (version 2)", "contrat AE-RECETTE-H01 (version 3)",
                "https://frontend.exemple.test/espace-client/contrats");
    }
}
