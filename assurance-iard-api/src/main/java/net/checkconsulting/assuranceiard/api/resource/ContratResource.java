package net.checkconsulting.assuranceiard.api.resource;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.dto.ContratResponse;
import net.checkconsulting.assuranceiard.api.dto.ContratResumeResponse;
import net.checkconsulting.assuranceiard.api.dto.DemandeFactureRequest;
import net.checkconsulting.assuranceiard.api.dto.EnvoyerCodeSignatureResponse;
import net.checkconsulting.assuranceiard.api.dto.FactureGenereeResponse;
import net.checkconsulting.assuranceiard.api.dto.FicheContratResponse;
import net.checkconsulting.assuranceiard.api.dto.GenerationContratRequest;
import net.checkconsulting.assuranceiard.api.dto.RegenerationResponse;
import net.checkconsulting.assuranceiard.api.dto.SignatureContratRequest;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.model.Droit;
import net.checkconsulting.assuranceiard.api.model.Rubrique;
import net.checkconsulting.assuranceiard.api.securite.Acces;
import net.checkconsulting.assuranceiard.api.securite.TypeRessource;
import net.checkconsulting.assuranceiard.api.service.ContratService;
import net.checkconsulting.assuranceiard.api.service.EspaceClientService;
import net.checkconsulting.assuranceiard.api.service.ProjetContratHabitationService;
import net.checkconsulting.assuranceiard.api.service.PropositionCgService;
import net.checkconsulting.assuranceiard.api.service.document.RegenerationContratService;
import net.checkconsulting.assuranceiard.api.service.facture.FactureService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ContratResource {

    private final ContratService contratService;
    private final EspaceClientService espaceClientService;
    private final RegenerationContratService regenerationService;
    private final FactureService factureService;
    private final PropositionCgService propositionCgService;
    private final ProjetContratHabitationService projetContratHabitationService;

    @PostMapping("/devis/contrat")
    @Acces(rubrique = Rubrique.SOUSCRIPTION, droit = Droit.CREER,
            ressource = TypeRessource.SOUSCRIPTION, identifiant = "demande.referenceDevis")
    @LogMetier(action = "Génération du contrat habitation",
            champs = {"demande.typeLogement", "demande.surface", "demande.franchise"})
    public ContratResponse generer(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @Valid @RequestBody GenerationContratRequest demande) {
        return contratService.generer(authorization, demande);
    }

    /** US-04, AC1 / US-18 : les contrats habitation et auto du client connecté, et seulement les siens. */
    @GetMapping("/contrats")
    @Acces(rubrique = Rubrique.CONTRATS, droit = Droit.CONSULTER)
    @LogMetier(action = "Consultation de mes contrats : {resultat.taille|contrat}")
    public List<ContratResumeResponse> lister(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return espaceClientService.contrats(authorization);
    }

    /** US-18, AC3 : fiche d'un contrat par son numéro ; le contrat d'un autre client est refusé (AC7). */
    @GetMapping("/contrats/{numero}")
    @Acces(rubrique = Rubrique.CONTRATS, droit = Droit.CONSULTER,
            ressource = TypeRessource.CONTRAT_NUMERO, identifiant = "numero")
    @LogMetier(action = "Consultation de la fiche contrat : contrat n°{numero}")
    public FicheContratResponse fiche(@PathVariable String numero) {
        return espaceClientService.fiche(numero);
    }

    /**
     * US-21, AC1 : régénère les conditions particulières (nouvelle version, PDF envoyé par e-mail). Droit
     * DOCUMENTS/CREER ; seul le propriétaire du contrat peut le faire, un refus est tracé dans acces_refuse (US-04).
     * 422 si le contrat est Suspendu, pas encore signé, Résilié ou Renoncé (RG2), 409 si aucune donnée n'a changé depuis la
     * version en vigueur, 429 si une régénération date de moins d'une minute.
     */
    @PostMapping("/contrats/{numero}/conditions-particulieres")
    @Acces(rubrique = Rubrique.DOCUMENTS, droit = Droit.CREER,
            ressource = TypeRessource.CONTRAT_NUMERO, identifiant = "numero")
    @LogMetier(action = "Régénération des conditions particulières : contrat n°{numero}")
    public RegenerationResponse regenerer(@PathVariable String numero) {
        return regenerationService.regenererALaDemandeDuClient(numero);
    }

    /**
     * US-22, AC2 : génère la facture PDF d'une échéance ou d'une année de cotisation (ou renvoie celle déjà générée
     * pour cette période). Droit DOCUMENTS/CREER ; seul le propriétaire du contrat peut le faire, un refus est tracé
     * dans acces_refuse (US-04). 404 si la date n'est ni une échéance ni une année du contrat, 422 si le contrat est en
     * attente de signature ou si la période commence après la fin d'un contrat Résilié ou Renoncé.
     */
    @PostMapping("/contrats/{numero}/factures")
    @Acces(rubrique = Rubrique.DOCUMENTS, droit = Droit.CREER,
            ressource = TypeRessource.CONTRAT_NUMERO, identifiant = "numero")
    @LogMetier(action = "Génération d'une facture : contrat n°{numero}")
    public FactureGenereeResponse genererFacture(@PathVariable String numero,
            @Valid @RequestBody DemandeFactureRequest demande) {
        return factureService.generer(numero, demande);
    }

    @GetMapping("/devis/contrat/{referenceDevis}")
    @Acces(rubrique = Rubrique.CONTRATS, droit = Droit.CONSULTER,
            ressource = TypeRessource.CONTRAT, identifiant = "referenceDevis")
    @LogMetier(action = "Chargement du contrat pour signature : devis n°{referenceDevis}")
    public ContratResponse obtenir(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable UUID referenceDevis) {
        return contratService.obtenir(authorization, referenceDevis);
    }

    /**
     * Projet de contrat habitation avant signature (comme {@code /devis/auto/{id}/contrat/projet-pdf}) :
     * PDF des conditions particulières avec le bandeau « PROJET – Document non signé » et un filigrane
     * diagonal « PROJET ». Il n'est pas persisté : la V1 officielle reste créée à la signature.
     */
    @GetMapping("/devis/contrat/{referenceDevis}/projet-pdf")
    @Acces(rubrique = Rubrique.CONTRATS, droit = Droit.CONSULTER,
            ressource = TypeRessource.CONTRAT, identifiant = "referenceDevis")
    @LogMetier(action = "Génération du projet de contrat habitation : devis n°{referenceDevis}")
    public ResponseEntity<byte[]> projetContratPdf(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable UUID referenceDevis) {
        byte[] pdf = projetContratHabitationService.genererProjet(referenceDevis, authorization);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename("projet-contrat-habitation.pdf").build().toString())
                .body(pdf);
    }

    @PostMapping("/devis/contrat/{referenceDevis}/signature/code")
    @Acces(rubrique = Rubrique.SOUSCRIPTION, droit = Droit.CREER,
            ressource = TypeRessource.CONTRAT, identifiant = "referenceDevis")
    @LogMetier(action = "Envoi du code de signature habitation : devis n°{referenceDevis}")
    public EnvoyerCodeSignatureResponse envoyerCode(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable UUID referenceDevis) {
        return contratService.envoyerCode(authorization, referenceDevis);
    }

    @PostMapping("/devis/contrat/{referenceDevis}/signature/code/renvoyer")
    @Acces(rubrique = Rubrique.SOUSCRIPTION, droit = Droit.CREER,
            ressource = TypeRessource.CONTRAT, identifiant = "referenceDevis")
    @LogMetier(action = "Renvoi du code de signature habitation : devis n°{referenceDevis}")
    public EnvoyerCodeSignatureResponse renvoyerCode(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable UUID referenceDevis) {
        return contratService.renvoyerCode(authorization, referenceDevis);
    }

    /**
     * US-67, AC2 : acceptation des nouvelles conditions générales par le client. Régénère les CP avec le motif
     * CONDITIONS_GENERALES, envoie un e-mail de confirmation (CP + CG). 404 si le contrat est inconnu, 422 si
     * aucune proposition n'est en cours pour ce contrat.
     */
    @PostMapping("/contrats/{numero}/accepter-conditions-generales")
    @Acces(rubrique = Rubrique.CONTRATS, droit = Droit.MODIFIER,
            ressource = TypeRessource.CONTRAT_NUMERO, identifiant = "numero")
    @LogMetier(action = "Acceptation des nouvelles CG : contrat n°{numero}")
    public RegenerationResponse accepterConditionsGenerales(@PathVariable String numero) {
        return propositionCgService.accepter(numero);
    }

    @PostMapping("/devis/contrat/{referenceDevis}/signature")
    @Acces(rubrique = Rubrique.SOUSCRIPTION, droit = Droit.CREER,
            ressource = TypeRessource.CONTRAT, identifiant = "referenceDevis")
    @LogMetier(action = "Signature du contrat habitation : devis n°{referenceDevis} signé")
    public ContratResponse signer(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable UUID referenceDevis,
            @Valid @RequestBody SignatureContratRequest demande) {
        return contratService.signer(authorization, referenceDevis, demande);
    }
}
