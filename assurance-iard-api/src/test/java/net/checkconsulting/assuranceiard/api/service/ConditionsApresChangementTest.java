package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import net.checkconsulting.assuranceiard.api.service.document.DocumentsGeneresService;
import net.checkconsulting.assuranceiard.api.service.document.MotifRegeneration;
import net.checkconsulting.assuranceiard.api.service.document.RegenerationContratService;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;

class ConditionsApresChangementTest {

    private static final String EMAIL = "camille@exemple.fr";
    private static final byte[] PDF = {'%', 'P', 'D', 'F'};

    private final RegenerationContratService regeneration = mock(RegenerationContratService.class);
    private final DocumentsGeneresService documents = mock(DocumentsGeneresService.class);
    private final DonneesContratRepository contrats = mock(DonneesContratRepository.class);
    private final EnvoiConditionsApresChangement envoi = mock(EnvoiConditionsApresChangement.class);
    private final ConditionsApresChangement service = new ConditionsApresChangement(regeneration, documents,
            contrats, envoi);

    /** Une nouvelle version pour ce contrat ; son PDF est stocké ou non. */
    private void version(long contratId, boolean stocke) {
        Document document = new Document();
        document.setId(100 + contratId);
        document.setVersion(2);
        document.setStocke(stocke);
        when(regeneration.regenererSansEnvoi(contratId, MotifRegeneration.COORDONNEES)).thenReturn(document);
        when(documents.telecharger(100 + contratId))
                .thenReturn(new DocumentService.Fichier("cp-" + contratId + ".pdf", "pdf", PDF));
        when(contrats.numero(contratId)).thenReturn(Optional.of("AE-" + contratId));
    }

    private static EnvoiConditionsApresChangement.Conditions jointes(long contratId) {
        return new EnvoiConditionsApresChangement.Conditions("AE-" + contratId, 2, "cp-" + contratId + ".pdf", PDF);
    }

    @Test
    void ac5UnSeulEmailAvecLesConditionsDeTousLesContrats() {
        version(1, true);
        version(2, true);

        service.regenererEtEnvoyer(List.of(1L, 2L), EMAIL, "Camille");

        verify(envoi).envoyer(EMAIL, "Camille", List.of(jointes(1), jointes(2)));
    }

    @Test
    void unEchecSurUnContratNEmpechePasLesAutres() {
        when(regeneration.regenererSansEnvoi(1L, MotifRegeneration.COORDONNEES))
                .thenThrow(new IllegalStateException("base indisponible"));
        version(2, false);
        version(3, true);

        service.regenererEtEnvoyer(List.of(1L, 2L, 3L), EMAIL, "Camille");

        // Le PDF du contrat 2 sera produit par la reprise de T-03 : il n'est pas joint.
        verify(envoi).envoyer(EMAIL, "Camille", List.of(jointes(3)));
    }

    @Test
    void aucunPdfProduitAucunEmailEtAucuneErreur() {
        version(1, false);

        assertThatCode(() -> service.regenererEtEnvoyer(List.of(1L), EMAIL, "Camille")).doesNotThrowAnyException();

        verifyNoInteractions(envoi);
    }

    @Test
    void unEchecDEnvoiNeRemonteJamaisAuClient() {
        version(1, true);
        doThrow(new MailSendException("SMTP indisponible")).when(envoi).envoyer(anyString(), anyString(), any());

        assertThatCode(() -> service.regenererEtEnvoyer(List.of(1L), EMAIL, "Camille")).doesNotThrowAnyException();
    }
}
