package net.checkconsulting.assuranceiard.api.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.checkconsulting.assuranceiard.api.config.DocumentsProperties;
import net.checkconsulting.assuranceiard.api.exception.AccesNonAutoriseException;
import net.checkconsulting.assuranceiard.api.exception.DevisInconnuException;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.service.document.ContenuDocument;
import net.checkconsulting.assuranceiard.api.service.document.GabaritPdf;
import net.checkconsulting.assuranceiard.api.service.document.ModeleConditionsParticulieresAuto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Génère le PDF des conditions particulières d'un contrat auto <strong>avant signature</strong>
 * (statut EN_ATTENTE_DE_SIGNATURE), pour que le souscripteur puisse relire son projet de contrat.
 * Le document n'est pas persisté (pas de nouvelle version, pas de ligne dans {@code documents}).
 * Il porte le bandeau « PROJET – Document non signé » et un filigrane diagonal « PROJET ».
 *
 * <p>Aucun changement de statut n'est appliqué au contrat : la vraie V1 des CP reste créée
 * à la signature via {@code ConditionsParticulieresALaSignature.creerApresSignature}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProjetContratAutoService {

    private static final String EN_ATTENTE = "EN_ATTENTE_DE_SIGNATURE";
    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    private final SessionService sessionService;
    private final ContratRepository contratsRepo;
    private final ModeleConditionsParticulieresAuto modeleCpAuto;
    private final GabaritPdf gabarit;
    private final DocumentsProperties reglages;
    private final Clock horloge;

    /**
     * Génère à la volée le PDF du projet de conditions particulières pour le devis auto donné.
     * Sécurité identique à {@code SignatureAutoService.obtenir} : session valide + compte propriétaire du contrat.
     *
     * @throws DevisInconnuException si aucun contrat n'est associé au devis.
     * @throws AccesNonAutoriseException si le compte connecté n'est pas le propriétaire du contrat ou si le
     *     contrat n'est pas en attente de signature.
     */
    @Transactional(readOnly = true)
    @LogMetier
    public byte[] genererProjet(Long devisAutoId, String authorization) {
        Compte compte = sessionService.compteConnecte(authorization);
        Contrat contrat = contratsRepo.findByDevisAutoId(devisAutoId)
                .orElseThrow(DevisInconnuException::new);
        if (contrat.getCompte() == null || !compte.getId().equals(contrat.getCompte().getId())) {
            throw new AccesNonAutoriseException();
        }
        if (!EN_ATTENTE.equals(contrat.getStatut())) {
            // Après signature, le vrai PDF des CP persistées est disponible via /documents-contrat/{id}.
            throw new AccesNonAutoriseException();
        }

        // Document temporaire pour alimenter le modèle (contratId pour retrouver les données du contrat).
        Document tempDoc = new Document();
        tempDoc.setType(TypeDocument.CONDITIONS_PARTICULIERES.name());
        tempDoc.setContratId(contrat.getId());
        tempDoc.setReference("");
        tempDoc.setVersion(1);

        ContenuDocument contenu = modeleCpAuto.rediger(tempDoc)
                .avec(sectionAssureur())
                .commeProjet();
        GabaritPdf.Pied pied = new GabaritPdf.Pied(
                TypeDocument.CONDITIONS_PARTICULIERES.libelle(),
                contrat.getNumero(),
                1,
                LocalDate.ofInstant(Instant.now(horloge), FRANCE));
        return gabarit.rendre(contenu, pied, Instant.now(horloge));
    }

    private ContenuDocument.Section sectionAssureur() {
        DocumentsProperties.Assureur assureur = reglages.assureur();
        return new ContenuDocument.Section("Votre assureur",
                assureur.nom(),
                assureur.adresse(),
                assureur.immatriculation(),
                assureur.controle());
    }
}
