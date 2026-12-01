package net.checkconsulting.assuranceiard.api.service;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.checkconsulting.assuranceiard.api.config.DonneesTestProperties;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.DocumentContenu;
import net.checkconsulting.assuranceiard.api.repository.DocumentContenuRepository;
import net.checkconsulting.assuranceiard.api.repository.DocumentRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-67 (recette) : compte dédié {@code recette.us67@assureasy.fr} avec trois contrats AUTO (signe_le dans
 * le passé) + CG AUTO et HABITATION V1 (REMPLACE, 1 an avant) + V2 (EN_VIGUEUR, récente) chargées depuis
 * les PDF réels de {@code recette/cg/}.
 * Exécuté après les données T-05 (ordre 9), avec son propre interrupteur
 * ({@code DONNEES_TEST_CG_PDFS=true} : local, dev, qualif ; jamais en preprod ni en prod).
 * Distinct de DONNEES_TEST_ACTIVES pour ne pas perturber DocumentsGeneresIT qui valide les CG provisoires T-05.
 * Rejouable : le compte, les contrats et les CG déjà présents ne sont pas recréés.
 */
@Slf4j
@Component
@Order(DonneesRecette.ORDRE + 9)
@ConditionalOnProperty(name = "assurance.donnees-test.cg-pdfs-reels", havingValue = "true")
@RequiredArgsConstructor
public class DonneesRecetteUs67 implements ApplicationRunner {

    static final String SCRIPT = "db/donnees-test/donnees_recette_us67.sql";
    static final String MOTIF_RECETTE = "Recette US-67";
    static final String JETON_MOT_DE_PASSE = "__MOT_DE_PASSE_HASH__";
    private static final String CLE_PREFIXE = "base:document_contenu/";

    private final JdbcTemplate jdbc;
    private final DocumentRepository documents;
    private final DocumentContenuRepository contenus;
    private final DonneesTestProperties reglages;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        String script = ScriptsDonneesTest.lire(SCRIPT)
                .replace(JETON_MOT_DE_PASSE, passwordEncoder.encode(reglages.motDePasse()));
        jdbc.execute(script);

        chargerCg("AUTO",
                Instant.now().minusSeconds(365L * 24 * 3600),
                Instant.now().minusSeconds(7L * 24 * 3600));
        chargerCg("HABITATION",
                Instant.now().minusSeconds(365L * 24 * 3600),
                Instant.now().minusSeconds(7L * 24 * 3600));

        log.info("Données de recette US-67 vérifiées");
    }

    /**
     * Crée (ou recrée si absentes/non stockées) les versions V1 REMPLACE et V2 EN_VIGUEUR des CG
     * pour le produit donné, avec les vrais PDF de {@code recette/cg/}.
     * dateV1 : date de publication de la V1 (antérieure à la signature des contrats de recette).
     * dateV2 : date de publication de la V2 (postérieure → le batch proposera aux contrats signés sous V1).
     */
    private void chargerCg(String produit, Instant dateV1, Instant dateV2) {
        boolean dejaChargee = documents.cgEnVigueur().stream()
                .anyMatch(d -> produit.equals(d.getReference())
                        && MOTIF_RECETTE.equals(d.getMotif())
                        && Boolean.TRUE.equals(d.getStocke()));
        if (dejaChargee) {
            return;
        }

        byte[] pdfV1 = chargerRessource("recette/cg/CG_" + libellePdf(produit) + "_V1_AssurEasy.pdf");
        byte[] pdfV2 = chargerRessource("recette/cg/CG_" + libellePdf(produit) + "_V2_AssurEasy.pdf");

        // Supprimer les propositions et anciens documents CG du produit pour repartir proprement.
        jdbc.update("""
                DELETE FROM acceptation_cg WHERE document_cg_id IN (
                    SELECT id FROM document WHERE type = 'CONDITIONS_GENERALES'
                      AND COALESCE(reference, '') = ? AND contrat_id IS NULL
                )""", produit);
        jdbc.update("""
                DELETE FROM document_contenu WHERE document_id IN (
                    SELECT id FROM document WHERE type = 'CONDITIONS_GENERALES'
                      AND COALESCE(reference, '') = ? AND contrat_id IS NULL
                )""", produit);
        jdbc.update("""
                DELETE FROM document WHERE type = 'CONDITIONS_GENERALES'
                  AND COALESCE(reference, '') = ? AND contrat_id IS NULL""", produit);

        Document v1 = creerDocument(produit, 1, "REMPLACE", dateV1);
        stockerPdf(v1, pdfV1);

        Document v2 = creerDocument(produit, 2, "EN_VIGUEUR", dateV2);
        stockerPdf(v2, pdfV2);

        log.info("Données de recette US-67 : CG {} V1+V2 chargées depuis les PDF réels", produit);
    }

    private Document creerDocument(String produit, int version, String statut, Instant dateCreation) {
        Document doc = new Document();
        doc.setType("CONDITIONS_GENERALES");
        doc.setReference(produit);
        doc.setVersion(version);
        doc.setStatut(statut);
        doc.setMotif(MOTIF_RECETTE);
        doc.setDateCreation(dateCreation);
        return documents.saveAndFlush(doc);
    }

    private void stockerPdf(Document document, byte[] pdf) {
        DocumentContenu contenu = new DocumentContenu();
        contenu.setDocumentId(document.getId());
        contenu.setContenu(pdf);
        contenu.setTailleOctets(pdf.length);
        contenus.save(contenu);
        document.setCleStockage(CLE_PREFIXE + document.getId());
        document.setEmpreinte(empreinte(pdf));
        document.setStocke(true);
        documents.save(document);
    }

    private static byte[] chargerRessource(String chemin) {
        try (InputStream flux = DonneesRecetteUs67.class.getClassLoader().getResourceAsStream(chemin)) {
            if (flux == null) {
                throw new IllegalStateException("Ressource introuvable : " + chemin);
            }
            return flux.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Lecture impossible : " + chemin, e);
        }
    }

    private static String libellePdf(String produit) {
        return "AUTO".equals(produit) ? "Auto" : "Habitation";
    }

    private static String empreinte(byte[] contenu) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contenu));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

}
