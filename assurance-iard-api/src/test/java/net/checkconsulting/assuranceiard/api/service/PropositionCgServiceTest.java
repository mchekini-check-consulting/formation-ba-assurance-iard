package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.config.ConnexionProperties;
import net.checkconsulting.assuranceiard.api.dto.RegenerationResponse;
import net.checkconsulting.assuranceiard.api.exception.ContratInconnuException;
import net.checkconsulting.assuranceiard.api.exception.PropositionCgIntrouvableException;
import net.checkconsulting.assuranceiard.api.model.AcceptationCg;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.repository.AcceptationCgRepository;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DocumentRepository;
import net.checkconsulting.assuranceiard.api.service.DocumentService.Fichier;
import net.checkconsulting.assuranceiard.api.service.document.DocumentsGeneresService;
import net.checkconsulting.assuranceiard.api.service.document.MotifRegeneration;
import net.checkconsulting.assuranceiard.api.service.document.RegenerationContratService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionOperations;

/** US-67 : proposition et acceptation des nouvelles conditions générales. */
class PropositionCgServiceTest {

    private static final Instant MAINTENANT = Instant.parse("2026-11-30T02:00:00Z");
    private static final LocalDate AUJOURD_HUI = LocalDate.of(2026, 11, 30);

    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final AcceptationCgRepository acceptations = mock(AcceptationCgRepository.class);
    private final ContratRepository contrats = mock(ContratRepository.class);
    private final RegenerationContratService regeneration = mock(RegenerationContratService.class);
    private final DocumentsGeneresService documentsGeneres = mock(DocumentsGeneresService.class);
    private final EnvoiPropositionCg envoi = mock(EnvoiPropositionCg.class);
    private final PropositionCgService service = new PropositionCgService(
            documents, acceptations, contrats, regeneration, documentsGeneres, envoi,
            new ConnexionProperties(false, "https://ecran.exemple"),
            TransactionOperations.withoutTransaction(),
            Clock.fixed(MAINTENANT, ZoneOffset.UTC));

    private static Document cg(long id, String reference) {
        Document cg = new Document();
        cg.setId(id);
        cg.setType("CONDITIONS_GENERALES");
        cg.setReference(reference);
        cg.setStatut("EN_VIGUEUR");
        cg.setDateCreation(MAINTENANT.minusSeconds(3600));
        cg.setStocke(true);
        return cg;
    }

    private static Contrat contrat(long id, String numero) {
        Compte client = new Compte();
        client.setEmail("client@exemple.fr");
        client.setPrenom("Camille");
        Contrat contrat = new Contrat();
        contrat.setId(id);
        contrat.setNumero(numero);
        contrat.setCompte(client);
        return contrat;
    }

    private static AcceptationCg acceptation(long id, long contratId, long cgId, String etat) {
        AcceptationCg a = new AcceptationCg();
        a.setId(id);
        a.setContratId(contratId);
        a.setDocumentCgId(cgId);
        a.setEtat(etat);
        a.setNombreEchecs(0);
        a.setDateProposition(MAINTENANT);
        return a;
    }

    // ------------------------------------------------- batch ---------------------------------------------------

    @Test
    void batchProposeLesCgManquantes() {
        Document cgAuto = cg(10L, "AUTO");
        when(documents.cgEnVigueur()).thenReturn(List.of(cgAuto));
        when(acceptations.contratsAProposer(10L, cgAuto.getDateCreation(), "AUTO")).thenReturn(List.of(1L));
        Contrat contrat = contrat(1L, "AE-2026-001");
        when(contrats.findById(1L)).thenReturn(Optional.of(contrat));
        when(documentsGeneres.telecharger(10L)).thenReturn(new Fichier("cg-auto-v1.pdf", "pdf", new byte[]{1}));

        PropositionCgService.Bilan bilan = service.executer(AUJOURD_HUI);

        assertThat(bilan.cgExaminees()).isEqualTo(1);
        assertThat(bilan.proposes()).isEqualTo(1);
        assertThat(bilan.relancesJ15()).isZero();
        assertThat(bilan.relancesJ30()).isZero();
        assertThat(bilan.erreurs()).isZero();
        verify(acceptations).saveAndFlush(any(AcceptationCg.class));
        verify(envoi).envoyerProposition(eq("client@exemple.fr"), eq("Camille"), eq("AE-2026-001"), anyString(),
                anyString(), any(byte[].class));
    }

    @Test
    void batchIdempotent_doublonIgnore() {
        Document cgAuto = cg(10L, "AUTO");
        when(documents.cgEnVigueur()).thenReturn(List.of(cgAuto));
        when(acceptations.contratsAProposer(10L, cgAuto.getDateCreation(), "AUTO")).thenReturn(List.of(1L));
        when(contrats.findById(1L)).thenReturn(Optional.empty());
        when(acceptations.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("doublon"));

        PropositionCgService.Bilan bilan = service.executer(AUJOURD_HUI);

        assertThat(bilan.proposes()).isZero();
        assertThat(bilan.erreurs()).isZero();
        verify(envoi, never()).envoyerProposition(anyString(), anyString(), anyString(), anyString(), anyString(),
                any(byte[].class));
    }

