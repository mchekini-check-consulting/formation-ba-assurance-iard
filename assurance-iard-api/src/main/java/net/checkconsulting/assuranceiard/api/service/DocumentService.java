package net.checkconsulting.assuranceiard.api.service;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.dto.DocumentResponse;
import net.checkconsulting.assuranceiard.api.exception.DocumentAltereException;
import net.checkconsulting.assuranceiard.api.exception.DocumentInconnuException;
import net.checkconsulting.assuranceiard.api.exception.JustificatifDisponibleException;
import net.checkconsulting.assuranceiard.api.exception.JustificatifPerduException;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Justificatif;
import net.checkconsulting.assuranceiard.api.repository.JustificatifRepository;
import net.checkconsulting.assuranceiard.api.service.ControleJustificatif.FichierControle;
import net.checkconsulting.assuranceiard.api.service.sinistre.PiecesJointesSinistreService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * US-04 : « Mes documents ». Le propriétaire d'un document est vérifié par le contrôle d'accès central
 * (ressource DOCUMENT) avant l'ouverture et avant un nouveau dépôt.
 *
 * <p>IA-241 : le fichier est lu en base et son empreinte SHA-256 vérifiée. Un justificatif perdu (FICHIER_PERDU) n'est
 * jamais signalé par une erreur technique : le client lit « Ce document n'est plus disponible. Merci de le déposer à
 * nouveau. » et peut le déposer à nouveau ici.
 */
@Service
@RequiredArgsConstructor
public class DocumentService {

    /** Nom du fichier dans un nouveau dépôt (multipart). */
    public static final String CHAMP_FICHIER = "fichier";

    private final SessionService sessionService;
    private final JustificatifRepository justificatifRepository;
    private final StockageJustificatifs stockage;

    /** Le contenu d'un document à renvoyer au navigateur (comparé par contenu, jamais affiché en entier). */
    public record Fichier(String nom, String type, byte[] contenu) {

        @Override
        public boolean equals(Object autre) {
            return autre instanceof Fichier fichier && Objects.equals(nom, fichier.nom)
                    && Objects.equals(type, fichier.type) && Arrays.equals(contenu, fichier.contenu);
        }

        @Override
        public int hashCode() {
            return Objects.hash(nom, type, Arrays.hashCode(contenu));
        }

        @Override
        public String toString() {
            return "Fichier[type=" + type + ", taille=" + contenu.length + "]";
        }
    }

    @Transactional
    public List<DocumentResponse> lister(String authorization) {
        Compte compte = sessionService.compteConnecte(authorization);
        return Stream.concat(
                        justificatifRepository.findByDossierCompteOrderByIdDesc(compte).stream(),
                        justificatifRepository.findByContratCompteOrderByIdDesc(compte).stream())
                .map(DocumentService::versReponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Fichier ouvrir(Long id) {
        Justificatif justificatif = justificatifRepository.findById(id).orElseThrow(DocumentInconnuException::new);
        if (justificatif.estPerdu()) {
            throw new JustificatifPerduException();
        }
        byte[] contenu = stockage.lire(justificatif).orElseThrow(JustificatifPerduException::new);
        if (justificatif.getEmpreinte() != null
                && !justificatif.getEmpreinte().equals(PiecesJointesSinistreService.empreinte(contenu))) {
            throw new DocumentAltereException();
        }
        return new Fichier(justificatif.getNomFichier(), justificatif.getTypeFichier(), contenu);
    }

    /** IA-241 : nouveau dépôt d'un justificatif perdu (mêmes règles qu'à l'US-13) ; il redevient DISPONIBLE. */
    @Transactional
    public DocumentResponse redeposer(Long id, MultipartFile fichier) {
        Justificatif justificatif = justificatifRepository.findById(id).orElseThrow(DocumentInconnuException::new);
        if (!justificatif.estPerdu()) {
            throw new JustificatifDisponibleException();
        }
        FichierControle controle = ControleJustificatif.controler(CHAMP_FICHIER, fichier);
        justificatif.setNomFichier(controle.nom());
        justificatif.setTypeFichier(controle.type());
        justificatif.setTaille(controle.contenu().length);
        stockage.stocker(justificatif, controle.contenu());
        return versReponse(justificatifRepository.save(justificatif));
    }

    static DocumentResponse versReponse(Justificatif justificatif) {
        return new DocumentResponse(
                justificatif.getId(),
                justificatif.getDossier() != null ? justificatif.getDossier().getReferenceDevis() : null,
                justificatif.getCategorie(), justificatif.getTypeDocument(), justificatif.getNomFichier(),
                justificatif.getTypeFichier(), justificatif.getTaille(), justificatif.getStatut(),
                justificatif.getContrat() != null ? justificatif.getContrat().getNumero() : null);
    }
}
