package net.checkconsulting.assuranceiard.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.model.Justificatif;
import net.checkconsulting.assuranceiard.api.model.Profil;
import net.checkconsulting.assuranceiard.api.model.RecommandationDevis;
import net.checkconsulting.assuranceiard.api.repository.CompteRepository;
import net.checkconsulting.assuranceiard.api.repository.DossierSouscriptionRepository;
import net.checkconsulting.assuranceiard.api.repository.JustificatifContenuRepository;
import net.checkconsulting.assuranceiard.api.repository.JustificatifRepository;
import net.checkconsulting.assuranceiard.api.repository.RecommandationDevisRepository;
import net.checkconsulting.assuranceiard.api.service.RepriseJustificatifs;
import net.checkconsulting.assuranceiard.api.service.SessionService;
import net.checkconsulting.assuranceiard.api.service.sinistre.PiecesJointesSinistreService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * IA-241 sur une vraie base (migration V38) : un justificatif déposé reste téléchargeable après un redémarrage
 * (ancien dossier vidé), un fichier encore sur le disque est importé en base, un fichier absent passe en
 * FICHIER_PERDU et se dépose à nouveau depuis « Mes documents ».
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "assurance.justificatifs.dossier=" + JustificatifsIT.DOSSIER)
@AutoConfigureMockMvc
class JustificatifsIT {

    static final String DOSSIER = "target/justificatifs-ia241";