    @Test
    void batchRelanceJ15() {
        when(documents.cgEnVigueur()).thenReturn(List.of());
        AcceptationCg a = acceptation(5L, 1L, 10L, "PROPOSE");
        Instant limiteJ15 = AUJOURD_HUI.minusDays(15).atStartOfDay(java.time.ZoneId.of("Europe/Paris")).toInstant();
        when(acceptations.aRelancerJ15(limiteJ15)).thenReturn(List.of(5L));
        when(acceptations.aRelancerJ30(any())).thenReturn(List.of());
        when(acceptations.findById(5L)).thenReturn(Optional.of(a));
        Contrat contrat = contrat(1L, "AE-2026-001");
        when(contrats.findById(1L)).thenReturn(Optional.of(contrat));
        Document cg = cg(10L, "AUTO");
        when(documents.findById(10L)).thenReturn(Optional.of(cg));
        when(documentsGeneres.telecharger(10L)).thenReturn(new Fichier("cg-auto-v1.pdf", "pdf", new byte[]{1}));

        PropositionCgService.Bilan bilan = service.executer(AUJOURD_HUI);

        assertThat(bilan.relancesJ15()).isEqualTo(1);
        assertThat(bilan.relancesJ30()).isZero();
        verify(envoi).envoyerRelance(eq("client@exemple.fr"), eq("Camille"), eq("AE-2026-001"), anyString(),
                anyString(), any(byte[].class));
    }

    @Test
    void batchNeProposePasUnContratSigneApresLaCg() {
        // Contrats signés APRÈS la date de publication de la CG : contratsAProposer renvoie liste vide.
        Document cgAuto = cg(10L, "AUTO");
        when(documents.cgEnVigueur()).thenReturn(List.of(cgAuto));
        when(acceptations.contratsAProposer(10L, cgAuto.getDateCreation(), "AUTO")).thenReturn(List.of());
        when(acceptations.aRelancerJ15(any())).thenReturn(List.of());
        when(acceptations.aRelancerJ30(any())).thenReturn(List.of());

        PropositionCgService.Bilan bilan = service.executer(AUJOURD_HUI);

        assertThat(bilan.proposes()).isZero();
        verify(envoi, never()).envoyerProposition(anyString(), anyString(), anyString(), anyString(), anyString(),
                any(byte[].class));
    }

    @Test
    void batchNombreErreursCumulees() {
        Document cgAuto = cg(10L, "AUTO");
        when(documents.cgEnVigueur()).thenReturn(List.of(cgAuto));
        when(acceptations.contratsAProposer(10L, cgAuto.getDateCreation(), "AUTO")).thenReturn(List.of(1L, 2L));
        when(contrats.findById(1L)).thenReturn(Optional.of(contrat(1L, "AE-001")));
        when(contrats.findById(2L)).thenReturn(Optional.of(contrat(2L, "AE-002")));
        when(documentsGeneres.telecharger(10L)).thenThrow(new RuntimeException("erreur stockage"));

        PropositionCgService.Bilan bilan = service.executer(AUJOURD_HUI);

        assertThat(bilan.erreurs()).isEqualTo(2);
        assertThat(bilan.proposes()).isZero();
    }

    // ------------------------------------------------- accepter ------------------------------------------------

    @Test
    void accepterRegenereLesConditionsParticulieres() {
        Contrat contrat = contrat(1L, "AE-2026-001");
        when(contrats.parNumero("AE-2026-001")).thenReturn(Optional.of(contrat));
        AcceptationCg a = acceptation(5L, 1L, 10L, "PROPOSE");
        when(acceptations.findByContratIdAndEtat(1L, "PROPOSE")).thenReturn(Optional.of(a));
        RegenerationResponse regen = new RegenerationResponse(99L, 2, MAINTENANT, true, true);
        when(regeneration.regenerer(1L, MotifRegeneration.CONDITIONS_GENERALES)).thenReturn(regen);
        when(acceptations.findById(5L)).thenReturn(Optional.of(a));
        Document cg = cg(10L, "AUTO");
        cg.setStocke(true);
        when(documents.findById(10L)).thenReturn(Optional.of(cg));
        when(documentsGeneres.telecharger(99L)).thenReturn(new Fichier("cp-v2.pdf", "pdf", new byte[]{2}));
        when(documentsGeneres.telecharger(10L)).thenReturn(new Fichier("cg-auto-v1.pdf", "pdf", new byte[]{1}));

        RegenerationResponse resultat = service.accepter("AE-2026-001");

        assertThat(resultat).isEqualTo(regen);
        assertThat(a.getEtat()).isEqualTo("ACCEPTE");
        assertThat(a.getDateAcceptation()).isEqualTo(MAINTENANT);
        verify(envoi).envoyerAcceptation(eq("client@exemple.fr"), eq("Camille"), eq("AE-2026-001"),
                anyString(), any(byte[].class), anyString(), any(byte[].class));
    }

