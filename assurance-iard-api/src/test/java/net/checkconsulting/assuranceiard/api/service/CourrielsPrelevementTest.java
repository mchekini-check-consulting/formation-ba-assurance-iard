package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;

class CourrielsPrelevementTest {

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final CourrielsPrelevement courriels = new CourrielsPrelevement(mailSender, "noreply@example.com");
    private final MimeMessage message = new MimeMessage((Session) null);

    @BeforeEach
    void preparer() {
        when(mailSender.createMimeMessage()).thenReturn(message);
    }

    /** Les textes (brut et HTML) et les noms des pièces jointes. */
    private static List<String> contenu(Part partie) throws Exception {
        List<String> trouves = new ArrayList<>();
        if (partie.getFileName() != null) {
            trouves.add(partie.getFileName());
        } else if (partie.getContent() instanceof Multipart parties) {
            for (int i = 0; i < parties.getCount(); i++) {
                trouves.addAll(contenu(parties.getBodyPart(i)));
            }
        } else if (partie.getContent() instanceof String texte) {
            trouves.add(texte);
        }
        return trouves;
    }

    private String envoye() throws Exception {
        verify(mailSender).send(message);
        message.saveChanges();
        return String.join("\n", contenu(message));
    }

    @Test
    void ac2LEcheancierContientDatesMontantsIbanMasqueRumIcsEtJourNonOuvre() throws Exception {
        courriels.envoyerEcheancier("client@example.com", "Camille", new CourrielsPrelevement.Echeancier("AE-1",
                List.of(new CourrielsPrelevement.Ligne(LocalDate.of(2027, 1, 10), new BigDecimal("18.50"))),
                "FR76 **** 4321", "RUM-1"));

        assertThat(envoye()).contains("10/01/2027 : 18,50 €", "FR76 **** 4321", "RUM-1", MandatService.ICS,
                MandatService.MENTION_JOUR_NON_OUVRE);
    }

    @Test
    void ac3LaFactureEstJointe() throws Exception {
        courriels.envoyerFacture("client@example.com", "Camille", "AE-1", "FAC-2026-000001",
                LocalDate.of(2026, 11, 10), new BigDecimal("18.50"), new byte[1]);

        assertThat(envoye()).contains("FAC-2026-000001.pdf", "18,50 €", "10/11/2026");
    }

    @Test
    void ac4LeRejetAnnonceLeMontantEtLeCourrierSansBoutonNiLien() throws Exception {
        courriels.envoyerRejet("client@example.com", "Camille", "AE-1", LocalDate.of(2026, 11, 10),
                new BigDecimal("18.50"));

        assertThat(envoye())
                .contains("rejeté", "18,50 €", "Un courrier suivra avec les modalités de régularisation.")
                .doesNotContain("href", "<button", "http://", "https://");
    }
}
