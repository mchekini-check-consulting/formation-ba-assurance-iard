package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
import java.util.UUID;
import net.checkconsulting.assuranceiard.api.config.DocumentsProperties;
import net.checkconsulting.assuranceiard.api.exception.AccesNonAutoriseException;
import net.checkconsulting.assuranceiard.api.exception.DevisInconnuException;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DossierSouscriptionRepository;
import net.checkconsulting.assuranceiard.api.service.document.ContenuDocument;
import net.checkconsulting.assuranceiard.api.service.document.GabaritPdf;
import net.checkconsulting.assuranceiard.api.service.document.ModeleConditionsParticulieresHabitation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ProjetContratHabitationServiceTest {

    private static final UUID REFERENCE = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");
    private static final String JETON = "Bearer token";

    private final SessionService sessionService = mock(SessionService.class);
    private final DossierSouscriptionRepository dossierRepository = mock(DossierSouscriptionRepository.class);
    private final ContratRepository contratsRepo = mock(ContratRepository.class);
    private final ModeleConditionsParticulieresHabitation modeleCp = mock(ModeleConditionsParticulieresHabitation.class);
    private final GabaritPdf gabarit = mock(GabaritPdf.class);
    private final DocumentsProperties reglages = mock(DocumentsProperties.class);
    private final Clock horloge = Clock.fixed(Instant.parse("2026-12-14T10:00:00Z"), ZoneOffset.UTC);

    private final ProjetContratHabitationService service = new ProjetContratHabitationService(
            sessionService, dossierRepository, contratsRepo, modeleCp, gabarit, reglages, horloge);

    private Compte compte;
    private DossierSouscription dossier;
    private Contrat contrat;

    @BeforeEach
    void initialiser() {
        compte = new Compte();
        compte.setId(7L);
        dossier = new DossierSouscription();

        contrat = new Contrat();
        contrat.setId(100L);
        contrat.setNumero("AE-2026-000023");
        contrat.setStatut("EN_ATTENTE_DE_SIGNATURE");
        contrat.setCompte(compte);

        when(sessionService.compteConnecte(JETON)).thenReturn(compte);
        when(dossierRepository.findByCompteAndReferenceDevis(compte, REFERENCE)).thenReturn(Optional.of(dossier));
        when(reglages.assureur()).thenReturn(new DocumentsProperties.Assureur(
                "Assur'Easy SA", "1 rue de la Paix, 75001 Paris", "RCS Paris 123 456 789",
                "Contrôlée par l'ACPR"));
        when(modeleCp.rediger(any())).thenReturn(
                new ContenuDocument("Conditions particulières - Assurance habitation", "AE-2026-000023", List.of()));
        when(gabarit.rendre(any(), any(), any())).thenReturn(new byte[]{1, 2, 3, 4});
    }

    @Test
    void genereLePdfPourUnContratEnAttenteDeSignature() {
        when(contratsRepo.findByDossier(dossier)).thenReturn(Optional.of(contrat));

        byte[] pdf = service.genererProjet(REFERENCE, JETON);

        assertThat(pdf).containsExactly(1, 2, 3, 4);
    }

    @Test
    void redigeLesConditionsParticulieresHabitationDuContrat() {
        when(contratsRepo.findByDossier(dossier)).thenReturn(Optional.of(contrat));

        service.genererProjet(REFERENCE, JETON);

        ArgumentCaptor<Document> document = ArgumentCaptor.forClass(Document.class);
        verify(modeleCp).rediger(document.capture());
        assertThat(document.getValue().getContratId()).isEqualTo(100L);
        assertThat(document.getValue().getType()).isEqualTo("CONDITIONS_PARTICULIERES");
        assertThat(document.getValue().getVersion()).isEqualTo(1);
    }

    @Test
    void marqueLeContenuCommeProjetAvecLaSectionAssureur() {
        when(contratsRepo.findByDossier(dossier)).thenReturn(Optional.of(contrat));

        service.genererProjet(REFERENCE, JETON);

        ArgumentCaptor<ContenuDocument> contenu = ArgumentCaptor.forClass(ContenuDocument.class);
        ArgumentCaptor<GabaritPdf.Pied> pied = ArgumentCaptor.forClass(GabaritPdf.Pied.class);
        verify(gabarit).rendre(contenu.capture(), pied.capture(), any());
        assertThat(contenu.getValue().projet()).isTrue();
        assertThat(contenu.getValue().sections()).extracting(ContenuDocument.Section::titre)
                .contains("Votre assureur");
        assertThat(pied.getValue().numero()).isEqualTo("AE-2026-000023");
        assertThat(pied.getValue().version()).isEqualTo(1);
        assertThat(pied.getValue().dateGeneration()).isEqualTo(LocalDate.of(2026, 12, 14));
    }

    @Test
    void echoueSiLeDevisNAppartientPasAuCompteConnecte() {
        when(dossierRepository.findByCompteAndReferenceDevis(compte, REFERENCE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.genererProjet(REFERENCE, JETON))
                .isInstanceOf(DevisInconnuException.class);
        verify(gabarit, never()).rendre(any(), any(), any());
    }

    @Test
    void echoueSiLeContratEstIntrouvable() {
        when(contratsRepo.findByDossier(dossier)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.genererProjet(REFERENCE, JETON))
                .isInstanceOf(DevisInconnuException.class);
    }

    @Test
    void echoueSiLeContratNEstPlusEnAttenteDeSignature() {
        contrat.setStatut("EN_ATTENTE_EFFET");
        when(contratsRepo.findByDossier(dossier)).thenReturn(Optional.of(contrat));

        assertThatThrownBy(() -> service.genererProjet(REFERENCE, JETON))
                .isInstanceOf(AccesNonAutoriseException.class);
        verify(gabarit, never()).rendre(any(), any(), any());
    }
}
