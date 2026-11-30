package net.checkconsulting.assuranceiard.api.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.dto.IdentiteResponse;
import net.checkconsulting.assuranceiard.api.dto.InformationsRequest;
import net.checkconsulting.assuranceiard.api.exception.DevisInconnuException;
import net.checkconsulting.assuranceiard.api.exception.InformationRefuseeException;
import net.checkconsulting.assuranceiard.api.mapper.CompteMapper;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.model.Justificatif;
import net.checkconsulting.assuranceiard.api.repository.DossierSouscriptionRepository;
import net.checkconsulting.assuranceiard.api.repository.JustificatifRepository;
import net.checkconsulting.assuranceiard.api.repository.RecommandationDevisRepository;
import net.checkconsulting.assuranceiard.api.service.ControleJustificatif.FichierControle;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * US-13 : identité du client, colocataires et justificatifs. Aucune vérification réelle des documents. IA-241 : les
 * fichiers sont rangés en base, dans la même transaction que le dossier (rien ne reste derrière un échec).
 */
@Service
@RequiredArgsConstructor
public class InformationsService {

    public static final String CHAMP_PIECE_IDENTITE = "pieceIdentite";
    public static final String CHAMP_JUSTIFICATIF_DOMICILE = "justificatifDomicile";

    private static final int AGE_MAJORITE = 18;
    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    private final SessionService sessionService;
    private final CompteMapper compteMapper;
    private final RecommandationDevisRepository recommandationRepository;
    private final DossierSouscriptionRepository dossierRepository;
    private final JustificatifRepository justificatifRepository;
    private final StockageJustificatifs stockage;
    private final Clock horloge;

    @Transactional
    public IdentiteResponse lire(String authorization) {
        return compteMapper.versIdentite(sessionService.compteConnecte(authorization));
    }

    @Transactional
    public void enregistrer(
            String authorization, InformationsRequest demande, MultipartFile pieceIdentite, MultipartFile domicile) {
        Compte compte = sessionService.compteConnecte(authorization);
        verifierMajeur(demande.dateNaissance());
        FichierControle fichierIdentite = ControleJustificatif.controler(CHAMP_PIECE_IDENTITE, pieceIdentite);
        FichierControle fichierDomicile = ControleJustificatif.controler(CHAMP_JUSTIFICATIF_DOMICILE, domicile);
        recommandationRepository.findByReference(demande.referenceDevis()).orElseThrow(DevisInconnuException::new);

        mettreAJourIdentite(compte, demande);
        DossierSouscription dossier = enregistrerDossier(compte, demande);
        enregistrerFichier(dossier, "identite", demande.typePieceIdentite(), fichierIdentite);
        enregistrerFichier(dossier, "domicile", demande.typeJustificatifDomicile(), fichierDomicile);
    }

    // RG1 : majeur le jour même de ses 18 ans
    private void verifierMajeur(LocalDate dateNaissance) {
        LocalDate aujourdhui = LocalDate.ofInstant(horloge.instant(), FRANCE);
        if (Period.between(dateNaissance, aujourdhui).getYears() < AGE_MAJORITE) {
            throw new InformationRefuseeException("dateNaissance", "Vous devez avoir au moins 18 ans.");
        }
    }

    private void mettreAJourIdentite(Compte compte, InformationsRequest demande) {
        compte.setCivilite(demande.civilite());
        compte.setNom(demande.nom().trim());
        compte.setPrenom(demande.prenom().trim());
        compte.setDateNaissance(demande.dateNaissance());
        compte.setTelephone(demande.telephone());
    }

    private DossierSouscription enregistrerDossier(Compte compte, InformationsRequest demande) {
        DossierSouscription dossier = dossierRepository
                .findByCompteAndReferenceDevis(compte, demande.referenceDevis())
                .orElseGet(DossierSouscription::new);
        dossier.setCompte(compte);
        dossier.setReferenceDevis(demande.referenceDevis());
        dossier.setColocataires(demande.colocataires().stream().map(String::trim).toList());
        dossier.setDateCreation(horloge.instant());
        return dossierRepository.save(dossier);
    }

    // Un nouveau dépôt remplace le précédent dans le même dossier, fichier compris
    private void enregistrerFichier(
            DossierSouscription dossier, String categorie, String typeDocument, FichierControle fichier) {
        Justificatif justificatif = justificatifRepository.findByDossierAndCategorie(dossier, categorie)
                .orElseGet(Justificatif::new);
        justificatif.setDossier(dossier);
        justificatif.setCategorie(categorie);
        justificatif.setTypeDocument(typeDocument);
        justificatif.setNomFichier(fichier.nom());
        justificatif.setTypeFichier(fichier.type());
        justificatif.setTaille(fichier.contenu().length);
        if (justificatif.getCleStockage() == null) {
            justificatif.setCleStockage(StockageJustificatifs.PREFIXE_CLE);
        }
        stockage.stocker(justificatifRepository.saveAndFlush(justificatif), fichier.contenu());
    }
}
