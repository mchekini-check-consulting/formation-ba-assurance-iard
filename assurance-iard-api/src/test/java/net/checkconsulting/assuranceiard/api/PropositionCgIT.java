package net.checkconsulting.assuranceiard.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import net.checkconsulting.assuranceiard.api.dto.RegenerationResponse;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.model.MandatSepa;
import net.checkconsulting.assuranceiard.api.model.Profil;
import net.checkconsulting.assuranceiard.api.model.RecommandationDevis;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.repository.AcceptationCgRepository;
import net.checkconsulting.assuranceiard.api.repository.CompteRepository;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DossierSouscriptionRepository;
import net.checkconsulting.assuranceiard.api.repository.MandatSepaRepository;
import net.checkconsulting.assuranceiard.api.repository.RecommandationDevisRepository;
import net.checkconsulting.assuranceiard.api.service.EnvoiPropositionCg;
import net.checkconsulting.assuranceiard.api.service.PropositionCgService;
import net.checkconsulting.assuranceiard.api.service.SessionService;
import net.checkconsulting.assuranceiard.api.service.document.DemandeDocument;
import net.checkconsulting.assuranceiard.api.service.document.DocumentsGeneresService;
import net.checkconsulting.assuranceiard.api.service.document.MotifRegeneration;
import net.checkconsulting.assuranceiard.api.service.document.RegenerationContratService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * US-67 sur une vraie base (migration V46) : proposition batch, relances J+15/J+30, idempotence, acceptation client.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class PropositionCgIT {

    @Autowired
    private PropositionCgService service;

    @Autowired
    private DocumentsGeneresService documentsGeneres;

    @Autowired
    private CompteRepository comptes;

    @Autowired
    private RecommandationDevisRepository recommandations;

    @Autowired
    private DossierSouscriptionRepository dossiers;

    @Autowired
    private MandatSepaRepository mandats;

    @Autowired
    private ContratRepository contrats;

    @Autowired
    private AcceptationCgRepository acceptations;

    @Autowired
    private SessionService sessions;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EnvoiPropositionCg envoi;

    @MockitoBean
    private RegenerationContratService regeneration;

    // ------------------------------------------------- helpers --------------------------------------------------

    private Compte nouveauClient() {
        Compte compte = new Compte();
        compte.setEmail(UUID.randomUUID() + "@exemple.fr");
        compte.setMotDePasseHash("hash");
        compte.setProfil(Profil.ASSURE);
        compte.setPrenom("Test");
        return comptes.save(compte);
    }

    private Contrat nouveauContrat(Compte compte, String statut) {
        RecommandationDevis reco = new RecommandationDevis();
        reco.setReference(UUID.randomUUID());
        reco.setRemboursement("neuf");
        reco.setPriorite("prix");
        reco.setFormule("confort");
        reco.setRaisons(List.of("test"));
        reco.setOptions(List.of());
        reco.setDateCreation(Instant.now());
        DossierSouscription dossier = new DossierSouscription();
        dossier.setCompte(compte);
        dossier.setReferenceDevis(recommandations.save(reco).getReference());
        dossier.setColocataires(List.of());
        dossier.setDateCreation(Instant.now());
        DossierSouscription dossierSave = dossiers.save(dossier);

        // Mandat signé lié au dossier : le déclencheur tg_contrat_completer renseignera mandat_sepa_id
        // automatiquement, satisfaisant la contrainte ck_contrat_signe_mandat (signe_le ⇒ mandat requis).
        MandatSepa mandat = new MandatSepa();
        mandat.setDossier(dossierSave);
        mandat.setCompteId(compte.getId());
        mandat.setRum("AE-IT67-RUM-" + UUID.randomUUID().toString().substring(0, 8));
        mandat.setDateCreation(Instant.now());
        mandat.setDateSignature(Instant.now().minus(365, java.time.temporal.ChronoUnit.DAYS));
        mandats.save(mandat);

        Contrat contrat = new Contrat();
        contrat.setDossier(dossierSave);
        contrat.setNumero("AE-IT67-" + UUID.randomUUID().toString().substring(0, 8));
        contrat.setStatut(statut);
        contrat.setFranchise(new BigDecimal("300.00"));
        contrat.setCotisationMensuelle(new BigDecimal("18.50"));
        contrat.setCotisationAnnuelle(new BigDecimal("222.00"));
        contrat.setResiliationHamon(false);
        contrat.setDateEffet(LocalDate.now());
        contrat.setAdresseLogement("1 rue des Tests");
        contrat.setCodePostal("75001");
        contrat.setVille("Paris");
        contrat.setTypeLogement("appartement");
        contrat.setSurface(40);
        contrat.setDateCreation(Instant.now());
        // signe_le dans le passé : le contrat est signé avant la CG (créée au moment du test).
        contrat.setSigneLe(Instant.now().minus(365, java.time.temporal.ChronoUnit.DAYS));
        return contrats.save(contrat);
    }

    private void creerCpDocument(long contratId) {
        jdbc.update("INSERT INTO document (contrat_id, type, version, statut, motif, stocke) " +
                "VALUES (?, 'CONDITIONS_PARTICULIERES', 1, 'EN_VIGUEUR', 'Test IT', FALSE)", contratId);
    }

    private long nouvelleCgHabitation() {
        return transaction.execute(tx ->
                documentsGeneres.generer(
                        DemandeDocument.commun(TypeDocument.CONDITIONS_GENERALES, "HABITATION", "Test IT US-67")).getId()
        );
    }

    // ------------------------------------------------- tests ----------------------------------------------------

    @Test
    void batchProposeCgAuxContratsActifsSignesAvantLaCg() {
        Compte client = nouveauClient();
        Contrat contrat = nouveauContrat(client, "ACTIF");
        nouvelleCgHabitation();

        PropositionCgService.Bilan bilan = service.executer(LocalDate.now());

        assertThat(acceptations.existsByContratIdAndEtat(contrat.getId(), "PROPOSE")).isTrue();
        assertThat(bilan.proposes()).isGreaterThanOrEqualTo(1);
        verify(envoi, atLeastOnce()).envoyerProposition(anyString(), anyString(), anyString(), anyString(),
                anyString(), any(byte[].class));
    }

    @Test
    void batchNeProposeQuellesContratsEligibles() {
        Compte client = nouveauClient();
        Contrat actif = nouveauContrat(client, "ACTIF");
        Contrat actifJustifs = nouveauContrat(client, "ACTIF_JUSTIFICATIFS_ATTENDUS");
        Contrat suspendu = nouveauContrat(client, "SUSPENDU");
        nouvelleCgHabitation();

        service.executer(LocalDate.now());

        assertThat(acceptations.existsByContratIdAndEtat(actif.getId(), "PROPOSE")).isTrue();
        assertThat(acceptations.existsByContratIdAndEtat(actifJustifs.getId(), "PROPOSE")).isTrue();
        assertThat(acceptations.existsByContratIdAndEtat(suspendu.getId(), "PROPOSE")).isFalse();
    }

    @Test
    void batchIdempotentDeuxExecutionsConsecutives() {
        Compte client = nouveauClient();
        nouveauContrat(client, "ACTIF");
        nouvelleCgHabitation();

        service.executer(LocalDate.now());
        PropositionCgService.Bilan bilan2 = service.executer(LocalDate.now());

        assertThat(bilan2.proposes()).isZero();
        assertThat(bilan2.erreurs()).isZero();
    }

    @Test
    void batchRelanceJ15EtJ30() {
        Compte client = nouveauClient();
        Contrat contrat = nouveauContrat(client, "ACTIF");
        nouvelleCgHabitation();

        service.executer(LocalDate.now());

        // J+16 : minuit-(J+16-15)=minuit-J+1 en heure Paris → la proposition du jour est éligible.
        PropositionCgService.Bilan bilanJ15 = service.executer(LocalDate.now().plusDays(16));
        assertThat(bilanJ15.relancesJ15()).isGreaterThanOrEqualTo(1);
        verify(envoi, atLeastOnce()).envoyerRelance(anyString(), anyString(), anyString(), anyString(),
                anyString(), any(byte[].class));

        PropositionCgService.Bilan bilanJ30 = service.executer(LocalDate.now().plusDays(31));
        assertThat(bilanJ30.relancesJ30()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void batchNeRelanceJ15QuUneFois() {
        Compte client = nouveauClient();
        nouveauContrat(client, "ACTIF");
        nouvelleCgHabitation();

        service.executer(LocalDate.now());
        service.executer(LocalDate.now().plusDays(16));  // J+16 : déclenche la relance J+15
        PropositionCgService.Bilan bilan3 = service.executer(LocalDate.now().plusDays(17));

        assertThat(bilan3.relancesJ15()).isZero();
    }

    @Test
    void accepterRegenereLesConditionsParticulieres() {
        Compte client = nouveauClient();
        Contrat contrat = nouveauContrat(client, "ACTIF");
        creerCpDocument(contrat.getId());
        nouvelleCgHabitation();
        service.executer(LocalDate.now());

        RegenerationResponse regen = new RegenerationResponse(99L, 2, Instant.now(), true, true);
        org.mockito.Mockito.when(regeneration.regenerer(contrat.getId(), MotifRegeneration.CONDITIONS_GENERALES))
                .thenReturn(regen);

        RegenerationResponse resultat = service.accepter(contrat.getNumero());

        assertThat(resultat).isEqualTo(regen);
        assertThat(acceptations.findByContratIdAndEtat(contrat.getId(), "ACCEPTE")).isPresent();
    }

    @Test
    void accepterSansPropositionRepond422() throws Exception {
        Compte client = nouveauClient();
        Contrat contrat = nouveauContrat(client, "ACTIF");
        String jeton = "Bearer " + sessions.ouvrir(client).jeton();

        mockMvc.perform(post("/contrats/{numero}/accepter-conditions-generales", contrat.getNumero())
                        .header(HttpHeaders.AUTHORIZATION, jeton))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void batchClotureLesPropositionsPourLesCgRemplacees() {
        Compte client = nouveauClient();
        Contrat contrat = nouveauContrat(client, "ACTIF");
        nouvelleCgHabitation();
        service.executer(LocalDate.now());
        assertThat(acceptations.existsByContratIdAndEtat(contrat.getId(), "PROPOSE")).isTrue();

        // Nouvelle version de CG → l'ancienne devient REMPLACE → la proposition est clôturée.
        transaction.execute(tx ->
                documentsGeneres.generer(DemandeDocument.commun(TypeDocument.CONDITIONS_GENERALES,
                        "HABITATION", "Test IT US-67 v2")).getId());
        service.executer(LocalDate.now());

        // L'ancienne proposition (CG v1) est clôturée ; une nouvelle (CG v2) est créée.
        assertThat(acceptations.existsByContratIdAndEtat(contrat.getId(), "ECHEC_DEFINITIF")).isTrue();
    }
}
