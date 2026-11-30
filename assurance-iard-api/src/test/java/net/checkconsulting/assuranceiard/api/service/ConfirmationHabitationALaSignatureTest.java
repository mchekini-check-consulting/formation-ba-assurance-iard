package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.repository.DocumentRepository;
import net.checkconsulting.assuranceiard.api.service.document.DemandeDocument;
import net.checkconsulting.assuranceiard.api.service.document.DocumentsGeneresService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** US-17, AC2 : documents créés à la signature, puis e-mail de confirmation avec les PDF disponibles. */
class ConfirmationHabitationALaSignatureTest {

    private static final long CONTRAT = 42L;
    private static final byte[] PDF = {'%', 'P', 'D', 'F'};
    private static final EnvoiConfirmationHabitation.Confirmation CONFIRMATION =
            new EnvoiConfirmationHabitation.Confirmation("camille@exemple.fr", "Camille", "AE-2026-000001",
                    LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 14), false, "https://x/contrats/AE");

    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final DocumentsGeneresService service = mock(DocumentsGeneresService.class);
    private final EnvoiConfirmationHabitation envoi = mock(EnvoiConfirmationHabitation.class);
    private final ConfirmationHabitationALaSignature confirmation = new ConfirmationHabitationALaSignature(
            documents, service, envoi, mock(PlatformTransactionManager.class));

    @AfterEach
    void nettoyer() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static Document stocke(long id, String type) {
        Document document = new Document();
        document.setId(id);
        document.setType(type);
        document.setStocke(true);
        return document;
    }

    @Test
    @SuppressWarnings("unchecked")
    void creeLesDocumentsManquantsPuisEnvoieLEMailAvecLesPdfDisponibles() {
        when(documents.enVigueur(CONTRAT, "CONDITIONS_PARTICULIERES", ""))
                .thenReturn(Optional.of(stocke(1L, "CONDITIONS_PARTICULIERES")));
        when(documents.enVigueur(CONTRAT, "ATTESTATION", ""))
                .thenReturn(Optional.empty(), Optional.of(stocke(2L, "ATTESTATION")));
        when(documents.enVigueur(0L, "CONDITIONS_GENERALES", "HABITATION"))
                .thenReturn(Optional.of(stocke(3L, "CONDITIONS_GENERALES")));
        Document nonStocke = stocke(4L, "MANDAT_SEPA");
        nonStocke.setStocke(false);
        when(documents.enVigueur(CONTRAT, "MANDAT_SEPA", "")).thenReturn(Optional.of(nonStocke));
        when(service.telecharger(1L)).thenReturn(new DocumentService.Fichier("cp-v1.pdf", "pdf", PDF));
        when(service.telecharger(2L)).thenReturn(new DocumentService.Fichier("attestation-v1", "pdf", PDF));
        when(service.telecharger(3L)).thenThrow(new IllegalStateException("empreinte"));

        confirmation.confirmerApresSignature(CONTRAT, CONFIRMATION);

        ArgumentCaptor<DemandeDocument> demandes = ArgumentCaptor.forClass(DemandeDocument.class);
        verify(service, times(2)).generer(demandes.capture());
        assertThat(demandes.getAllValues()).extracting(DemandeDocument::type)
                .containsExactly(TypeDocument.ATTESTATION, TypeDocument.FICHE_CONSEIL);
        ArgumentCaptor<List<GabaritCourriel.PieceJointe>> pieces = ArgumentCaptor.forClass(List.class);
        verify(envoi).envoyer(eq(CONFIRMATION), pieces.capture());
        assertThat(pieces.getValue()).extracting(GabaritCourriel.PieceJointe::nomFichier)
                .containsExactly("cp-v1.pdf", "attestation-v1.pdf");
    }

    @Test
    void unEchecDeDocumentOuDEMailNeRemetJamaisLaSignatureEnCause() {
        when(service.generer(any())).thenThrow(new IllegalStateException("PDF"));
        doThrow(new IllegalStateException("SMTP")).when(envoi).envoyer(any(), anyList());

        confirmation.confirmerApresSignature(CONTRAT, CONFIRMATION);

        verify(service, times(4)).generer(any());
        verify(envoi).envoyer(eq(CONFIRMATION), eq(List.of()));
    }

    @Test
    void dansUneTransactionAttendLEnregistrementDeLaSignature() {
        TransactionSynchronizationManager.initSynchronization();

        confirmation.confirmerApresSignature(CONTRAT, CONFIRMATION);

        verify(envoi, never()).envoyer(any(), anyList());
        List<TransactionSynchronization> programmees = TransactionSynchronizationManager.getSynchronizations();
        assertThat(programmees).hasSize(1);
        programmees.get(0).afterCommit();
        verify(envoi).envoyer(eq(CONFIRMATION), anyList());
    }
}
