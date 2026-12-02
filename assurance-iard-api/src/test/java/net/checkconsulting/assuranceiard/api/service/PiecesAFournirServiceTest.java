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
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.checkconsulting.assuranceiard.api.config.PiecesProperties;
import net.checkconsulting.assuranceiard.api.dto.DocumentResponse;
import net.checkconsulting.assuranceiard.api.dto.PieceAFournirResponse;
import net.checkconsulting.assuranceiard.api.exception.DocumentInconnuException;
import net.checkconsulting.assuranceiard.api.exception.InformationRefuseeException;
import net.checkconsulting.assuranceiard.api.exception.JustificatifDisponibleException;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.model.Justificatif;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DossierSouscriptionRepository;
import net.checkconsulting.assuranceiard.api.repository.HistoriqueStatutContratRepository;
import net.checkconsulting.assuranceiard.api.repository.JustificatifRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

/** Correctif US-17 : pièces attendues jamais déposées, affichées et déposées depuis « Mes documents ». */
class PiecesAFournirServiceTest {

    private static final String JETON = "Bearer jeton";
    private static final UUID REFERENCE = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");
    private static final byte[] PDF = "%PDF-1.4 domicile".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

    private final SessionService sessions = mock(SessionService.class);
    private final ContratRepository contrats = mock(ContratRepository.class);
    private final DossierSouscriptionRepository dossiers = mock(DossierSouscriptionRepository.class);
    private final JustificatifRepository justificatifs = mock(JustificatifRepository.class);
    private final StockageJustificatifs stockage = mock(StockageJustificatifs.class);
    private final PiecesManquantes piecesManquantes = new PiecesManquantes(
            justificatifs, mock(PiecesProperties.class), mock(DonneesContratRepository.class));
    private final PiecesAFournirService service = new PiecesAFournirService(sessions, contrats, dossiers,
            justificatifs, stockage, piecesManquantes, mock(PiecesProperties.class),
            mock(DonneesContratRepository.class),
            mock(HistoriqueStatutContratRepository.class),
            Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneId.of("Europe/Paris")));

    private final Compte client = new Compte();
    private final DossierSouscription dossier = new DossierSouscription();
    private final Contrat contrat = new Contrat();

    @BeforeEach
    void preparer() {
        dossier.setCompte(client);
        dossier.setReferenceDevis(REFERENCE);
        contrat.setDossier(dossier);
        contrat.setNumero("AE-RECETTE-US17-J3");
        contrat.setStatut("ACTIF");
        when(sessions.compteConnecte(JETON)).thenReturn(client);
        when(dossiers.findByCompteAndReferenceDevis(client, REFERENCE)).thenReturn(Optional.of(dossier));
        when(contrats.findByDossier(dossier)).thenReturn(Optional.of(contrat));
        when(contrats.findByDossierCompteOrderByDateCreationDesc(client)).thenReturn(List.of(contrat));
        when(justificatifs.saveAndFlush(any())).thenAnswer(appel -> {
            Justificatif justificatif = appel.getArgument(0);
            justificatif.setId(12L);
            return justificatif;
        });
        when(justificatifs.save(any())).thenAnswer(appel -> appel.getArgument(0));
    }

    private static Justificatif depose(String categorie, String statut) {
        Justificatif justificatif = new Justificatif();
        justificatif.setCategorie(categorie);
        justificatif.setStatut(statut);
        return justificatif;
    }

    private static MockMultipartFile fichier(String nom, byte[] contenu) {
        return new MockMultipartFile("fichier", nom, null, contenu);
    }

    @Test
    void listeLesPiecesJamaisDeposeesMaisPasLesPiecesPerdues() {
        when(justificatifs.findByDossier(dossier))
                .thenReturn(List.of(depose("identite", Justificatif.FICHIER_PERDU)));

        assertThat(service.lister(JETON))
                .containsExactly(new PieceAFournirResponse(REFERENCE, "AE-RECETTE-US17-J3", "domicile"));
    }

    @Test
    void unContratTermineOuCompletNaRienAFournir() {
        Contrat resilie = new Contrat();
        resilie.setDossier(dossier);
        resilie.setStatut("RESILIE");
        when(contrats.findByDossierCompteOrderByDateCreationDesc(client)).thenReturn(List.of(contrat, resilie));
        when(justificatifs.findByDossier(dossier)).thenReturn(List.of(
                depose("identite", Justificatif.DISPONIBLE), depose("domicile", Justificatif.DISPONIBLE)));

        assertThat(service.lister(JETON)).isEmpty();
        assertThat(piecesManquantes.jamaisDeposees(new Contrat())).as("contrat auto, sans dossier").isEmpty();
    }

    @Test
    void deposeUnePieceJamaisDeposeeEnBaseEtLaRendDisponible() {
        when(justificatifs.findByDossier(dossier)).thenReturn(List.of(depose("identite", Justificatif.DISPONIBLE)));

        DocumentResponse reponse = service.deposer(JETON, REFERENCE, "domicile", fichier("facture.pdf", PDF));

        ArgumentCaptor<Justificatif> cree = ArgumentCaptor.forClass(Justificatif.class);
        verify(justificatifs).saveAndFlush(cree.capture());
        assertThat(cree.getValue().getDossier()).isSameAs(dossier);
        assertThat(cree.getValue().getCategorie()).isEqualTo("domicile");
        assertThat(cree.getValue().getTypeDocument()).isEqualTo(PiecesAFournirService.TYPE_DEPOT_ESPACE_CLIENT);
        assertThat(cree.getValue().getTypeFichier()).isEqualTo("pdf");
        assertThat(cree.getValue().getTaille()).isEqualTo(PDF.length);
        verify(stockage).stocker(cree.getValue(), PDF);
        assertThat(reponse.id()).isEqualTo(12L);
        assertThat(reponse.categorie()).isEqualTo("domicile");
        assertThat(reponse.nomFichier()).isEqualTo("facture.pdf");
    }

    @Test
    void refuseUnFormatNonAccepteCommeIa241() {
        when(justificatifs.findByDossier(dossier)).thenReturn(List.of());

        assertThatThrownBy(() -> service.deposer(JETON, REFERENCE, "domicile",
                fichier("facture.txt", "texte".getBytes(java.nio.charset.StandardCharsets.US_ASCII))))
                .isInstanceOf(InformationRefuseeException.class)
                .hasMessageContaining("PDF, JPG ou PNG de 5 Mo maximum");
        verify(justificatifs, never()).saveAndFlush(any());
    }

    @Test
    void refuseUnFichierDePlusDe5Mo() {
        when(justificatifs.findByDossier(dossier)).thenReturn(List.of());

        assertThatThrownBy(() -> service.deposer(JETON, REFERENCE, "domicile",
                fichier("gros.pdf", new byte[5 * 1024 * 1024 + 1])))
                .isInstanceOf(InformationRefuseeException.class)
                .hasMessageContaining("5 Mo");
    }

    @Test
    void unePieceDejaDeposeeOuPerdueNeSeDeposePasIci() {
        when(justificatifs.findByDossier(dossier)).thenReturn(List.of(depose("domicile", Justificatif.FICHIER_PERDU)));

        assertThatThrownBy(() -> service.deposer(JETON, REFERENCE, "domicile", fichier("facture.pdf", PDF)))
                .isInstanceOf(JustificatifDisponibleException.class);
        verify(stockage, never()).stocker(any(), any());
    }

    @Test
    void uneCategorieNonAttendueEstRefusee() {
        assertThatThrownBy(() -> service.deposer(JETON, REFERENCE, "rib", fichier("rib.pdf", PDF)))
                .isInstanceOf(InformationRefuseeException.class);
    }

    @Test
    void uneSouscriptionInconnueOuSansContratRepond404() {
        UUID autre = UUID.randomUUID();
        when(dossiers.findByCompteAndReferenceDevis(client, autre)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deposer(JETON, autre, "domicile", fichier("facture.pdf", PDF)))
                .isInstanceOf(DocumentInconnuException.class);

        when(contrats.findByDossier(dossier)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deposer(JETON, REFERENCE, "domicile", fichier("facture.pdf", PDF)))
                .isInstanceOf(DocumentInconnuException.class);
    }
}
