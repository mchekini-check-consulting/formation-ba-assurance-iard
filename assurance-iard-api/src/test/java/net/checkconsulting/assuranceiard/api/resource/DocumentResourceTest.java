package net.checkconsulting.assuranceiard.api.resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import net.checkconsulting.assuranceiard.api.dto.DocumentResponse;
import net.checkconsulting.assuranceiard.api.dto.PieceAFournirResponse;
import net.checkconsulting.assuranceiard.api.exception.DocumentInconnuException;
import net.checkconsulting.assuranceiard.api.exception.GestionErreurs;
import net.checkconsulting.assuranceiard.api.exception.JustificatifDisponibleException;
import net.checkconsulting.assuranceiard.api.exception.JustificatifPerduException;
import net.checkconsulting.assuranceiard.api.service.DocumentService;
import net.checkconsulting.assuranceiard.api.service.PiecesAFournirService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(DocumentResource.class)
@Import(GestionErreurs.class)
class DocumentResourceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DocumentService documentService;

    @MockitoBean
    private PiecesAFournirService piecesAFournir;

    @Test
    void listeMesDocuments() throws Exception {
        when(documentService.lister("Bearer jeton")).thenReturn(List.of(new DocumentResponse(
                5L, UUID.randomUUID(), "identite", "passeport", "passeport.pdf", "pdf", 3, "FICHIER_PERDU", null)));

        mockMvc.perform(get("/documents").header(HttpHeaders.AUTHORIZATION, "Bearer jeton"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5))
                .andExpect(jsonPath("$[0].nomFichier").value("passeport.pdf"))
                .andExpect(jsonPath("$[0].statut").value("FICHIER_PERDU"));
    }

    @Test
    void ouvreUnDocument() throws Exception {
        when(documentService.ouvrir(5L)).thenReturn(new DocumentService.Fichier("pièce.pdf", "pdf", new byte[] {1}));

        mockMvc.perform(get("/documents/5"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        org.hamcrest.Matchers.startsWith("inline;")))
                .andExpect(content().bytes(new byte[] {1}));
    }

    @Test
    void unDocumentIntrouvableRepond404() throws Exception {
        when(documentService.ouvrir(9L)).thenThrow(new DocumentInconnuException());

        mockMvc.perform(get("/documents/9")).andExpect(status().isNotFound());
    }

    @Test
    void ia241UnDocumentPerduRepond410AvecLeMessagePourLeClient() throws Exception {
        when(documentService.ouvrir(5L)).thenThrow(new JustificatifPerduException());

        mockMvc.perform(get("/documents/5"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.detail").value(JustificatifPerduException.MESSAGE));
    }

    @Test
    void ia241DeposeANouveauUnDocumentPerdu() throws Exception {
        when(documentService.redeposer(org.mockito.ArgumentMatchers.eq(5L), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new DocumentResponse(
                        5L, UUID.randomUUID(), "domicile", "quittance", "quittance.png", "png", 8, "DISPONIBLE", null));

        mockMvc.perform(multipart("/documents/5/fichier")
                        .file(new MockMultipartFile("fichier", "quittance.png", null, new byte[] {1})))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("DISPONIBLE"));
    }

    @Test
    void ia241UnDocumentDejaDisponibleRepond409() throws Exception {
        when(documentService.redeposer(org.mockito.ArgumentMatchers.eq(5L), org.mockito.ArgumentMatchers.any()))
                .thenThrow(new JustificatifDisponibleException());

        mockMvc.perform(multipart("/documents/5/fichier")
                        .file(new MockMultipartFile("fichier", "quittance.png", null, new byte[] {1})))
                .andExpect(status().isConflict());
    }

    @Test
    void correctifUs17ListeLesPiecesAFournir() throws Exception {
        UUID reference = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");
        when(piecesAFournir.lister("Bearer jeton"))
                .thenReturn(List.of(new PieceAFournirResponse(reference, "AE-RECETTE-US17-J3", "domicile")));

        mockMvc.perform(get("/documents/a-fournir").header(HttpHeaders.AUTHORIZATION, "Bearer jeton"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].referenceDevis").value(reference.toString()))
                .andExpect(jsonPath("$[0].numeroContrat").value("AE-RECETTE-US17-J3"))
                .andExpect(jsonPath("$[0].categorie").value("domicile"));
    }

    @Test
    void correctifUs17DeposeUnePieceJamaisDeposee() throws Exception {
        UUID reference = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");
        when(piecesAFournir.deposer(org.mockito.ArgumentMatchers.eq("Bearer jeton"),
                org.mockito.ArgumentMatchers.eq(reference), org.mockito.ArgumentMatchers.eq("domicile"),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(new DocumentResponse(
                        12L, reference, "domicile", "espace-client", "facture.pdf", "pdf", 8, "DISPONIBLE", null));

        mockMvc.perform(multipart("/documents/a-fournir/{reference}/domicile", reference)
                        .file(new MockMultipartFile("fichier", "facture.pdf", null, new byte[] {1}))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer jeton"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(12))
                .andExpect(jsonPath("$.statut").value("DISPONIBLE"));
    }

    @Test
    void correctifUs17UnePieceDejaDeposeeRepond409() throws Exception {
        UUID reference = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");
        when(piecesAFournir.deposer(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenThrow(new JustificatifDisponibleException());

        mockMvc.perform(multipart("/documents/a-fournir/{reference}/domicile", reference)
                        .file(new MockMultipartFile("fichier", "facture.pdf", null, new byte[] {1})))
                .andExpect(status().isConflict());
    }

    @Test
    void typeDuFichier() {
        assertThat(DocumentResource.typeMedia("pdf")).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(DocumentResource.typeMedia("png")).isEqualTo(MediaType.IMAGE_PNG);
        assertThat(DocumentResource.typeMedia("jpg")).isEqualTo(MediaType.IMAGE_JPEG);
        assertThat(DocumentResource.typeMedia("autre")).isEqualTo(MediaType.APPLICATION_OCTET_STREAM);
    }
}
