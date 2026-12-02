package net.checkconsulting.assuranceiard.api.resource;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import net.checkconsulting.assuranceiard.api.exception.AccesNonAutoriseException;
import net.checkconsulting.assuranceiard.api.exception.GestionErreurs;
import net.checkconsulting.assuranceiard.api.exception.SessionInvalideException;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Profil;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.securite.ControleAccesAspect;
import net.checkconsulting.assuranceiard.api.securite.ControleAccesService;
import net.checkconsulting.assuranceiard.api.securite.JournalAccesRefuses;
import net.checkconsulting.assuranceiard.api.service.PropositionCgService;
import net.checkconsulting.assuranceiard.api.service.SessionService;
import net.checkconsulting.assuranceiard.api.service.impaye.EtapesImpaye;
import net.checkconsulting.assuranceiard.api.service.impaye.TraitementImpayes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * US-67 : contrôle d'accès du batch de proposition CG (back-office uniquement).
 * Le contexte est construit manuellement pour contourner la contrainte @ConditionalOnProperty du
 * contrôleur dans @WebMvcTest et activer AOP explicitement.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = BatchRecetteResourceTest.TestConfig.class)
class BatchRecetteResourceTest {

    @Configuration
    @EnableAspectJAutoProxy(proxyTargetClass = true)
    static class TestConfig {
        @Bean PropositionCgService propositionCgService() { return mock(PropositionCgService.class); }
        @Bean TraitementImpayes traitementImpayes()       { return mock(TraitementImpayes.class); }
        @Bean EtapesImpaye etapesImpaye()                 { return mock(EtapesImpaye.class); }
        @Bean ContratRepository contratRepository()       { return mock(ContratRepository.class); }
        @Bean SessionService sessionService()             { return mock(SessionService.class); }
        @Bean ControleAccesService controleAccesService() { return mock(ControleAccesService.class); }
        @Bean JournalAccesRefuses journal()               { return mock(JournalAccesRefuses.class); }

        @Bean ControleAccesAspect aspect(SessionService s, ControleAccesService c) {
            return new ControleAccesAspect(s, c);
        }
        @Bean GestionErreurs gestionErreurs() { return new GestionErreurs(); }
        @Bean BatchRecetteResource batchRecetteResource(PropositionCgService svc, TraitementImpayes ti,
                EtapesImpaye ei, ContratRepository cr) {
            return new BatchRecetteResource(svc, ti, ei, cr);
        }
    }

    @Autowired private BatchRecetteResource batchRecetteResource;
    @Autowired private PropositionCgService propositionCgService;
    @Autowired private SessionService sessionService;
    @Autowired private ControleAccesService controleAccesService;

    private MockMvc mockMvc;

    @BeforeEach
    void setup() {
        reset(sessionService, controleAccesService, propositionCgService);
        mockMvc = MockMvcBuilders.standaloneSetup(batchRecetteResource)
                .setControllerAdvice(new GestionErreurs())
                .build();
    }

    private static Compte compte(Profil profil) {
        Compte c = new Compte();
        c.setId(1L);
        c.setProfil(profil);
        return c;
    }

    @Test
    void sansJetonRepond401() throws Exception {
        when(sessionService.compteConnecte(null)).thenThrow(new SessionInvalideException());

        mockMvc.perform(post("/admin/batch/proposition-cg/executer").param("date", "2026-12-01"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void avecJetonAssureRepond403() throws Exception {
        when(sessionService.compteConnecte("Bearer token-assure")).thenReturn(compte(Profil.ASSURE));
        doThrow(new AccesNonAutoriseException()).when(controleAccesService).verifier(any(), any(), any(), any());

        mockMvc.perform(post("/admin/batch/proposition-cg/executer").param("date", "2026-12-01")
                .header(HttpHeaders.AUTHORIZATION, "Bearer token-assure"))
                .andExpect(status().isForbidden());
    }

    @Test
    void avecJetonAdminRepond200() throws Exception {
        when(sessionService.compteConnecte("Bearer token-admin")).thenReturn(compte(Profil.ADMINISTRATEUR));
        when(propositionCgService.executer(LocalDate.of(2026, 12, 1)))
                .thenReturn(new PropositionCgService.Bilan(2, 10, 0, 0, 0));

        mockMvc.perform(post("/admin/batch/proposition-cg/executer").param("date", "2026-12-01")
                .header(HttpHeaders.AUTHORIZATION, "Bearer token-admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proposes").value(10))
                .andExpect(jsonPath("$.cgExaminees").value(2));
    }
}
