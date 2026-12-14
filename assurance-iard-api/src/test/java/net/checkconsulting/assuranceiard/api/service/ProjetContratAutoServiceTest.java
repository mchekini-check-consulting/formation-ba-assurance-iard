package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.config.DocumentsProperties;
import net.checkconsulting.assuranceiard.api.exception.AccesNonAutoriseException;
import net.checkconsulting.assuranceiard.api.exception.DevisInconnuException;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.service.document.ContenuDocument;
import net.checkconsulting.assuranceiard.api.service.document.GabaritPdf;
import net.checkconsulting.assuranceiard.api.service.document.ModeleConditionsParticulieresAuto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProjetContratAutoServiceTest {

    private static final Long DEVIS_AUTO_ID = 42L;
    private static final Long COMPTE_ID = 7L;
    private static final String JETON = "Bearer token";

    private final SessionService sessionService = mock(SessionService.class);
    private final ContratRepository contratsRepo = mock(ContratRepository.class);
    private final ModeleConditionsParticulieresAuto modeleCpAuto = mock(ModeleConditionsParticulieresAuto.class);
    private final GabaritPdf gabarit = mock(GabaritPdf.class);
    private final DocumentsProperties reglages = mock(DocumentsProperties.class);
    private final Clock horloge = Clock.fixed(Instant.parse("2026-12-14T10:00:00Z"), ZoneOffset.UTC);

    private final ProjetContratAutoService service = new ProjetContratAutoService(
            sessionService, contratsRepo, modeleCpAuto, gabarit, reglages, horloge);

    private Compte compte;
    private Contrat contrat;

    @BeforeEach
    void initialiser() {
        compte = new Compte();
        compte.setId(COMPTE_ID);

        contrat = new Contrat();
        contrat.setId(100L);
        contrat.setNumero("AE-2026-000042");
        contrat.setStatut("EN_ATTENTE_DE_SIGNATURE");
        contrat.setCompte(compte);
        contrat.setDevisAutoId(DEVIS_AUTO_ID);

        when(sessionService.compteConnecte(JETON)).thenReturn(compte);
        when(reglages.assureur()).thenReturn(new DocumentsProperties.Assureur(
                "Assur'Easy SA", "1 rue de la Paix, 75001 Paris", "RCS Paris 123 456 789",
                "Contrôlée par l'ACPR"));
        when(modeleCpAuto.rediger(any())).thenReturn(
                new ContenuDocument("Conditions particulières - Assurance auto", "AE-2026-000042", List.of()));
        when(gabarit.rendre(any(), any(), any())).thenReturn(new byte[]{1, 2, 3, 4});
    }

    @Test
    void genereLePdfPourUnContratEnAttenteDeSignature() {
        when(contratsRepo.findByDevisAutoId(DEVIS_AUTO_ID)).thenReturn(Optional.of(contrat));

        byte[] pdf = service.genererProjet(DEVIS_AUTO_ID, JETON);

        assertThat(pdf).isNotEmpty();
    }

    @Test
    void marqueLeContenuCommeProjet() {
        when(contratsRepo.findByDevisAutoId(DEVIS_AUTO_ID)).thenReturn(Optional.of(contrat));

        service.genererProjet(DEVIS_AUTO_ID, JETON);

        var captorContenu = org.mockito.ArgumentCaptor.forClass(ContenuDocument.class);
        verify(gabarit).rendre(captorContenu.capture(), any(), any());
        assertThat(captorContenu.getValue().projet()).isTrue();
    }

    @Test
    void ajouteLaSectionAssureurAuContenu() {
        when(contratsRepo.findByDevisAutoId(DEVIS_AUTO_ID)).thenReturn(Optional.of(contrat));

        service.genererProjet(DEVIS_AUTO_ID, JETON);

        var captorContenu = org.mockito.ArgumentCaptor.forClass(ContenuDocument.class);
        verify(gabarit).rendre(captorContenu.capture(), any(), any());
        assertThat(captorContenu.getValue().sections())
                .extracting(ContenuDocument.Section::titre)
                .contains("Votre assureur");
    }

    @Test
    void echoueSiLeContratEstIntrouvable() {
        when(contratsRepo.findByDevisAutoId(DEVIS_AUTO_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.genererProjet(DEVIS_AUTO_ID, JETON))
                .isInstanceOf(DevisInconnuException.class);
    }

    @Test
    void echoueSiLeContratAppartientAUnAutreCompte() {
        Compte autreCompte = new Compte();
        autreCompte.setId(999L);
        contrat.setCompte(autreCompte);
        when(contratsRepo.findByDevisAutoId(DEVIS_AUTO_ID)).thenReturn(Optional.of(contrat));

        assertThatThrownBy(() -> service.genererProjet(DEVIS_AUTO_ID, JETON))
                .isInstanceOf(AccesNonAutoriseException.class);
    }

    @Test
    void echoueSiLeContratNaPasDeCompte() {
        contrat.setCompte(null);
        when(contratsRepo.findByDevisAutoId(DEVIS_AUTO_ID)).thenReturn(Optional.of(contrat));

        assertThatThrownBy(() -> service.genererProjet(DEVIS_AUTO_ID, JETON))
                .isInstanceOf(AccesNonAutoriseException.class);
    }

    @Test
    void echoueSiLeContratNEstPasEnAttenteDeSignature() {
        contrat.setStatut("EN_ATTENTE_EFFET");
        when(contratsRepo.findByDevisAutoId(DEVIS_AUTO_ID)).thenReturn(Optional.of(contrat));

        assertThatThrownBy(() -> service.genererProjet(DEVIS_AUTO_ID, JETON))
                .isInstanceOf(AccesNonAutoriseException.class);
    }
}
