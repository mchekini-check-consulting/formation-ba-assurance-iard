package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SmtpEnvoiEmailContratTest {

    @Mock
    private JavaMailSender mailSender;

    private SmtpEnvoiEmailContrat service;

    @BeforeEach
    void setUp() {
        service = new SmtpEnvoiEmailContrat(mailSender);
        ReflectionTestUtils.setField(service, "mailFrom", "noreply@assureasy.fr");
    }

    @Test
    void envoyeUnEmailAvecLeCodeAuDestinataire() {
        service.envoyer("client@example.com", "123456");

        ArgumentCaptor<SimpleMailMessage> captor = forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        SimpleMailMessage message = captor.getValue();

        assertThat(message.getFrom()).isEqualTo("noreply@assureasy.fr");
        assertThat(message.getTo()).containsExactly("client@example.com");
        assertThat(message.getSubject()).contains("signature");
        assertThat(message.getText()).contains("123456");
    }

    // ---- formule d'appel ----

    @Test
    void confirmationContientBonjourMmeAvecNomEtPrenom() throws Exception {
        MimeMessage mime = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(mime);

        service.envoyerConfirmationSignature(
                "client@example.com", "Mme", "Camille", "Martin",
                "AUTO-2026-000001", null, null, List.of());

        verify(mailSender).send(any(MimeMessage.class));
        assertThat(texteEmail(mime)).contains("Bonjour Mme Camille Martin,");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {""})
    void confirmationAvecPrenomAbsentRetourneBonjour(String prenom) throws Exception {
        MimeMessage mime = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(mime);

        service.envoyerConfirmationSignature(
                "client@example.com", "Mme", prenom, "Martin",
                "AUTO-2026-000001", null, null, List.of());

        assertThat(texteEmail(mime)).startsWith("Bonjour,");
    }

    @Test
    void aucunMailNeContientLaChaineLitteraleNull() throws Exception {
        MimeMessage mime = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(mime);

        service.envoyerConfirmationSignature(
                "client@example.com", null, null, null,
                "AUTO-2026-000001", null, null, List.of());

        assertThat(texteEmail(mime))
                .doesNotContainIgnoringCase("null");
    }

    @Test
    void mandatSepaContientBonjourAvecCivilite() throws Exception {
        MimeMessage mime = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(mime);

        service.envoyerMandatSepa(
                "client@example.com", "M.", "Jean", "Dupont",
                "AUTO-2026-000001", LocalDate.of(2026, 12, 15),
                new BigDecimal("42.50"), new byte[1]);

        assertThat(texteEmail(mime)).contains("Bonjour M. Jean Dupont,");
    }

    @Test
    void us64LEcheancierDUs31GardeSonContenuEtAnnonceLeJourNonOuvre() throws Exception {
        MimeMessage mime = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(mime);

        service.envoyerMandatSepa(
                "client@example.com", "M.", "Jean", "Dupont",
                "AUTO-2026-000001", LocalDate.of(2026, 12, 15),
                new BigDecimal("42.50"), new byte[1]);

        assertThat(texteEmail(mime))
                .contains("l'échéancier de vos cotisations", "15/12/2026", "42,50",
                        "Ce document vaut pré-notification des prélèvements SEPA.",
                        "Si ce jour n'est pas ouvré, le prélèvement a lieu le jour ouvré suivant.");
    }

    private static String texteEmail(MimeMessage mime) throws Exception {
        return extraireTexte(mime.getContent());
    }

    private static String extraireTexte(Object content) throws Exception {
        if (content instanceof String s) {
            return s;
        }
        if (content instanceof Multipart mp) {
            return extraireTexte(mp.getBodyPart(0).getContent());
        }
        return content.toString();
    }
}
