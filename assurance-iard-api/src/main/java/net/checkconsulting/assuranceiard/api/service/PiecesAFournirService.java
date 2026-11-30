package net.checkconsulting.assuranceiard.api.service;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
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
import net.checkconsulting.assuranceiard.api.repository.DossierSouscriptionRepository;
import net.checkconsulting.assuranceiard.api.repository.JustificatifRepository;
import net.checkconsulting.assuranceiard.api.service.ControleJustificatif.FichierControle;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Correctif US-17 (KO de recette, AC6) : dans « Mes documents », les pièces attendues d'un contrat habitation jamais
 * déposées apparaissent en « Document à fournir » et se déposent depuis leur ligne, avec les règles d'IA-241 (PDF, JPG
 * ou PNG, 5 Mo maximum, contenu en base). Une fois déposée, la pièce est DISPONIBLE : le traitement des relances ne
 * relance plus ce contrat pour elle ({@link PiecesManquantes}).
 */
@Service
@RequiredArgsConstructor
public class PiecesAFournirService {

    /** Type de document d'une pièce déposée depuis « Mes documents » (le client ne précise pas le type exact). */
    static final String TYPE_DEPOT_ESPACE_CLIENT = "espace-client";
    /** Contrats terminés : plus aucune pièce à fournir. */
    private static final Set<String> TERMINES = Set.of("RESILIE", "RENONCE");
    private static final String CHAMP_CATEGORIE = "categorie";

    private final SessionService sessionService;
    private final ContratRepository contrats;
    private final DossierSouscriptionRepository dossiers;
    private final JustificatifRepository justificatifs;
    private final StockageJustificatifs stockage;
    private final PiecesManquantes piecesManquantes;

    /** Pièces jamais déposées des contrats habitation en cours du client connecté. */
    @Transactional(readOnly = true)
    public List<PieceAFournirResponse> lister(String authorization) {
        Compte compte = sessionService.compteConnecte(authorization);
        return contrats.findByDossierCompteOrderByDateCreationDesc(compte).stream()
                .filter(contrat -> !TERMINES.contains(contrat.getStatut()))
                .flatMap(this::aFournir)
                .toList();
    }

    /**
     * Premier dépôt d'une pièce attendue jamais déposée. La souscription appartient au client connecté (contrôle
     * d'accès central, puis relecture par compte).
     */
    @Transactional
    public DocumentResponse deposer(String authorization, UUID referenceDevis, String categorie,
            MultipartFile fichier) {
        if (!PiecesManquantes.estAttendue(categorie)) {
            throw new InformationRefuseeException(CHAMP_CATEGORIE, "Ce document n'est pas attendu pour ce contrat.");
        }
        Compte compte = sessionService.compteConnecte(authorization);
        DossierSouscription dossier = dossiers.findByCompteAndReferenceDevis(compte, referenceDevis)
                .orElseThrow(DocumentInconnuException::new);
        Contrat contrat = contrats.findByDossier(dossier).orElseThrow(DocumentInconnuException::new);
        if (!piecesManquantes.jamaisDeposees(contrat).contains(categorie)) {
            throw new JustificatifDisponibleException();
        }
        FichierControle controle = ControleJustificatif.controler(DocumentService.CHAMP_FICHIER, fichier);
        Justificatif justificatif = new Justificatif();
        justificatif.setDossier(dossier);
        justificatif.setCategorie(categorie);
        justificatif.setTypeDocument(TYPE_DEPOT_ESPACE_CLIENT);
        justificatif.setNomFichier(controle.nom());
        justificatif.setTypeFichier(controle.type());
        justificatif.setTaille(controle.contenu().length);
        justificatif.setCleStockage(StockageJustificatifs.PREFIXE_CLE);
        Justificatif enregistre = justificatifs.saveAndFlush(justificatif);
        stockage.stocker(enregistre, controle.contenu());
        return DocumentService.versReponse(justificatifs.save(enregistre));
    }

    private Stream<PieceAFournirResponse> aFournir(Contrat contrat) {
        return piecesManquantes.jamaisDeposees(contrat).stream()
                .map(categorie -> new PieceAFournirResponse(contrat.getDossier().getReferenceDevis(),
                        contrat.getNumero(), categorie));
    }
}
