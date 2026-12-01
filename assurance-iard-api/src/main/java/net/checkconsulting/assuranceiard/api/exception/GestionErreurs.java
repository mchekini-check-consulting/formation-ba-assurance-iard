package net.checkconsulting.assuranceiard.api.exception;

import feign.FeignException;
import net.checkconsulting.assuranceiard.api.dto.ErreurChampMoteur;
import net.checkconsulting.assuranceiard.api.exception.PropositionCgIntrouvableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@Slf4j
@RestControllerAdvice
public class GestionErreurs {

    private static final String PROP_MOTIF = "motif";

    @ExceptionHandler(EmailDejaUtiliseException.class)
    public ProblemDetail emailDejaUtilise(EmailDejaUtiliseException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(IdentifiantsIncorrectsException.class)
    public ProblemDetail identifiantsIncorrects(IdentifiantsIncorrectsException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, exception.getMessage());
    }

    @ExceptionHandler(CompteBloqueException.class)
    public ProblemDetail compteBloque(CompteBloqueException exception) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(HttpStatus.LOCKED, exception.getMessage());
        probleme.setProperty("bloqueJusquA", exception.getBloqueJusquA().toString());
        return probleme;
    }

    @ExceptionHandler(CodeIncorrectException.class)
    public ProblemDetail codeIncorrect(CodeIncorrectException exception) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, exception.getMessage());
        probleme.setProperty("essaisRestants", exception.getEssaisRestants());
        return probleme;
    }

    @ExceptionHandler(NouveauCodeRequisException.class)
    public ProblemDetail nouveauCodeRequis(NouveauCodeRequisException exception) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
        probleme.setProperty(PROP_MOTIF, exception.getMotif());
        return probleme;
    }

    @ExceptionHandler(VerificationInconnueException.class)
    public ProblemDetail verificationInconnue(VerificationInconnueException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(LienInvalideException.class)
    public ProblemDetail lienInvalide(LienInvalideException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.GONE, exception.getMessage());
    }

    @ExceptionHandler(SessionInvalideException.class)
    public ProblemDetail sessionInvalide(SessionInvalideException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, exception.getMessage());
    }

    @ExceptionHandler(InformationRefuseeException.class)
    public ProblemDetail informationRefusee(InformationRefuseeException exception) {
        ProblemDetail probleme =
                ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
        probleme.setProperty("champ", exception.getChamp());
        return probleme;
    }

    @ExceptionHandler(DevisInconnuException.class)
    public ProblemDetail devisInconnu(DevisInconnuException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(ContratInconnuException.class)
    public ProblemDetail contratInconnu(ContratInconnuException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    /** US-67, AC2 : aucune proposition CG en cours pour ce contrat (bannière non affichée ou déjà acceptée). */
    @ExceptionHandler(PropositionCgIntrouvableException.class)
    public ProblemDetail propositionCgIntrouvable(PropositionCgIntrouvableException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
    }

    /** US-21, RG2 : statut du contrat qui ne permet pas la rÃ©gÃ©nÃ©ration (RG3 d'US-18). */
    @ExceptionHandler(RegenerationImpossibleException.class)
    public ProblemDetail regenerationImpossible(RegenerationImpossibleException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
    }

    /** US-21 : rÃ©gÃ©nÃ©ration demandÃ©e alors qu'aucune donnÃ©e n'a changÃ©. */
    @ExceptionHandler(RegenerationInutileException.class)
    public ProblemDetail regenerationInutile(RegenerationInutileException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    /** US-21 : une rÃ©gÃ©nÃ©ration par minute et par contrat. */
    @ExceptionHandler(RegenerationTropRapprocheeException.class)
    public ProblemDetail regenerationTropRapprochee(RegenerationTropRapprocheeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, exception.getMessage());
    }

    /** US-22 : contrat en attente de signature, ou pÃ©riode postÃ©rieure Ã  la fin d'un contrat RÃ©siliÃ© ou RenoncÃ©. */
    @ExceptionHandler(FactureImpossibleException.class)
    public ProblemDetail factureImpossible(FactureImpossibleException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
    }

    /** US-23, AC6 : contrat qui n'est pas actif (Impayé, Suspendu, résilié...). */
    @ExceptionHandler(ModificationGarantiesImpossibleException.class)
    public ProblemDetail modificationGarantiesImpossible(ModificationGarantiesImpossibleException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
    }

    /** US-23 : aucune garantie changée, garantie obligatoire ou inconnue, case d'acceptation non cochée. */
    @ExceptionHandler(AvenantInvalideException.class)
    public ProblemDetail avenantInvalide(AvenantInvalideException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    /** US-23 : aucun avenant en attente (déjà accepté ou abandonné). */
    @ExceptionHandler(AvenantInconnuException.class)
    public ProblemDetail avenantInconnu(AvenantInconnuException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    /** US-22 : la date demandÃ©e n'est ni une Ã©chÃ©ance ni une annÃ©e de cotisation du contrat. */
    @ExceptionHandler(PeriodeFacturationInconnueException.class)
    public ProblemDetail periodeFacturationInconnue(PeriodeFacturationInconnueException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    /** US-24 : déclaration introuvable (ou brouillon expiré). */
    @ExceptionHandler(SinistreInconnuException.class)
    public ProblemDetail sinistreInconnu(SinistreInconnuException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    /** US-24, AC1 : contrat qui ne permet pas de déclarer en ligne. */
    @ExceptionHandler(DeclarationImpossibleException.class)
    public ProblemDetail declarationImpossible(DeclarationImpossibleException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
    }

    /** US-24 : réponse manquante ou invalide (message affiché tel quel). */
    @ExceptionHandler(DeclarationInvalideException.class)
    public ProblemDetail declarationInvalide(DeclarationInvalideException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    /** US-24 : déclaration déjà envoyée. */
    @ExceptionHandler(DeclarationDejaEnvoyeeException.class)
    public ProblemDetail declarationDejaEnvoyee(DeclarationDejaEnvoyeeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    /** US-24, AC15 : pièce refusée (format, taille, nombre). */
    @ExceptionHandler(PieceRefuseeException.class)
    public ProblemDetail pieceRefusee(PieceRefuseeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
    }

    /** US-24, AC16 : stockage des pièces indisponible. */
    @ExceptionHandler(StockageIndisponibleException.class)
    public ProblemDetail stockageIndisponible(StockageIndisponibleException exception) {
        log.warn("Stockage des pièces jointes indisponible");
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
    }

    @ExceptionHandler(MandatNonSigneException.class)
    public ProblemDetail mandatNonSigne(MandatNonSigneException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, exception.getMessage());
    }

    @ExceptionHandler(CodeSignatureIncorrectException.class)
    public ProblemDetail codeSignatureIncorrect(CodeSignatureIncorrectException exception) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, exception.getMessage());
        if (exception.getEssaisRestants() >= 0) {
            probleme.setProperty("essaisRestants", exception.getEssaisRestants());
        }
        return probleme;
    }

    @ExceptionHandler(CodeSignatureExpireException.class)
    public ProblemDetail codeSignatureExpire(CodeSignatureExpireException exception) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(HttpStatus.GONE, exception.getMessage());
        probleme.setProperty(PROP_MOTIF, "code-expire");
        return probleme;
    }

    @ExceptionHandler(CodeSignatureEpuiseException.class)
    public ProblemDetail codeSignatureEpuise(CodeSignatureEpuiseException exception) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
        probleme.setProperty(PROP_MOTIF, "essais-epuises");
        return probleme;
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail fichierTropGros(MaxUploadSizeExceededException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE, "Fichier trop volumineux.");
    }

    @ExceptionHandler(MoteurDonneesInvalidesException.class)
    public ProblemDetail moteurDonneesInvalides(MoteurDonneesInvalidesException exception) {
        log.warn("Tarif refusÃ© par le moteur : champs invalides={}", exception.getErreurs().stream().map(ErreurChampMoteur::champ).toList());
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
        probleme.setProperty("erreurs", exception.getErreurs());
        return probleme;
    }

    @ExceptionHandler(MoteurTarifInconnuException.class)
    public ProblemDetail moteurTarifInconnu(MoteurTarifInconnuException exception) {
        log.warn("Tarif inconnu du moteur");
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(MoteurTarifExpireException.class)
    public ProblemDetail moteurTarifExpire(MoteurTarifExpireException exception) {
        log.warn("Tarif expirÃ© auprÃ¨s du moteur");
        return ProblemDetail.forStatusAndDetail(HttpStatus.GONE, exception.getMessage());
    }

    @ExceptionHandler(MoteurIndisponibleException.class)
    public ProblemDetail moteurIndisponible(MoteurIndisponibleException exception) {
        log.error("Le moteur tarifaire a rÃ©pondu par une erreur");
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
    }

    @ExceptionHandler(FeignException.class)
    public ProblemDetail moteurInjoignable(FeignException exception) {
        log.error("Le moteur tarifaire ne rÃ©pond pas", exception);
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, MoteurIndisponibleException.MESSAGE);
    }

    @ExceptionHandler(TarifDevisIncoherentException.class)
    public ProblemDetail tarifDevisIncoherent(TarifDevisIncoherentException exception) {
        log.warn("Contrat ou devis refusÃ© : aucun tarif valable");
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler({DocumentInconnuException.class, ClientInconnuException.class, VehiculeIntrouvableException.class})
    public ProblemDetail introuvable(RuntimeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(DocumentIndisponibleException.class)
    public ProblemDetail documentIndisponible(DocumentIndisponibleException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    /** IA-241 : message lisible par le client, jamais d'erreur technique. */
    @ExceptionHandler(JustificatifPerduException.class)
    public ProblemDetail justificatifPerdu(JustificatifPerduException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.GONE, exception.getMessage());
    }

    @ExceptionHandler(JustificatifDisponibleException.class)
    public ProblemDetail justificatifDisponible(JustificatifDisponibleException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(DocumentAltereException.class)
    public ProblemDetail documentAltere(DocumentAltereException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, exception.getMessage());
    }

    @ExceptionHandler(AccesNonAutoriseException.class)
    public ProblemDetail accesNonAutorise(AccesNonAutoriseException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, exception.getMessage());
    }

    @ExceptionHandler(ProfilBloqueException.class)
    public ProblemDetail profilBloque(ProfilBloqueException exception) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, exception.getMessage());
        probleme.setProperty(PROP_MOTIF, exception.getMotif());
        return probleme;
    }
}

