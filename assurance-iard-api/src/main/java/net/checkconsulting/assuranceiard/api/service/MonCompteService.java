package net.checkconsulting.assuranceiard.api.service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.checkconsulting.assuranceiard.api.dto.MonCompteRequest;
import net.checkconsulting.assuranceiard.api.dto.MonCompteResponse;
import net.checkconsulting.assuranceiard.api.exception.SessionInvalideException;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.SouscripteurAuto;
import net.checkconsulting.assuranceiard.api.repository.CompteRepository;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.SouscripteurAutoRepository;
import net.checkconsulting.assuranceiard.api.service.document.MotifRegeneration;
import net.checkconsulting.assuranceiard.api.service.document.RegenerationContratService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * US-66 : consulter et modifier ses informations personnelles. Seul le compte de la session est lu et modifié (AC4).
 * <ol>
 *   <li>Dans une transaction : le compte, puis la fiche souscripteur des contrats auto en cours ou en attente de
 *       signature (décision PO).</li>
 *   <li>Après l'enregistrement (jamais au milieu), si la civilité, le prénom, le nom ou l'adresse ont changé : nouvelle
 *       version des conditions particulières de chaque contrat en cours, puis un seul e-mail (AC5,
 *       {@link ConditionsApresChangement}). Un échec ne remet pas en cause la modification.</li>
 * </ol>
 * RG4 : l'adresse du logement assuré d'un contrat et le mandat SEPA ne sont jamais modifiés. RG5 : journaux sans
 * données personnelles.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MonCompteService {

    private final SessionService sessions;
    private final CompteRepository comptes;
    private final ContratRepository contrats;
    private final SouscripteurAutoRepository souscripteurs;
    private final ConditionsApresChangement conditions;
    private final TransactionOperations transaction;

    /** Ce que l'enregistrement a fait : les informations enregistrées et les contrats à régénérer. */
    private record Enregistrement(MonCompteResponse informations, List<Long> aRegenerer) {
    }

    /**
     * AC1 : les informations enregistrées. Un compte encore sans adresse se voit proposer celle de sa dernière
     * souscription auto (décision PO) : elle n'est enregistrée qu'avec « Enregistrer ».
     */
    @LogMetier
    public MonCompteResponse lire(String authorization) {
        Compte compte = sessions.compteConnecte(authorization);
        if (compte.getAdresse() != null) {
            return reponse(compte);
        }
        return souscripteurs.findFirstByCompteIdOrderByDateModificationDescIdDesc(compte.getId())
                .map(fiche -> reponse(compte, fiche.getAdresse(), fiche.getCodePostal(), fiche.getVille()))
                .orElseGet(() -> reponse(compte));
    }

    /** AC2, AC5. La demande est déjà contrôlée (AC3). */
    @LogMetier
    public MonCompteResponse modifier(String authorization, MonCompteRequest demande) {
        String email = sessions.compteConnecte(authorization).getEmail();
        Enregistrement enregistrement = transaction.execute(etat -> enregistrer(email, demande));
        MonCompteResponse informations = enregistrement.informations();
        if (!enregistrement.aRegenerer().isEmpty()) {
            conditions.regenererEtEnvoyer(enregistrement.aRegenerer(), informations.email(), informations.prenom());
        }
        return informations;
    }

    private Enregistrement enregistrer(String email, MonCompteRequest demande) {
        // Compte verrouillé : deux enregistrements simultanés ne régénèrent pas deux fois les documents.
        Compte compte = comptes.findByEmail(email).orElseThrow(SessionInvalideException::new);
        boolean documentsConcernes = changeLesDocuments(compte, demande);
        if (!documentsConcernes && Objects.equals(compte.getTelephone(), demande.telephone())) {
            return new Enregistrement(reponse(compte), List.of());
        }

        compte.setCivilite(demande.civilite());
        compte.setPrenom(demande.prenom());
        compte.setNom(demande.nom());
        compte.setTelephone(demande.telephone());
        compte.setAdresse(demande.adresse());
        compte.setCodePostal(demande.codePostal());
        compte.setVille(demande.ville());
        comptes.save(compte);

        List<Contrat> sesContrats = contrats.duClient(compte);
        sesContrats.stream()
                .filter(MonCompteService::ficheSouscripteurAMettreAJour)
                .map(contrat -> souscripteurs.findByDevisAutoId(contrat.getDevisAutoId()))
                .flatMap(Optional::stream)
                .forEach(fiche -> reporter(fiche, demande, documentsConcernes));

        List<Long> aRegenerer = documentsConcernes ? sesContrats.stream()
                .filter(contrat -> RegenerationContratService.estRegenerable(contrat.getStatut(),
                        MotifRegeneration.COORDONNEES))
                .map(Contrat::getId)
                .sorted()
                .toList() : List.of();
        log.info("Informations personnelles modifiées : compte={}, contrats à régénérer={}", compte.getId(),
                aRegenerer.size());
        return new Enregistrement(reponse(compte), aRegenerer);
    }

    /** Ce qui figure sur les conditions particulières : civilité, prénom, nom, adresse (pas le téléphone). */
    private static boolean changeLesDocuments(Compte compte, MonCompteRequest demande) {
        return !Objects.equals(compte.getCivilite(), demande.civilite())
                || !Objects.equals(compte.getPrenom(), demande.prenom())
                || !Objects.equals(compte.getNom(), demande.nom())
                || !Objects.equals(compte.getAdresse(), demande.adresse())
                || !Objects.equals(compte.getCodePostal(), demande.codePostal())
                || !Objects.equals(compte.getVille(), demande.ville());
    }

    /**
     * Contrat auto en cours, ou en attente de signature (il sera signé avec les nouvelles informations). La fiche d'un
     * contrat Résilié ou Renoncé garde les informations d'origine.
     */
    private static boolean ficheSouscripteurAMettreAJour(Contrat contrat) {
        return Contrat.AUTO.equals(contrat.getProduit()) && contrat.getDevisAutoId() != null
                && !RegenerationContratService.STATUTS_HORS_VIGUEUR.contains(contrat.getStatut());
    }

    /** Un changement de téléphone seul ne touche que le téléphone de la fiche. */
    private void reporter(SouscripteurAuto fiche, MonCompteRequest demande, boolean toutReporter) {
        fiche.setTelephone(demande.telephone());
        if (toutReporter) {
            fiche.setCivilite(demande.civilite());
            fiche.setPrenom(demande.prenom());
            fiche.setNom(demande.nom());
            fiche.setAdresse(demande.adresse());
            fiche.setCodePostal(demande.codePostal());
            fiche.setVille(demande.ville());
        }
        souscripteurs.save(fiche);
    }

    private static MonCompteResponse reponse(Compte compte) {
        return reponse(compte, compte.getAdresse(), compte.getCodePostal(), compte.getVille());
    }

    private static MonCompteResponse reponse(Compte compte, String adresse, String codePostal, String ville) {
        return new MonCompteResponse(compte.getEmail(), compte.getDateNaissance(), compte.getCivilite(),
                compte.getPrenom(), compte.getNom(), compte.getTelephone(), adresse, codePostal, ville);
    }
}
