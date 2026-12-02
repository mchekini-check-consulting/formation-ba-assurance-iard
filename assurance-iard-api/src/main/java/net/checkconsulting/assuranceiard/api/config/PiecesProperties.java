package net.checkconsulting.assuranceiard.api.config;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * US-69 : catalogue des pièces justificatives attendues par produit (catégorie → libellé affiché au client).
 * L'ordre YAML est préservé (LinkedHashMap) : c'est l'ordre d'affichage dans « Mes documents ».
 * RG5 : la clé "releve_info" est filtrée côté service si conducteur.anneesAssurance est null ou 0.
 */
@ConfigurationProperties("assurance.pieces")
public record PiecesProperties(Map<String, String> auto) {

    /** Clé de la pièce soumise à RG5 (attendue uniquement si ancienneté > 0). */
    public static final String RELEVE_INFO = "releve_info";
}
