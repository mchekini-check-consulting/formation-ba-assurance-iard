package net.checkconsulting.moteurtarifaire.api.logging;

/**
 * Traduit un échec HTTP en une raison métier courte et lisible par un BA, à concaténer après l'action. Les 4xx
 * portent la raison la plus proche ; les 5xx portent toujours {@code "échec technique"} — jamais le message brut
 * de l'exception, qui pourrait contenir des données personnelles.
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
                    "HttpMessageNotReadableException", "ValidationException" ->
                "données invalides";
            case "TarifExpireException" -> "tarif expiré";
            case "GrilleIntrouvableException" -> "grille tarifaire introuvable";
            default -> null;
        };
    }

    private static String parStatut(int statut) {
        return switch (statut) {
            case 401, 403 -> "non autorisé";
            case 404 -> "ressource introuvable";
            case 409 -> "conflit";
            case 410 -> "ressource expirée";
            case 422 -> "règle métier non satisfaite";
            default -> "données invalides";
        };
    }
}
