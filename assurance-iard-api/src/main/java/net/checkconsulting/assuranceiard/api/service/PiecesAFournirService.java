package net.checkconsulting.assuranceiard.api.service;

import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.config.PiecesProperties;
import net.checkconsulting.assuranceiard.api.dto.DocumentResponse;
import net.checkconsulting.assuranceiard.api.dto.DonneesContrat;
import net.checkconsulting.assuranceiard.api.dto.PieceAFournirResponse;
import net.checkconsulting.assuranceiard.api.exception.AccesNonAutoriseException;
import net.checkconsulting.assuranceiard.api.exception.DocumentInconnuException;
import net.checkconsulting.assuranceiard.api.exception.InformationRefuseeException;
import net.checkconsulting.assuranceiard.api.exception.JustificatifDisponibleException;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.model.HistoriqueStatutContrat;
import net.checkconsulting.assuranceiard.api.model.Justificatif;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DossierSouscriptionRepository;
import net.checkconsulting.assuranceiard.api.repository.HistoriqueStatutContratRepository;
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
    /** US-69 : statuts auto où des pièces justificatives sont attendues. */
    private static final Set<String> STATUTS_PIECES_AUTO = Set.of("EN_ATTENTE_EFFET", "ACTIF_JUSTIFICATIFS_ATTENDUS");
    private static final String CHAMP_CATEGORIE = "categorie";

    private static final String ACTIF_JUSTIFICATIFS = "ACTIF_JUSTIFICATIFS_ATTENDUS";
    private static final String ACTIF = "ACTIF";

    private final SessionService sessionService;
    private final ContratRepository contrats;
    private final DossierSouscriptionRepository dossiers;
    private final JustificatifRepository justificatifs;
    private final StockageJustificatifs stockage;
    private final PiecesManquantes piecesManquantes;
    private final PiecesProperties pieces;
    private final DonneesContratRepository donneesContrats;
    private final HistoriqueStatutContratRepository historique;
    private final Clock horloge;

    /** Pièces jamais déposées des contrats habitation et auto en cours du client connecté. */
    @Transactional(readOnly = true)
    public List<PieceAFournirResponse> lister(String authorization) {
        Compte compte = sessionService.compteConnecte(authorization);
        Stream<PieceAFournirResponse> habitation = contrats.findByDossierCompteOrderByDateCreationDesc(compte).stream()
                .filter(contrat -> !TERMINES.contains(contrat.getStatut()))
                .flatMap(this::aFournir);
        Stream<PieceAFournirResponse> auto = contrats.duClient(compte).stream()
                .filter(c -> Contrat.AUTO.equals(c.getProduit()))
                .filter(c -> STATUTS_PIECES_AUTO.contains(c.getStatut()))
                .flatMap(this::aFournirAuto);
        return Stream.concat(habitation, auto).toList();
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

    /**
     * US-69 : premier dépôt d'une pièce attendue pour un contrat auto. AC4 : si toutes les pièces sont déposées
     * et que le contrat est en ACTIF_JUSTIFICATIFS_ATTENDUS, il passe en ACTIF.
     */
    @Transactional
    public DocumentResponse deposerAuto(String authorization, String numeroContrat, String categorie,
            MultipartFile fichier) {
        if (!pieces.auto().containsKey(categorie)) {
            throw new InformationRefuseeException(CHAMP_CATEGORIE, "Ce document n'est pas attendu pour ce contrat.");
        }
        Compte compte = sessionService.compteConnecte(authorization);
        Contrat contrat = contrats.parNumero(numeroContrat).orElseThrow(DocumentInconnuException::new);
        if (contrat.getCompte() == null || !compte.getId().equals(contrat.getCompte().getId())) {
            throw new AccesNonAutoriseException();
        }
        if (justificatifs.findByContratAndCategorie(contrat, categorie)
                .filter(j -> !j.estPerdu()).isPresent()) {
            throw new JustificatifDisponibleException();
        }
        FichierControle controle = ControleJustificatif.controler(DocumentService.CHAMP_FICHIER, fichier);
        Justificatif justificatif = new Justificatif();
        justificatif.setContrat(contrat);
        justificatif.setCategorie(categorie);
        justificatif.setTypeDocument(TYPE_DEPOT_ESPACE_CLIENT);
        justificatif.setNomFichier(controle.nom());
        justificatif.setTypeFichier(controle.type());
        justificatif.setTaille(controle.contenu().length);
        justificatif.setCleStockage(StockageJustificatifs.PREFIXE_CLE);
        Justificatif enregistre = justificatifs.saveAndFlush(justificatif);
        stockage.stocker(enregistre, controle.contenu());
        DocumentResponse reponse = DocumentService.versReponse(justificatifs.save(enregistre));

        if (ACTIF_JUSTIFICATIFS.equals(contrat.getStatut()) && piecesManquantes.pour(contrat).complet()) {
            String statutAvant = contrat.getStatut();
            contrat.setStatut(ACTIF);
            contrats.save(contrat);
            HistoriqueStatutContrat ligne = new HistoriqueStatutContrat();
            ligne.setContratId(contrat.getId());
            ligne.setStatutAvant(statutAvant);
            ligne.setStatutApres(ACTIF);
            ligne.setChangeLe(horloge.instant());
            ligne.setMotif("Toutes les pièces justificatives déposées");
            ligne.setAuteur("CLIENT");
            historique.save(ligne);
        }
        return reponse;
    }

    private Stream<PieceAFournirResponse> aFournir(Contrat contrat) {
        return piecesManquantes.jamaisDeposees(contrat).stream()
                .map(categorie -> new PieceAFournirResponse(contrat.getDossier().getReferenceDevis(),
                        contrat.getNumero(), categorie));
    }

    /** US-69 : catégories attendues jamais déposées pour un contrat auto (referenceDevis = null). RG5 : relevé d'information exclu si anneesAssurance ≤ 0. */
    private Stream<PieceAFournirResponse> aFournirAuto(Contrat contrat) {
        Set<String> deposees = justificatifs.findByContrat(contrat).stream()
                .map(Justificatif::getCategorie)
                .collect(Collectors.toSet());
        DonneesContrat.Conducteur conducteur = donneesContrats.lire(contrat.getId())
                .map(DonneesContrat::conducteur).orElse(null);
        boolean avecReleve = conducteur != null
                && conducteur.anneesAssurance() != null && conducteur.anneesAssurance() > 0;
        return pieces.auto().keySet().stream()
                .filter(key -> !PiecesProperties.RELEVE_INFO.equals(key) || avecReleve)
                .filter(key -> !deposees.contains(key))
                .map(key -> new PieceAFournirResponse(null, contrat.getNumero(), key));
    }
}