    private static final byte[] PDF = "%PDF-1.4 identite".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1};
    private static final String MESSAGE_PERDU = "Ce document n'est plus disponible. Merci de le déposer à nouveau.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CompteRepository comptes;

    @Autowired
    private RecommandationDevisRepository recommandations;

    @Autowired
    private DossierSouscriptionRepository dossiers;

    @Autowired
    private JustificatifRepository justificatifs;

    @Autowired
    private JustificatifContenuRepository contenus;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private RepriseJustificatifs reprise;

    private Compte compte;
    private String jeton;
    private UUID reference;

    @BeforeEach
    void preparer() {
        compte = nouveauCompte();
        jeton = "Bearer " + sessionService.ouvrir(compte).jeton();
        reference = nouvelleRecommandation();
    }

    private Compte nouveauCompte() {
        Compte nouveau = new Compte();
        nouveau.setEmail(UUID.randomUUID() + "@exemple.fr");
        nouveau.setMotDePasseHash("hash");
        nouveau.setProfil(Profil.ASSURE);
        return comptes.save(nouveau);
    }

    private UUID nouvelleRecommandation() {
        RecommandationDevis recommandation = new RecommandationDevis();
        recommandation.setReference(UUID.randomUUID());
        recommandation.setRemboursement("neuf");
        recommandation.setPriorite("prix");
        recommandation.setFormule("confort");
        recommandation.setRaisons(List.of("raison"));
        recommandation.setOptions(List.of());
        recommandation.setDateCreation(Instant.now());
        return recommandations.save(recommandation).getReference();
    }

    private void deposerViaUs13() throws Exception {
        String informations = """
                {"referenceDevis":"%s","civilite":"madame","nom":"Durand","prenom":"Marie",
                "dateNaissance":"1990-01-31","telephone":"0612345678","typePieceIdentite":"passeport",
                "typeJustificatifDomicile":"quittance-loyer","colocataires":[]}
                """.formatted(reference);
        mockMvc.perform(multipart("/devis/informations")
                        .file(new MockMultipartFile("informations", "", MediaType.APPLICATION_JSON_VALUE,
                                informations.getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("pieceIdentite", "carte.pdf", null, PDF))
                        .file(new MockMultipartFile("justificatifDomicile", "quittance.png", null, PNG))
                        .header(HttpHeaders.AUTHORIZATION, jeton))
                .andExpect(status().isNoContent());
    }

    /** Un justificatif déposé avant IA-241 : seulement sa description en base, sous une clé de l'ancien dossier. */
    private Justificatif ancienJustificatif(String cle) {
        DossierSouscription dossier = new DossierSouscription();
        dossier.setCompte(compte);
        dossier.setReferenceDevis(reference);
        dossier.setColocataires(List.of());
        dossier.setDateCreation(Instant.now());
        dossier = dossiers.save(dossier);
        Justificatif justificatif = new Justificatif();
        justificatif.setDossier(dossier);
        justificatif.setCategorie("identite");
        justificatif.setTypeDocument("passeport");
        justificatif.setNomFichier("carte.pdf");
        justificatif.setTypeFichier("pdf");
        justificatif.setTaille(PDF.length);
        justificatif.setCleStockage(cle);
        return justificatifs.save(justificatif);
    }

    private ResultActions ouvrir(long id) throws Exception {
        return mockMvc.perform(get("/documents/{id}", id).header(HttpHeaders.AUTHORIZATION, jeton));
    }

    private static void viderLAncienDossier() throws IOException {
        Path dossier = Path.of(DOSSIER);
        if (Files.isDirectory(dossier)) {
            try (Stream<Path> fichiers = Files.list(dossier)) {
                for (Path fichier : fichiers.toList()) {
                    Files.delete(fichier);
                }
            }
        }
    }

    @Test
    void unDepotResteTelechargeableApresUnRedemarrage() throws Exception {
        deposerViaUs13();
        Justificatif identite = justificatifs.findByDossierCompteOrderByIdDesc(compte).stream()
                .filter(j -> "identite".equals(j.getCategorie())).findFirst().orElseThrow();
        assertThat(identite.getCleStockage()).isEqualTo("base:justificatif_contenu/" + identite.getId());
        assertThat(identite.getEmpreinte()).isEqualTo(PiecesJointesSinistreService.empreinte(PDF));
        assertThat(contenus.findByJustificatifId(identite.getId())).isPresent();

        // Redémarrage : l'ancien dossier temporaire est vidé, puis la reprise passe au démarrage.
        viderLAncienDossier();
        reprise.reprendre();

        ouvrir(identite.getId())
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes(PDF));
        assertThat(justificatifs.findById(identite.getId())).get()
                .extracting(Justificatif::getStatut).isEqualTo(Justificatif.DISPONIBLE);
    }

    @Test
    void unFichierEncoreSurLeDisqueEstImporteEnBaseUneSeuleFois() throws Exception {
        String cle = UUID.randomUUID() + ".pdf";
        Files.createDirectories(Path.of(DOSSIER));
        Files.write(Path.of(DOSSIER, cle), PDF);
        Justificatif ancien = ancienJustificatif(cle);

        reprise.reprendre();

        Justificatif repris = justificatifs.findById(ancien.getId()).orElseThrow();
        assertThat(repris.getStatut()).isEqualTo(Justificatif.DISPONIBLE);
        assertThat(repris.getCleStockage()).isEqualTo("base:justificatif_contenu/" + ancien.getId());
        assertThat(repris.getEmpreinte()).isEqualTo(PiecesJointesSinistreService.empreinte(PDF));
        assertThat(contenus.findByJustificatifId(ancien.getId())).get()
                .satisfies(ligne -> assertThat(ligne.getContenu()).isEqualTo(PDF));

        // Rejouable : le fichier disparaît, mais le justificatif déjà importé n'est plus jamais repris.
        viderLAncienDossier();
        reprise.reprendre();
        assertThat(justificatifs.findById(ancien.getId())).get()
                .extracting(Justificatif::getStatut).isEqualTo(Justificatif.DISPONIBLE);
        ouvrir(ancien.getId()).andExpect(status().isOk()).andExpect(content().bytes(PDF));
    }

    @Test
    void unFichierAbsentPasseEnFichierPerduPuisSeDeposeANouveau() throws Exception {
        Justificatif ancien = ancienJustificatif(UUID.randomUUID() + ".pdf");

        reprise.reprendre();

        assertThat(justificatifs.findById(ancien.getId())).get()
                .extracting(Justificatif::getStatut).isEqualTo(Justificatif.FICHIER_PERDU);
        mockMvc.perform(get("/documents").header(HttpHeaders.AUTHORIZATION, jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].statut").value("FICHIER_PERDU"));
        ouvrir(ancien.getId())
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.detail").value(MESSAGE_PERDU));

        // Un autre client ne peut pas déposer à sa place.
        String autre = "Bearer " + sessionService.ouvrir(nouveauCompte()).jeton();
        redeposer(ancien.getId(), autre, "domicile.png", PNG).andExpect(status().isForbidden());

        // Un fichier refusé laisse le justificatif perdu.
        redeposer(ancien.getId(), jeton, "faux.pdf", new byte[] {1, 2, 3})
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.champ").value("fichier"));

        redeposer(ancien.getId(), jeton, "nouvelle-carte.png", PNG)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("DISPONIBLE"))
                .andExpect(jsonPath("$.nomFichier").value("nouvelle-carte.png"));
        ouvrir(ancien.getId())
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(PNG));

        // Il n'est plus perdu : un deuxième dépôt depuis « Mes documents » est refusé.
        redeposer(ancien.getId(), jeton, "encore.png", PNG).andExpect(status().isConflict());
    }

    private ResultActions redeposer(long id, String auteur, String nom, byte[] contenu) throws Exception {
        return mockMvc.perform(multipart("/documents/{id}/fichier", id)
                .file(new MockMultipartFile("fichier", nom, null, contenu))
                .header(HttpHeaders.AUTHORIZATION, auteur));
    }
}
