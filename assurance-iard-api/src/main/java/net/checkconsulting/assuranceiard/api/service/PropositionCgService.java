package net.checkconsulting.assuranceiard.api.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.checkconsulting.assuranceiard.api.config.ConnexionProperties;
import net.checkconsulting.assuranceiard.api.dto.RegenerationResponse;
import net.checkconsulting.assuranceiard.api.exception.ContratInconnuException;
import net.checkconsulting.assuranceiard.api.exception.PropositionCgIntrouvableException;
import net.checkconsulting.assuranceiard.api.model.AcceptationCg;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.repository.AcceptationCgRepository;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DocumentRepository;
import net.checkconsulting.assuranceiard.api.service.DocumentService.Fichier;
import net.checkconsulting.assuranceiard.api.service.document.DocumentsGeneresService;
import net.checkconsulting.assuranceiard.api.service.document.MotifRegeneration;
import net.checkconsulting.assuranceiard.api.service.document.RegenerationContratService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * US-67 : proposition d'acceptation des nouvelles conditions générales.
 *
 * <ul>
 *   <li>Passage du batch : pour chaque CG EN_VIGUEUR, propose aux contrats ACTIF/ACTIF_JUSTIFICATIFS_ATTENDUS
 *       signés avant la publication ; relances J+15 et J+30 ; clôture les propositions dont la CG est remplacée.</li>
 *   <li>Acceptation client : régénère les CP (MotifRegeneration.CONDITIONS_GENERALES), marque ACCEPTE, envoie l'e-mail
 *       avec CP + CG. Après 5 échecs de génération CP : ECHEC_DEFINITIF et alerte support (numéro seul).</li>
 * </ul>
 * RG idempotence : contrainte UNIQUE(contrat_id, document_cg_id), relances protégées par date_relance_j15/j30.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PropositionCgService {

    static final int SEUIL_ECHECS = 5;
    static final String ETAT_PROPOSE = "PROPOSE";
    static final String ETAT_ACCEPTE = "ACCEPTE";
    static final String ETAT_ECHEC = "ECHEC_DEFINITIF";
    static final String PAGE_CONTRAT = "/espace-client/contrats/";

    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");
    private static final String CONDITIONS_GENERALES = TypeDocument.CONDITIONS_GENERALES.name();

    private final DocumentRepository documents;
    private final AcceptationCgRepository acceptations;
    private final ContratRepository contrats;
    private final RegenerationContratService regeneration;
    private final DocumentsGeneresService documentsGeneres;
    private final EnvoiPropositionCg envoi;
    private final ConnexionProperties proprietes;
    private final TransactionOperations transaction;
    private final Clock horloge;

    /** Ce qu'un passage du batch a produit. */
    public record Bilan(int cgExaminees, int proposes, int relancesJ15, int relancesJ30, int erreurs) {
    }

    /** Passage quotidien du batch (date réelle). */
    public Bilan executer() {
        return executer(LocalDate.now(horloge.withZone(FRANCE)));
    }

    /** Passage avec date simulée : endpoint de recette et tests unitaires. */
    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    public Bilan executer(LocalDate aujourd_hui) {
        transaction.executeWithoutResult(tx -> acceptations.clorerSupersedees());

        List<Document> cgs = documents.cgEnVigueur();
        int proposes = 0;
        int relancesJ15 = 0;
        int relancesJ30 = 0;
        int erreurs = 0;

        for (Document cg : cgs) {
            String produit = cg.getReference();
            List<Long> aProposer = acceptations.contratsAProposer(cg.getId(), cg.getDateCreation(), produit);
            for (Long contratId : aProposer) {
                try {
                    if (Boolean.TRUE.equals(transaction.execute(tx -> proposer(contratId, cg)))) {
                        proposes++;
                    }
                } catch (RuntimeException e) {
                    erreurs++;
                    log.warn("layer=service Proposition CG en erreur : contrat={}", contratId);
                }
            }
        }

        Instant limiteJ15 = aujourd_hui.minusDays(15).atStartOfDay(FRANCE).toInstant();
        for (Long id : acceptations.aRelancerJ15(limiteJ15)) {
            try {
                transaction.executeWithoutResult(tx -> relancer(id, 15));
                relancesJ15++;
            } catch (RuntimeException e) {
                erreurs++;
                log.warn("layer=service Relance J+15 CG en erreur : acceptation={}", id);
            }
        }

        Instant limiteJ30 = aujourd_hui.minusDays(30).atStartOfDay(FRANCE).toInstant();
        for (Long id : acceptations.aRelancerJ30(limiteJ30)) {
            try {
                transaction.executeWithoutResult(tx -> relancer(id, 30));
                relancesJ30++;
            } catch (RuntimeException e) {
                erreurs++;
                log.warn("layer=service Relance J+30 CG en erreur : acceptation={}", id);
            }
        }

        Bilan bilan = new Bilan(cgs.size(), proposes, relancesJ15, relancesJ30, erreurs);
        log.info("layer=service Propositions CG : cgExaminees={}, proposes={}, relancesJ15={}, relancesJ30={}, erreurs={}",
                bilan.cgExaminees(), bilan.proposes(), bilan.relancesJ15(), bilan.relancesJ30(), bilan.erreurs());
        return bilan;
    }

    /**
     * Acceptation client : POST /contrats/{numero}/accepter-conditions-generales.
     * Régénère les CP, marque ACCEPTE, envoie l'e-mail de confirmation. Incrémente les échecs en cas de problème
     * de génération ; à 5 → ECHEC_DEFINITIF et alerte support. Les échecs d'envoi de l'e-mail de confirmation
     * ne bloquent pas le client (AC6).
     */
    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    public RegenerationResponse accepter(String numeroContrat) {
        Contrat contrat = contrats.parNumero(numeroContrat).orElseThrow(ContratInconnuException::new);
        AcceptationCg acceptation = acceptations.findByContratIdAndEtat(contrat.getId(), ETAT_PROPOSE)
                .orElseThrow(PropositionCgIntrouvableException::new);

        RegenerationResponse regeneree;
        try {
            regeneree = regeneration.regenerer(contrat.getId(), MotifRegeneration.CONDITIONS_GENERALES);
        } catch (RuntimeException e) {
            // Échec de génération CP : incrémenter, éventuellement clore définitivement.
            transaction.executeWithoutResult(tx -> enregistrerEchec(acceptation.getId(), contrat.getNumero()));
            throw e;
        }

        transaction.executeWithoutResult(tx -> {
            AcceptationCg a = acceptations.findById(acceptation.getId()).orElse(acceptation);
            a.setEtat(ETAT_ACCEPTE);
            a.setDateAcceptation(horloge.instant());
            acceptations.save(a);
        });

        // E-mail de confirmation avec CP + CG (AC6 : un échec ici ne bloque pas le client).
        if (regeneree.disponible()) {
            envoyerEmailAcceptation(contrat, acceptation, regeneree);
        }
        return regeneree;
    }

    // ------------------------------------------------- méthodes privées ------------------------------------------

    /** Crée la ligne PROPOSE et envoie l'e-mail de proposition (dans la même transaction). */
    private Boolean proposer(Long contratId, Document cg) {
        AcceptationCg a = new AcceptationCg();
        a.setContratId(contratId);
        a.setDocumentCgId(cg.getId());
        a.setEtat(ETAT_PROPOSE);
        a.setDateProposition(horloge.instant());
        try {
            acceptations.saveAndFlush(a);
        } catch (DataIntegrityViolationException dejaExistante) {
            return false;
        }
        Contrat contrat = contrats.findById(contratId).orElse(null);
        if (contrat == null) {
            return false;
        }
        Compte client = contrat.getCompte();
        Fichier fichierCg = documentsGeneres.telecharger(cg.getId());
        String lien = proprietes.urlFrontend() + PAGE_CONTRAT + contrat.getNumero();
        envoi.envoyerProposition(client.getEmail(), client.getPrenom(), contrat.getNumero(), lien,
                fichierCg.nom(), fichierCg.contenu());
        return true;
    }

    /** Met à jour la date de relance et envoie l'e-mail (dans la même transaction). */
    private void relancer(Long acceptationId, int palier) {
        AcceptationCg a = acceptations.findById(acceptationId).orElse(null);
        if (a == null || !ETAT_PROPOSE.equals(a.getEtat())) {
            return;
        }
        Contrat contrat = contrats.findById(a.getContratId()).orElse(null);
        if (contrat == null) {
            return;
        }
        if (palier == 15) {
            a.setDateRelanceJ15(horloge.instant());
        } else {
            a.setDateRelanceJ30(horloge.instant());
        }
        acceptations.save(a);

        Document cg = documents.findById(a.getDocumentCgId()).orElse(null);
        if (cg == null) {
            return;
        }
        Compte client = contrat.getCompte();
        Fichier fichierCg = documentsGeneres.telecharger(cg.getId());
        String lien = proprietes.urlFrontend() + PAGE_CONTRAT + contrat.getNumero();
        envoi.envoyerRelance(client.getEmail(), client.getPrenom(), contrat.getNumero(), lien,
                fichierCg.nom(), fichierCg.contenu());
    }

    private void enregistrerEchec(Long acceptationId, String numeroContrat) {
        AcceptationCg a = acceptations.findById(acceptationId).orElse(null);
        if (a == null) {
            return;
        }
        a.setNombreEchecs(a.getNombreEchecs() + 1);
        if (a.getNombreEchecs() >= SEUIL_ECHECS) {
            a.setEtat(ETAT_ECHEC);
            acceptations.save(a);
            envoi.alerterSupport(numeroContrat);
        } else {
            acceptations.save(a);
        }
    }

    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    private void envoyerEmailAcceptation(Contrat contrat, AcceptationCg acceptation, RegenerationResponse regen) {
        try {
            Fichier fichierCp = documentsGeneres.telecharger(regen.documentId());
            Document cg = documents.findById(acceptation.getDocumentCgId()).orElse(null);
            if (cg == null || !Boolean.TRUE.equals(cg.getStocke())) {
                return;
            }
            Fichier fichierCg = documentsGeneres.telecharger(cg.getId());
            Compte client = contrat.getCompte();
            envoi.envoyerAcceptation(client.getEmail(), client.getPrenom(), contrat.getNumero(),
                    fichierCp.nom(), fichierCp.contenu(), fichierCg.nom(), fichierCg.contenu());
        } catch (RuntimeException e) {
            log.warn("layer=service E-mail d'acceptation CG non envoyé : contrat={} ({})",
                    contrat.getNumero(), e.getClass().getSimpleName());
        }
    }
}
