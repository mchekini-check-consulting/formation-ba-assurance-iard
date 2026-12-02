package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.checkconsulting.assuranceiard.api.dto.DocumentResponse;
import net.checkconsulting.assuranceiard.api.exception.DocumentAltereException;
import net.checkconsulting.assuranceiard.api.exception.DocumentInconnuException;
import net.checkconsulting.assuranceiard.api.exception.InformationRefuseeException;
import net.checkconsulting.assuranceiard.api.exception.JustificatifDisponibleException;
import net.checkconsulting.assuranceiard.api.exception.JustificatifPerduException;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.model.Justificatif;
import net.checkconsulting.assuranceiard.api.repository.JustificatifRepository;
import net.checkconsulting.assuranceiard.api.service.sinistre.PiecesJointesSinistreService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {

    private static final UUID REFERENCE = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");
    private static final byte[] CONTENU = {1, 2, 3};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    @Mock
    private SessionService sessionService;

    @Mock
    private JustificatifRepository justificatifRepository;

    @Mock
    private StockageJustificatifs stockage;

    @InjectMocks
    private DocumentService service;

    private Compte compte;
    private Justificatif justificatif;

    @BeforeEach
    void preparer() {
        compte = new Compte();
        DossierSouscription dossier = new DossierSouscription();
        dossier.setCompte(compte);
        dossier.setReferenceDevis(REFERENCE);
        justificatif = new Justificatif();
        justificatif.setId(5L);
        justificatif.setDossier(dossier);
        justificatif.setCategorie("identite");
        justificatif.setTypeDocument("passeport");
        justificatif.setNomFichier("passeport.pdf");
        justificatif.setTypeFichier("pdf");
        justificatif.setTaille(3);
        justificatif.setCleStockage("base:justificatif_contenu/5");
        justificatif.setEmpreinte(PiecesJointesSinistreService.empreinte(CONTENU));
    }

    @Test
    void ac1ListeLesDocumentsDuClientConnecteAvecLeurStatut() {
        when(sessionService.compteConnecte("Bearer jeton")).thenReturn(compte);
        when(justificatifRepository.findByDossierCompteOrderByIdDesc(compte)).thenReturn(List.of(justificatif));

        assertThat(service.lister("Bearer jeton")).containsExactly(new DocumentResponse(
                5L, REFERENCE, "identite", "passeport", "passeport.pdf", "pdf", 3, Justificatif.DISPONIBLE, null));
    }

    @Test
    void ouvreLeContenuDuDocumentApresVerificationDeSonEmpreinte() {
        when(justificatifRepository.findById(5L)).thenReturn(Optional.of(justificatif));
        when(stockage.lire(justificatif)).thenReturn(Optional.of(CONTENU));

        DocumentService.Fichier fichier = service.ouvrir(5L);

        assertThat(fichier.nom()).isEqualTo("passeport.pdf");
        assertThat(fichier.type()).isEqualTo("pdf");
        assertThat(fichier.contenu()).containsExactly(1, 2, 3);
    }

    @Test
    void unDocumentAltereNEstJamaisEnvoye() {
        when(justificatifRepository.findById(5L)).thenReturn(Optional.of(justificatif));
        when(stockage.lire(justificatif)).thenReturn(Optional.of(new byte[] {9}));

        assertThatThrownBy(() -> service.ouvrir(5L)).isInstanceOf(DocumentAltereException.class);
    }

    @Test
    void unDocumentInconnuEstIntrouvable() {
        when(justificatifRepository.findById(6L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.ouvrir(6L)).isInstanceOf(DocumentInconnuException.class);
    }

    @Test
    void ia241UnDocumentPerduOuSansContenuAfficheLeMessageAuClient() {
        when(justificatifRepository.findById(5L)).thenReturn(Optional.of(justificatif));
        when(stockage.lire(justificatif)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.ouvrir(5L))
                .isInstanceOf(JustificatifPerduException.class)
                .hasMessage("Ce document n'est plus disponible. Merci de le déposer à nouveau.");

        justificatif.setStatut(Justificatif.FICHIER_PERDU);
        assertThatThrownBy(() -> service.ouvrir(5L)).isInstanceOf(JustificatifPerduException.class);
    }

    @Test
    void ia241UnJustificatifPerduSeDeposeANouveauEtRedevientDisponible() {
        justificatif.setStatut(Justificatif.FICHIER_PERDU);
        when(justificatifRepository.findById(5L)).thenReturn(Optional.of(justificatif));
        when(justificatifRepository.save(justificatif)).thenReturn(justificatif);
        doAnswer(appel -> {
            justificatif.setStatut(Justificatif.DISPONIBLE);
            return null;
        }).when(stockage).stocker(justificatif, PNG);

        DocumentResponse reponse = service.redeposer(5L, new MockMultipartFile("fichier", "carte.png", null, PNG));

        verify(stockage).stocker(justificatif, PNG);
        assertThat(reponse.statut()).isEqualTo(Justificatif.DISPONIBLE);
        assertThat(reponse.nomFichier()).isEqualTo("carte.png");
        assertThat(reponse.typeFichier()).isEqualTo("png");
        assertThat(reponse.taille()).isEqualTo(PNG.length);
        assertThat(reponse.typeDocument()).isEqualTo("passeport");
    }

    @Test
    void ia241SeulUnJustificatifPerduSeDeposeANouveau() {
        when(justificatifRepository.findById(5L)).thenReturn(Optional.of(justificatif));
        MockMultipartFile fichier = new MockMultipartFile("fichier", "carte.png", null, PNG);

        assertThatThrownBy(() -> service.redeposer(5L, fichier)).isInstanceOf(JustificatifDisponibleException.class);
        when(justificatifRepository.findById(6L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.redeposer(6L, fichier)).isInstanceOf(DocumentInconnuException.class);
        verify(stockage, never()).stocker(any(), any());
    }

    @Test
    void ia241UnFichierRefuseLaisseLeJustificatifPerdu() {
        justificatif.setStatut(Justificatif.FICHIER_PERDU);
        when(justificatifRepository.findById(5L)).thenReturn(Optional.of(justificatif));

        assertThatThrownBy(() -> service.redeposer(5L, new MockMultipartFile("fichier", "faux.pdf", null, CONTENU)))
                .isInstanceOfSatisfying(InformationRefuseeException.class, erreur ->
                        assertThat(erreur.getChamp()).isEqualTo(DocumentService.CHAMP_FICHIER));
        assertThat(justificatif.getStatut()).isEqualTo(Justificatif.FICHIER_PERDU);
        verify(stockage, never()).stocker(any(), any());
    }
}
