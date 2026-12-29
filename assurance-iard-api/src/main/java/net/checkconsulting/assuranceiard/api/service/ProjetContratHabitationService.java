package net.checkconsulting.assuranceiard.api.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.config.DocumentsProperties;
import net.checkconsulting.assuranceiard.api.exception.AccesNonAutoriseException;
import net.checkconsulting.assuranceiard.api.exception.DevisInconnuException;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DossierSouscriptionRepository;
import net.checkconsulting.assuranceiard.api.service.document.ContenuDocument;
import net.checkconsulting.assuranceiard.api.service.document.GabaritPdf;
import net.checkconsulting.assuranceiard.api.service.document.ModeleConditionsParticulieresHabitation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Génère le PDF des conditions particulières d'un contrat habitation <strong>avant signature</strong>
 * (statut EN_ATTENTE_DE_SIGNATURE), pour que le souscripteur puisse relire son projet de contrat
 * (même principe que {@link ProjetContratAutoService}). Le document n'est pas persisté (pas de nouvelle
 * version, pas de ligne dans {@code documents}). Il porte le bandeau « PROJET – Document non signé » et
 * un filigrane diagonal « PROJET ».
 *
 * <p>Aucun changement de statut n'est appliqué au contrat : la vraie V1 des CP reste créée à la
 * signature via {@code ConditionsParticulieresALaSignature.creerApresSignature}.
 */
@Service
@RequiredArgsConstructor
public class ProjetContratHabitationService {

    private static final String EN_ATTENTE = "EN_ATTENTE_DE_SIGNATURE";
    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    private final SessionService sessionService;
    private final DossierSouscriptionRepository dossierRepository;
    private final ContratRepository contratsRepo;
    private final ModeleConditionsParticulieresHabitation modeleCpHabitation;
    private final GabaritPdf gabarit;
    private final DocumentsProperties reglages;
    private final Clock horloge;

    /**
     * Génère à la volée le PDF du projet de conditions particulières pour le devis habitation donné.
     * Sécurité identique à {@code ContratService.obtenir} : session valide et dossier du compte connecté
     * (seul le propriétaire du devis l'obtient).
     *
     * @throws DevisInconnuException si le devis n'appartient pas au compte ou n'a pas de contrat.
     * @throws AccesNonAutoriseException si le contrat n'est pas (ou plus) en attente de signature.
     */
    @Transactional(readOnly = true)
    @LogMetier
    public byte[] genererProjet(UUID referenceDevis, String authorization) {
        Compte compte = sessionService.compteConnecte(authorization);
        DossierSouscription dossier = dossierRepository.findByCompteAndReferenceDevis(compte, referenceDevis)
                .orElseThrow(DevisInconnuException::new);
        Contrat contrat = contratsRepo.findByDossier(dossier)
                .orElseThrow(DevisInconnuException::new);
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

        ContenuDocument contenu = modeleCpHabitation.rediger(tempDoc)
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