    @Test
    void accepterSansPropositionLeveLException() {
        Contrat contrat = contrat(1L, "AE-2026-001");
        when(contrats.parNumero("AE-2026-001")).thenReturn(Optional.of(contrat));
        when(acceptations.findByContratIdAndEtat(1L, "PROPOSE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.accepter("AE-2026-001"))
                .isInstanceOf(PropositionCgIntrouvableException.class);
    }

    @Test
    void accepterAvecContratInconnuLeveLException() {
        when(contrats.parNumero("INCONNU")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.accepter("INCONNU"))
                .isInstanceOf(ContratInconnuException.class);
    }

    @Test
    void accepterEchecdGenerationIncrementeLeCompteur() {
        Contrat contrat = contrat(1L, "AE-2026-001");
        when(contrats.parNumero("AE-2026-001")).thenReturn(Optional.of(contrat));
        AcceptationCg a = acceptation(5L, 1L, 10L, "PROPOSE");
        when(acceptations.findByContratIdAndEtat(1L, "PROPOSE")).thenReturn(Optional.of(a));
        when(regeneration.regenerer(1L, MotifRegeneration.CONDITIONS_GENERALES))
                .thenThrow(new RuntimeException("génération échouée"));
        when(acceptations.findById(5L)).thenReturn(Optional.of(a));

        assertThatThrownBy(() -> service.accepter("AE-2026-001"))
                .isInstanceOf(RuntimeException.class);

        assertThat(a.getNombreEchecs()).isEqualTo(1);
        assertThat(a.getEtat()).isEqualTo("PROPOSE");
        verify(envoi, never()).alerterSupport(anyString());
    }

    @Test
    void accepterEchecDefinitifAuSeuil() {
        Contrat contrat = contrat(1L, "AE-2026-001");
        when(contrats.parNumero("AE-2026-001")).thenReturn(Optional.of(contrat));
        AcceptationCg a = acceptation(5L, 1L, 10L, "PROPOSE");
        a.setNombreEchecs(4);
        when(acceptations.findByContratIdAndEtat(1L, "PROPOSE")).thenReturn(Optional.of(a));
        when(regeneration.regenerer(1L, MotifRegeneration.CONDITIONS_GENERALES))
                .thenThrow(new RuntimeException("5e échec"));
        when(acceptations.findById(5L)).thenReturn(Optional.of(a));

        assertThatThrownBy(() -> service.accepter("AE-2026-001"))
                .isInstanceOf(RuntimeException.class);

        assertThat(a.getNombreEchecs()).isEqualTo(5);
        assertThat(a.getEtat()).isEqualTo("ECHEC_DEFINITIF");
        verify(envoi).alerterSupport("AE-2026-001");
    }

    @Test
    void accepterEmailEchoueSansBlockerLeClient() {
        Contrat contrat = contrat(1L, "AE-2026-001");
        when(contrats.parNumero("AE-2026-001")).thenReturn(Optional.of(contrat));
        AcceptationCg a = acceptation(5L, 1L, 10L, "PROPOSE");
        when(acceptations.findByContratIdAndEtat(1L, "PROPOSE")).thenReturn(Optional.of(a));
        RegenerationResponse regen = new RegenerationResponse(99L, 2, MAINTENANT, true, true);
        when(regeneration.regenerer(1L, MotifRegeneration.CONDITIONS_GENERALES)).thenReturn(regen);
        when(acceptations.findById(5L)).thenReturn(Optional.of(a));
        Document cg = cg(10L, "AUTO");
        cg.setStocke(true);
        when(documents.findById(10L)).thenReturn(Optional.of(cg));
        when(documentsGeneres.telecharger(99L)).thenReturn(new Fichier("cp-v2.pdf", "pdf", new byte[]{2}));
        when(documentsGeneres.telecharger(10L)).thenReturn(new Fichier("cg-auto-v1.pdf", "pdf", new byte[]{1}));
        doThrow(new RuntimeException("SMTP down")).when(envoi)
                .envoyerAcceptation(anyString(), anyString(), anyString(), anyString(), any(), anyString(), any());

        RegenerationResponse resultat = service.accepter("AE-2026-001");

        assertThat(resultat).isEqualTo(regen);
        assertThat(a.getEtat()).isEqualTo("ACCEPTE");
    }
}
