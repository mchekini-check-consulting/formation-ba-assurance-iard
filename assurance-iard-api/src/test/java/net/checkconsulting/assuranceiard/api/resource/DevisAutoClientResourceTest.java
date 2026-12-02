package net.checkconsulting.assuranceiard.api.resource;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import net.checkconsulting.assuranceiard.api.dto.DevisAutoDetailResponse;
import net.checkconsulting.assuranceiard.api.dto.DevisAutoResumeResponse;
import net.checkconsulting.assuranceiard.api.exception.DevisInconnuException;
import net.checkconsulting.assuranceiard.api.exception.GestionErreurs;
import net.checkconsulting.assuranceiard.api.model.SouscripteurAuto;
import net.checkconsulting.assuranceiard.api.service.DevisAutoClientService;
import net.checkconsulting.assuranceiard.api.service.DevisAutoPdfService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(DevisAutoClientResource.class)
@Import(GestionErreurs.class)
class DevisAutoClientResourceTest {

    private static final String JETON = "Bearer jeton";
    private static final String CHEMIN = "/devis/auto-enregistres";
    private static final DevisAutoDetailResponse DETAIL = new DevisAutoDetailResponse(42L, "DA-2026-000042",
            new DevisAutoDetailResponse.Vehicule("Peugeot", "208", null, "AB-123-CD"),
            new DevisAutoDetailResponse.Conducteur("Sophie Leroy", LocalDate.of(2009, 6, 15), new BigDecimal("0.80")),
            "Intermédiaire", List.of("Bris de glace."), List.of(), "400 € (selon votre formule)",
            new BigDecimal("39.90"), new BigDecimal("478.80"), Instant.parse("2026-11-27T10:00:00Z"),
            LocalDate.of(2026, 12, 27), false, false, null);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DevisAutoClientService service;

    @MockitoBean
    private DevisAutoPdfService pdf;

    @Test
    void listeLesDevisAutoDuClient() throws Exception {
        when(service.lister(JETON)).thenReturn(List.of(new DevisAutoResumeResponse(42L, "DA-2026-000042", "Peugeot",
                "208", "Intermédiaire", new BigDecimal("39.90"), LocalDate.of(2026, 12, 27),
                Instant.parse("2026-11-27T10:00:00Z"), false, false, null)));

        mockMvc.perform(get(CHEMIN).header(HttpHeaders.AUTHORIZATION, JETON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].marque").value("Peugeot"))
                .andExpect(jsonPath("$[0].prixMensuel").value(39.9))
                .andExpect(jsonPath("$[0].expire").value(false));
    }

    @Test
    void renvoieLeDetailSansDateDeNaissance() throws Exception {
        when(service.detail(JETON, 42L)).thenReturn(DETAIL);

        mockMvc.perform(get(CHEMIN + "/42").header(HttpHeaders.AUTHORIZATION, JETON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conducteur.nom").value("Sophie Leroy"))
                .andExpect(jsonPath("$.conducteur.dateNaissance").doesNotExist())
                .andExpect(jsonPath("$.franchise").value("400 € (selon votre formule)"));
    }

    @Test
    void unDevisInconnuOuQuiNEstPasAuClientRepond404() throws Exception {
        when(service.detail(JETON, 7L)).thenThrow(new DevisInconnuException());

        mockMvc.perform(get(CHEMIN + "/7").header(HttpHeaders.AUTHORIZATION, JETON))
                .andExpect(status().isNotFound());
    }

    @Test
    void telechargeLePdf() throws Exception {
        DevisAutoClientService.Dossier dossier = new DevisAutoClientService.Dossier(DETAIL, new SouscripteurAuto());
        when(service.dossier(JETON, 42L)).thenReturn(dossier);
        when(pdf.generer(dossier)).thenReturn("%PDF-1.7".getBytes());

        mockMvc.perform(get(CHEMIN + "/42/pdf").header(HttpHeaders.AUTHORIZATION, JETON))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        org.hamcrest.Matchers.containsString("devis-auto-assureasy.pdf")))
                .andExpect(content().bytes("%PDF-1.7".getBytes()));
    }

    @Test
    void lePdfDUnDevisQuiNEstPasAuClientRepond404() throws Exception {
        when(service.dossier(JETON, 7L)).thenThrow(new DevisInconnuException());

        mockMvc.perform(get(CHEMIN + "/7/pdf").header(HttpHeaders.AUTHORIZATION, JETON))
                .andExpect(status().isNotFound());
    }
}
