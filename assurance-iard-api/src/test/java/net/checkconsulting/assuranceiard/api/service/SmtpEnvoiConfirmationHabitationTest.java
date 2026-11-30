package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.MessagingException;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.LocalDate;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

/** US-17, AC2 à AC4 : e-mail de confirmation habitation, documents joints. */
@ExtendWith(MockitoExtension.class)
class SmtpEnvoiConfirmationHabitationTest {

    private static final byte[] PDF = {'%', 'P', 'D', 'F'};
    private static final String LIEN = "https://frontend.exemple.test/espace-client/contrats/AE-2026-000001";

    @Mock
    private JavaMailSender mailSender;

    private static EnvoiConfirmationHabitation.Confirmation confirmation(boolean hamon) {
        return new EnvoiConfirmationHabitation.Confirmation("camille@exemple.fr", "Camille", "AE-2026-000001",
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 14), hamon, LIEN);
    }

    @Test
    void ac2JointTousLesDocumentsEtMeneALaFicheDuContrat() throws Exception {
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(message);
        SmtpEnvoiConfirmationHabitation service = new SmtpEnvoiConfirmationHabitation(mailSender);
        ReflectionTestUtils.setField(service, "mailFrom", "noreply@assureasy.fr");

        service.envoyer(confirmation(false), List.of(new GabaritCourriel.PieceJointe("cp.pdf", PDF),
                new GabaritCourriel.PieceJointe("attestation.pdf", PDF)));

        verify(mailSender).send(message);
        message.saveChanges();
        assertThat(message.getSubject()).isEqualTo(SmtpEnvoiConfirmationHabitation.OBJET);
        assertThat(SmtpEnvoiRelancePiecesTest.parties(message).stream().map(SmtpEnvoiConfirmationHabitationTest::nom))
                .contains("cp.pdf", "attestation.pdf");
    }

    @Test
    void ac3EtAc4LeTexteDonneLaDateLimiteEtLaResiliationDeLAncienContrat() {
        String texte = SmtpEnvoiConfirmationHabitation.texte(confirmation(true));

        assertThat(texte).contains("Bonjour Camille,", "AE-2026-000001", "01/12/2026", "14/12/2026",
                "L112-2-1", "attestation", "mandat SEPA", "fiche conseil", LIEN,
                "Assur'Easy se charge de résilier votre ancien contrat");
    }

    @Test
    void sansResiliationDemandeeRienSurLAncienContrat() {
        assertThat(SmtpEnvoiConfirmationHabitation.texte(confirmation(false))).doesNotContain("ancien contrat");
        assertThat(SmtpEnvoiConfirmationHabitation.html(confirmation(false))).doesNotContain("ancien contrat");
    }

    @Test
    void leHtmlEstEchappe() {
        assertThat(SmtpEnvoiConfirmationHabitation.html(confirmation(true)))
                .contains("Bonjour Camille,", "<strong>AE-2026-000001</strong>", "14/12/2026",
                        "Assur&#39;Easy se charge");
    }

    private static String nom(Part partie) {
        try {
            return partie.getFileName();
        } catch (MessagingException erreur) {
            return null;
        }
    }
}
