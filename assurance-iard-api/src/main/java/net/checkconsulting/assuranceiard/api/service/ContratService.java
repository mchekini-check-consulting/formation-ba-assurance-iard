package net.checkconsulting.assuranceiard.api.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.checkconsulting.assuranceiard.api.config.ConnexionProperties;
import net.checkconsulting.assuranceiard.api.dto.ContratResponse;
import net.checkconsulting.assuranceiard.api.dto.DonneesContrat;
import net.checkconsulting.assuranceiard.api.dto.EnvoyerCodeSignatureResponse;
import net.checkconsulting.assuranceiard.api.dto.GenerationContratRequest;
import net.checkconsulting.assuranceiard.api.dto.SignatureContratRequest;
import net.checkconsulting.assuranceiard.api.dto.TarifResponse;
import net.checkconsulting.assuranceiard.api.exception.CodeSignatureEpuiseException;
import net.checkconsulting.assuranceiard.api.exception.CodeSignatureIncorrectException;
import net.checkconsulting.assuranceiard.api.exception.DevisInconnuException;
import net.checkconsulting.assuranceiard.api.exception.MandatNonSigneException;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.model.MandatSepa;
import net.checkconsulting.assuranceiard.api.model.Profil;
import net.checkconsulting.assuranceiard.api.model.RecommandationDevis;
import net.checkconsulting.assuranceiard.api.model.TarifDevis;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DocumentRepository;
import net.checkconsulting.assuranceiard.api.repository.DossierSouscriptionRepository;
import net.checkconsulting.assuranceiard.api.repository.MandatSepaRepository;
import net.checkconsulting.assuranceiard.api.repository.RecommandationDevisRepository;
import net.checkconsulting.assuranceiard.api.repository.TarifDevisRepository;
import net.checkconsulting.assuranceiard.api.service.document.ConditionsParticulieresALaSignature;
import net.checkconsulting.assuranceiard.api.service.prelevement.EcheancierALaSignature;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** US-15 : génère le contrat à l'issue de la souscription et permet de le relire. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ContratService {

    private static final String STATUT_EN_ATTENTE = "EN_ATTENTE_DE_SIGNATURE";
    private static final String STATUT_ACTIF = "ACTIF";
    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");
    private static final int DELAI_RENONCIATION_JOURS = 14;
    private static final String PAGE_CONTRATS = "/espace-client/contrats/";
    /** US-17, AC2 : documents du contrat affichés sur la confirmation. */
    private static final List<String> DOCUMENTS_CONFIRMATION = List.of(TypeDocument.CONDITIONS_PARTICULIERES.name(),
            TypeDocument.ATTESTATION.name(), TypeDocument.MANDAT_SEPA.name(), TypeDocument.FICHE_CONSEIL.name());

    private final SessionService sessionService;
    private final DossierSouscriptionRepository dossierRepository;
    private final ContratRepository contratRepository;
    private final MandatSepaRepository mandatRepository;
    private final RecommandationDevisRepository recommandationRepository;
    private final TarifDevisService tarifDevisService;
    private final TarifDevisRepository tarifDevisRepository;
    private final CodeSignatureContratService codeSignatureService;
    private final ConditionsParticulieresALaSignature conditionsParticulieres;
    private final ConfirmationHabitationALaSignature confirmation;
    private final DocumentRepository documentRepository;
    private final ConnexionProperties proprietes;
    private final Clock horloge;
    private final EcheancierALaSignature echeancierALaSignature;

    /** Idempotent : renvoie le contrat existant si déjà généré pour ce dossier. */
    @LogMetier(champs = {"demande.typeLogement", "demande.surface", "demande.franchise"})
    @Transactional
    public ContratResponse generer(String authorization, GenerationContratRequest demande) {
        DossierSouscription dossier = dossierDuClient(authorization, demande.referenceDevis());

        return contratRepository.findByDossier(dossier)
                .map(existant -> construireReponse(existant, dossier))
                .orElseGet(() -> creerEtRepondre(dossier, demande));
    }

    @Transactional(readOnly = true)
    public ContratResponse obtenir(String authorization, UUID referenceDevis) {
        DossierSouscription dossier = dossierDuClient(authorization, referenceDevis);
        Contrat contrat = contratRepository.findByDossier(dossier)
                .orElseThrow(DevisInconnuException::new);
        return construireReponse(contrat, dossier);
    }

    @Transactional
    public EnvoyerCodeSignatureResponse envoyerCode(String authorization, UUID referenceDevis) {
        DossierSouscription dossier = dossierDuClient(authorization, referenceDevis);
        Contrat contrat = contratRepository.findByDossier(dossier)
                .orElseThrow(DevisInconnuException::new);
        String emailMasque = codeSignatureService.envoyer(contrat);
        return new EnvoyerCodeSignatureResponse(emailMasque);
    }

    @Transactional
    public EnvoyerCodeSignatureResponse renvoyerCode(String authorization, UUID referenceDevis) {
        DossierSouscription dossier = dossierDuClient(authorization, referenceDevis);
        Contrat contrat = contratRepository.findByDossier(dossier)
                .orElseThrow(DevisInconnuException::new);
        String emailMasque = codeSignatureService.renvoyer(contrat);
        return new EnvoyerCodeSignatureResponse(emailMasque);
    }

    @LogMetier(champs = {"resultat.statut"})
    @Transactional(noRollbackFor = {CodeSignatureIncorrectException.class, CodeSignatureEpuiseException.class})
    public ContratResponse signer(String authorization, UUID referenceDevis, SignatureContratRequest demande) {
        DossierSouscription dossier = dossierDuClient(authorization, referenceDevis);
        Contrat contrat = contratRepository.findByDossier(dossier)
                .orElseThrow(DevisInconnuException::new);
        codeSignatureService.verifier(contrat, demande.code());
        Instant signature = horloge.instant();
        contrat.setStatut(STATUT_ACTIF);
        // US-17 : date juridique de la signature (renonciation) et point de départ des relances de pièces.
        contrat.setSigneLe(signature);
        contrat.setDateDepartRelances(signature);
        contrat = contratRepository.save(contrat);
        Compte compte = dossier.getCompte();
        devenirAssure(compte);
        // US-21, AC4 : V1 des conditions particulières, créée après l'enregistrement de la signature (sans la bloquer).
        conditionsParticulieres.creerApresSignature(contrat.getId());
        // US-64, AC1 : échéances enregistrées et échéancier envoyé, après la signature.
        echeancierALaSignature.apresSignature(contrat.getId());
        // US-17, AC2 : attestation, mandat SEPA, fiche conseil, puis e-mail de confirmation avec les documents.
        confirmation.confirmerApresSignature(contrat.getId(), new EnvoiConfirmationHabitation.Confirmation(
                compte.getEmail(), compte.getPrenom(), contrat.getNumero(), contrat.getDateEffet(),
                dateLimiteRenonciation(signature), Boolean.TRUE.equals(contrat.getResiliationHamon()),
                proprietes.urlFrontend() + PAGE_CONTRATS + contrat.getNumero()));
        return construireReponse(contrat, dossier);
    }

    /** US-17, RG1 : 14 jours calendaires à compter de la signature (article L112-2-1 du Code des assurances). */
    static LocalDate dateLimiteRenonciation(Instant signature) {
        return LocalDate.ofInstant(signature, FRANCE).plusDays(DELAI_RENONCIATION_JOURS);
    }

    /** US-04 : un prospect qui signe son contrat devient assuré (les droits de l'US-02 suivent son nouveau profil). */
    private void devenirAssure(Compte compte) {
        if (compte.getProfil() == Profil.PROSPECT) {
            compte.setProfil(Profil.ASSURE);
            log.info("Profil mis à jour après signature : profil={}", Profil.ASSURE);
        }
    }

    private ContratResponse creerEtRepondre(DossierSouscription dossier, GenerationContratRequest demande) {
        MandatSepa mandat = mandatRepository.findByDossier(dossier)
                .filter(m -> m.getDateSignature() != null)
                .orElseThrow(MandatNonSigneException::new);

        TarifResponse.Detail tarif = tarifDevisService.cotisationDuContrat(demande);
        BigDecimal mensuelle = tarif.totalMensuel().setScale(2, RoundingMode.HALF_UP);
        BigDecimal annuelle = tarif.totalAnnuel().setScale(2, RoundingMode.HALF_UP);

        Contrat contrat = new Contrat();
        contrat.setDossier(dossier);
        contrat.setNumero(genererNumero());
        contrat.setStatut(STATUT_EN_ATTENTE);
        contrat.setAdresseLogement(demande.adresseLogement());
        contrat.setCodePostal(demande.codePostal());
        contrat.setVille(demande.ville());
        contrat.setTypeLogement(demande.typeLogement());
        contrat.setSurface(demande.surface());
        contrat.setFranchise(BigDecimal.valueOf(demande.franchise()));
        contrat.setCotisationMensuelle(mensuelle);
        contrat.setCotisationAnnuelle(annuelle);
        contrat.setResiliationHamon(demande.resiliationHamon());
        contrat.setDateEffet(mandat.getDateDebut());
        contrat.setDateCreation(horloge.instant());

        contrat = contratRepository.save(contrat);
        log.info("Contrat généré au prix du moteur : numero={}", contrat.getNumero());
        return construireReponse(contrat, dossier);
    }

    private ContratResponse construireReponse(Contrat contrat, DossierSouscription dossier) {
        Compte compte = dossier.getCompte();
        RecommandationDevis recommandation = recommandationRepository
                .findByReference(dossier.getReferenceDevis())
                .orElseThrow(DevisInconnuException::new);
        MandatSepa mandat = mandatRepository.findByDossier(dossier)
                .orElseThrow(DevisInconnuException::new);
        Optional<TarifDevis> tarif = tarifDevisRepository.findByReferenceDevis(dossier.getReferenceDevis());
        String formule = tarif.map(TarifDevis::getFormule).orElse(recommandation.getFormule());
        List<String> options = tarif.map(TarifDevis::getOptions).orElse(recommandation.getOptions());
        LocalDate dateSignature = contrat.getSigneLe() == null ? null
                : LocalDate.ofInstant(contrat.getSigneLe(), FRANCE);
        List<Document> documents = contrat.getId() == null ? List.of()
                : documentRepository.enVigueurDuContrat(contrat.getId(), DOCUMENTS_CONFIRMATION);

        return new ContratResponse(
                contrat.getNumero(),
                contrat.getStatut(),
                compte.getCivilite(),
                compte.getPrenom(),
                compte.getNom(),
                compte.getTelephone(),
                contrat.getAdresseLogement(),
                contrat.getCodePostal(),
                contrat.getVille(),
                contrat.getTypeLogement(),
                contrat.getSurface(),
                formule,
                options,
                contrat.getFranchise().intValue(),
                contrat.getCotisationMensuelle(),
                contrat.getCotisationAnnuelle(),
                mandat.getJourPrelevement(),
                mandat.getIbanFin(),
                mandat.getRum(),
                mandat.getDatePremierPrelevement(),
                contrat.getDateEffet(),
                contrat.getResiliationHamon(),
                LocalDate.ofInstant(contrat.getDateCreation(), FRANCE),
                dateSignature,
                contrat.getSigneLe() == null ? null : dateLimiteRenonciation(contrat.getSigneLe()),
                new ContratResponse.Documents(
                        idDocument(documents, TypeDocument.CONDITIONS_PARTICULIERES),
                        idDocument(documents, TypeDocument.ATTESTATION),
                        documentRepository.enVigueur(0L, TypeDocument.CONDITIONS_GENERALES.name(),
                                DonneesContrat.HABITATION).map(Document::getId).orElse(null),
                        idDocument(documents, TypeDocument.MANDAT_SEPA),
                        idDocument(documents, TypeDocument.FICHE_CONSEIL)));
    }

    private static Long idDocument(List<Document> documents, TypeDocument type) {
        return documents.stream().filter(document -> type.name().equals(document.getType()))
                .map(Document::getId).findFirst().orElse(null);
    }

    private DossierSouscription dossierDuClient(String authorization, UUID referenceDevis) {
        Compte compte = sessionService.compteConnecte(authorization);
        return dossierRepository.findByCompteAndReferenceDevis(compte, referenceDevis)
                .orElseThrow(DevisInconnuException::new);
    }

    // RG1 : AE-année-6chiffres, ex. AE-2026-000001
    private String genererNumero() {
        int annee = LocalDate.ofInstant(horloge.instant(), FRANCE).getYear();
        String prefixe = "AE-" + annee;
        long numero = contratRepository.prochainNumeroAnnee(prefixe);
        return prefixe + "-" + String.format("%06d", numero);
    }
}
