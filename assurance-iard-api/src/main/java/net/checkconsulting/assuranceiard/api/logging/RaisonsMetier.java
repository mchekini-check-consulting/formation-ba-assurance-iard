package net.checkconsulting.assuranceiard.api.logging;

/**
 * Traduit un échec HTTP en une raison métier courte et lisible par un BA, à concaténer après l'action. Les 4xx
 * portent la raison la plus proche (code incorrect, devis introuvable, données invalides...) ; les 5xx portent
 * toujours {@code "échec technique"} — jamais le message brut de l'exception, qui pourrait contenir des données
 * personnelles.
 */
public final class RaisonsMetier {

    static final String ECHEC_TECHNIQUE = "échec technique";

    private RaisonsMetier() {
    }

    public static String pour(Throwable erreur, int statut) {
        if (statut >= 500) {
            return ECHEC_TECHNIQUE;
        }
        if (erreur != null) {
            String specifique = parException(erreur.getClass().getSimpleName());
            if (specifique != null) {
                return specifique;
            }
        }
        return parStatut(statut);
    }

    private static String parException(String nom) {
        return switch (nom) {
            case "MethodArgumentNotValidException", "ConstraintViolationException",
                    "HttpMessageNotReadableException", "ValidationException", "DeclarationInvalideException" ->
                "données invalides";
            case "DevisInconnuException", "DevisAutoInconnuException" -> "devis introuvable";
            case "ContratInconnuException" -> "contrat introuvable";
            case "SinistreInconnuException" -> "sinistre introuvable";
            case "CodeSignatureInvalideException", "CodeConnexionInvalideException" -> "code incorrect";
            case "SessionInvalideException", "AuthentificationException" -> "session invalide";
            case "DeclarationDejaEnvoyeeException" -> "déjà envoyé";
            case "DeclarationImpossibleException" -> "déclaration impossible sur ce contrat";
            default -> null;
        };
    }

    private static String parStatut(int statut) {
        return switch (statut) {
            case 401, 403 -> "non autorisé";
            case 404 -> "ressource introuvable";
            case 409 -> "conflit";
            case 422 -> "règle métier non satisfaite";
            case 429 -> "trop de requêtes";
            default -> "données invalides";
        };
    }
}
