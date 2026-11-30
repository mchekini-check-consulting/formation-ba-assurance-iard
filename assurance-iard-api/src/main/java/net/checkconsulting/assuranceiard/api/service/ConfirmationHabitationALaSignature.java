package net.checkconsulting.assuranceiard.api.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import net.checkconsulting.assuranceiard.api.dto.DonneesContrat;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.repository.DocumentRepository;
import net.checkconsulting.assuranceiard.api.service.document.DemandeDocument;
import net.checkconsulting.assuranceiard.api.service.document.DocumentsGeneresService;
import net.checkconsulting.assuranceiard.api.service.document.MotifRegeneration;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * US-17, AC2 : après la signature d'un contrat habitation, crée l'attestation (RG2 : dès la signature), le mandat
 * SEPA et la fiche conseil du contrat (les conditions particulières sont créées juste avant, US-21), puis envoie
 * l'e-mail de confirmation avec le contrat signé, l'attestation, les conditions générales, le mandat SEPA et la fiche
 * conseil en pièces jointes. Après l'enregistrement de la signature, dans ses propres transactions : un échec ne remet
 * jamais la signature en cause (un PDF non produit est repris par la tâche de reprise de T-03).
 */
@Slf4j
@Component
public class ConfirmationHabitationALaSignature {

    static final String MOTIF = MotifRegeneration.SIGNATURE.name();
    /** Documents propres au contrat, créés à la signature. */
    static final List<TypeDocument> DOCUMENTS_DU_CONTRAT = List.of(TypeDocument.ATTESTATION,
            TypeDocument.MANDAT_SEPA, TypeDocument.FICHE_CONSEIL);
    /** AC2 : ordre des pièces jointes. */
    static final List<TypeDocument> PIECES_JOINTES = List.of(TypeDocument.CONDITIONS_PARTICULIERES,
            TypeDocument.ATTESTATION, TypeDocument.CONDITIONS_GENERALES, TypeDocument.MANDAT_SEPA,
            TypeDocument.FICHE_CONSEIL);
    private static final long COMMUN = 0L;

    private final DocumentRepository documents;
    private final DocumentsGeneresService service;
    private final EnvoiConfirmationHabitation envoi;
    private final TransactionTemplate nouvelleTransaction;

    public ConfirmationHabitationALaSignature(DocumentRepository documents, DocumentsGeneresService service,
            EnvoiConfirmationHabitation envoi, PlatformTransactionManager transactions) {
        this.documents = documents;
        this.service = service;
        this.envoi = envoi;
        this.nouvelleTransaction = new TransactionTemplate(transactions);
        this.nouvelleTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Programme documents et e-mail pour après l'enregistrement de la signature (tout de suite hors transaction). */
    @LogMetier
    public void confirmerApresSignature(long contratId, EnvoiConfirmationHabitation.Confirmation confirmation) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    confirmer(contratId, confirmation);
                }
            });
        } else {
            confirmer(contratId, confirmation);
        }
    }

    /** Crée les documents manquants puis envoie l'e-mail ; n'échoue jamais. */
    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    void confirmer(long contratId, EnvoiConfirmationHabitation.Confirmation confirmation) {
        for (TypeDocument type : DOCUMENTS_DU_CONTRAT) {
            creerSiAbsent(type, () -> documents.enVigueur(contratId, type.name(), ""),
                    DemandeDocument.duContrat(type, contratId, MOTIF));
        }
        creerSiAbsent(TypeDocument.CONDITIONS_GENERALES,
                () -> documents.enVigueur(COMMUN, TypeDocument.CONDITIONS_GENERALES.name(), DonneesContrat.HABITATION),
                DemandeDocument.commun(TypeDocument.CONDITIONS_GENERALES, DonneesContrat.HABITATION, MOTIF));
        try {
            envoi.envoyer(confirmation, piecesJointes(contratId));
        } catch (RuntimeException erreur) {
            log.warn("E-mail de confirmation habitation non envoyé : contrat={} ({})", contratId,
                    erreur.getClass().getSimpleName());
        }
    }

    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    private void creerSiAbsent(TypeDocument type, java.util.function.Supplier<Optional<Document>> existant,
            DemandeDocument demande) {
        try {
            nouvelleTransaction.executeWithoutResult(etat -> {
                if (existant.get().isEmpty()) {
                    service.generer(demande);
                }
            });
        } catch (RuntimeException erreur) {
            log.warn("Document non créé à la signature : type={} ({})", type, erreur.getClass().getSimpleName());
        }
    }

    /** Les PDF disponibles, dans l'ordre d'AC2 ; un document pas encore produit est simplement absent. */
    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    private List<GabaritCourriel.PieceJointe> piecesJointes(long contratId) {
        List<GabaritCourriel.PieceJointe> pieces = new ArrayList<>();
        for (TypeDocument type : PIECES_JOINTES) {
            Optional<Document> document = type == TypeDocument.CONDITIONS_GENERALES
                    ? documents.enVigueur(COMMUN, type.name(), DonneesContrat.HABITATION)
                    : documents.enVigueur(contratId, type.name(), "");
            document.filter(doc -> Boolean.TRUE.equals(doc.getStocke())).ifPresent(doc -> {
                try {
                    DocumentService.Fichier fichier = service.telecharger(doc.getId());
                    String nom = fichier.nom().endsWith(".pdf") ? fichier.nom() : fichier.nom() + ".pdf";
                    pieces.add(new GabaritCourriel.PieceJointe(nom, fichier.contenu()));
                } catch (RuntimeException erreur) {
                    log.warn("Pièce jointe ignorée : type={} ({})", type, erreur.getClass().getSimpleName());
                }
            });
        }
        return pieces;
    }
}
