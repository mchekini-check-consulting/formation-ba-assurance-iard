package net.checkconsulting.assuranceiard.api.resource;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import net.checkconsulting.assuranceiard.api.dto.MonCompteRequest;
import net.checkconsulting.assuranceiard.api.dto.MonCompteResponse;
import net.checkconsulting.assuranceiard.api.exception.GestionErreurs;
import net.checkconsulting.assuranceiard.api.service.MonCompteService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(MonCompteResource.class)
@Import(GestionErreurs.class)
class MonCompteResourceTest {

    private static final String JETON = "Bearer jeton";
    private static final MonCompteResponse CAMILLE = new MonCompteResponse("camille@exemple.fr",
            LocalDate.of(1988, 4, 12), "madame", "Camille", "Durand", "0612345670", "8 allée des Tests", "33000",
            "Bordeaux");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MonCompteService service;

    /** Un corps valide, dont un champ est remplacé. */
    private static String corps(String champ, String valeur) {
        Map<String, String> champs = new LinkedHashMap<>();
        champs.put("civilite", "madame");
        champs.put("prenom", "Camille");
        champs.put("nom", "Durand");
        champs.put("telephone", "0612345670");
        champs.put("adresse", "8 allée des Tests");
        champs.put("codePostal", "33000");
        champs.put("ville", "Bordeaux");
        champs.put(champ, valeur);
        return champs.entrySet().stream()
                .map(entree -> "\"" + entree.getKey() + "\":"
                        + (entree.getValue() == null ? "null" : "\"" + entree.getValue() + "\""))
                .collect(Collectors.joining(",", "{", "}"));
    }

    private ResultActions enregistrer(String corps) throws Exception {
        return mockMvc.perform(put("/mon-compte")
                .header(HttpHeaders.AUTHORIZATION, JETON)
                .contentType(MediaType.APPLICATION_JSON)
                .content(corps));
    }

    @Test
    void ac1RenvoieLesInformationsDuClientConnecte() throws Exception {
        when(service.lire(JETON)).thenReturn(CAMILLE);

        mockMvc.perform(get("/mon-compte").header(HttpHeaders.AUTHORIZATION, JETON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("camille@exemple.fr"))
                .andExpect(jsonPath("$.dateNaissance").value("1988-04-12"))
                .andExpect(jsonPath("$.codePostal").value("33000"));
    }

    @Test
    void ac2EtAc3AccepteLeTelephoneAvecDesEspacesEtLeTransmetSans() throws Exception {
        MonCompteRequest attendue = new MonCompteRequest("madame", "Camille", "Durand", "0612345670",
                "8 allée des Tests", "33000", "Bordeaux");
        when(service.modifier(JETON, attendue)).thenReturn(CAMILLE);

        enregistrer(corps("telephone", " 06 12 34 56 70 ")).andExpect(status().isOk())
                .andExpect(jsonPath("$.prenom").value("Camille"));

        verify(service).modifier(JETON, attendue);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
        "civilite, -", "civilite, docteur",
        "prenom, '   '", "prenom, -",
        "nom, ''",
        "telephone, -", "telephone, 061234567", "telephone, 1612345678", "telephone, +33612345678",
        "adresse, ''",
        "codePostal, 3300", "codePostal, 33A00", "codePostal, -",
        "ville, '  '"
    })
    void ac3UneInformationInvalideEstRefuseeEtRienNEstEnregistre(String champ, String valeur) throws Exception {
        enregistrer(corps(champ, valeur)).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }
}
