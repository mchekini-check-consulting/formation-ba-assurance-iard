package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

/** US-17, AC5, RG6 : la relance liste les pièces à fournir et mène à « Mes documents », sans autre donnée. */
@ExtendWith(MockitoExtension.class)
class SmtpEnvoiRelancePiecesTest {

    private static final String LIEN = "https://frontend.exemple.test/espace-client/documents";

    @Mock
    private JavaMailSender mailSender;

    static List<Part> parties(Part part) throws Exception {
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
    void ac5EnvoieLaListeDesPiecesSansPieceJointe() throws Exception {
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(message);
        SmtpEnvoiRelancePieces service = new SmtpEnvoiRelancePieces(mailSender);
        ReflectionTestUtils.setField(service, "mailFrom", "noreply@assureasy.fr");

        service.envoyer("bruno@exemple.fr", List.of("Pièce d'identité", "Justificatif de domicile"), LIEN);

        verify(mailSender).send(message);
        message.saveChanges();
        assertThat(message.getSubject()).isEqualTo(SmtpEnvoiRelancePieces.OBJET);
        assertThat(message.getAllRecipients()).extracting(Object::toString).containsExactly("bruno@exemple.fr");
        List<Part> parties = parties(message);
        assertThat(parties).allSatisfy(partie -> assertThat(partie.getFileName()).isNull());
        assertThat(parties.get(0).getContent().toString()).contains("Pièce d'identité", "Justificatif de domicile",
                LIEN);
    }

    @Test
    void rg6LeTexteNeCiteQueLesPiecesEtLeLien() {
        String texte = SmtpEnvoiRelancePieces.texte(List.of("Justificatif de domicile"), LIEN);

        assertThat(texte).startsWith("Bonjour,").contains("  • Justificatif de domicile", LIEN)
                .endsWith(GabaritCourriel.SIGNATURE);
    }

    @Test
    void leHtmlEstEchappe() {
        assertThat(SmtpEnvoiRelancePieces.html(List.of("<b>Piece</b>"), "https://x/a?b=1&c=2"))
                .contains("&lt;b&gt;Piece&lt;/b&gt;", "https://x/a?b=1&amp;c=2", "Mes documents")
                .doesNotContain("<b>Piece</b>");
    }
}
