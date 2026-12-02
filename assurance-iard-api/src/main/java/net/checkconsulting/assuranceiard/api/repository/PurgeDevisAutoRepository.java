package net.checkconsulting.assuranceiard.api.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-68 (RGPD) : suppression des devis auto sans contact depuis une date limite, avec les données personnelles liées
 * à eux seuls (fiche souscripteur, options, conducteur, véhicule, ligne de devis enregistré). Un devis devenu contrat
 * n'est jamais touché, et un véhicule ou un conducteur qui sert à un contrat ou à un autre devis est conservé.
 * « Dernier contact » : la plus récente des modifications du devis auto et de son devis enregistré, comme la purge des
 * devis habitation (date de dernier contact du client).
 */
@Repository
public class PurgeDevisAutoRepository {

    private static final int TAILLE_LOT = 500;
    private static final String IDS = "ids";
    private static final String CIBLES = """
            SELECT da.id FROM devis_auto da
            LEFT JOIN devis_enregistre de ON de.id = da.devis_id
            WHERE GREATEST(da.date_modification, COALESCE(de.date_dernier_contact, da.date_modification)) < :limite
              AND NOT EXISTS (SELECT 1 FROM contrat c
                              WHERE c.devis_auto_id = da.id OR (da.devis_id IS NOT NULL AND c.devis_id = da.devis_id))
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public PurgeDevisAutoRepository(JdbcTemplate jdbc) {
        this.jdbc = new NamedParameterJdbcTemplate(jdbc);
    }

    /** Supprime les devis auto sans contact depuis avant {@code limite} ; renvoie leur nombre. */
    @LogMetier
    @Transactional
    public int supprimerSansContactAvant(Instant limite) {
        List<Long> ids = jdbc.queryForList(CIBLES,
                new MapSqlParameterSource("limite", Timestamp.from(limite)), Long.class);
        for (int debut = 0; debut < ids.size(); debut += TAILLE_LOT) {
            supprimerLot(ids.subList(debut, Math.min(debut + TAILLE_LOT, ids.size())));
        }
        return ids.size();
    }

    private void supprimerLot(List<Long> ids) {
        MapSqlParameterSource cibles = new MapSqlParameterSource(IDS, ids);
        List<Map<String, Object>> liens = jdbc.queryForList(
                "SELECT devis_id, vehicule_id, conducteur_id FROM devis_auto WHERE id IN (:ids)", cibles);
        jdbc.update("DELETE FROM souscripteur_auto WHERE devis_auto_id IN (:ids)", cibles);
        jdbc.update("DELETE FROM devis_auto WHERE id IN (:ids)", cibles);
        supprimerDevisEnregistres(colonne(liens, "devis_id"));
        supprimerOrphelins("vehicule", colonne(liens, "vehicule_id"),
                "devis_auto da WHERE da.vehicule_id = t.id", "contrat c WHERE c.vehicule_id = t.id");
        supprimerOrphelins("conducteur", colonne(liens, "conducteur_id"),
                "devis_auto da WHERE da.conducteur_id = t.id", "contrat c WHERE c.conducteur_principal_id = t.id");
    }

    private void supprimerDevisEnregistres(List<Long> devis) {
        if (devis.isEmpty()) {
            return;
        }
        MapSqlParameterSource cibles = new MapSqlParameterSource(IDS, devis);
        jdbc.update("DELETE FROM devis_option WHERE devis_id IN (:ids)", cibles);
        jdbc.update("""
                DELETE FROM devis_enregistre t WHERE t.id IN (:ids) AND t.produit = 'AUTO'
                  AND NOT EXISTS (SELECT 1 FROM devis_auto da WHERE da.devis_id = t.id)
                  AND NOT EXISTS (SELECT 1 FROM contrat c WHERE c.devis_id = t.id)
                  AND NOT EXISTS (SELECT 1 FROM document d WHERE d.devis_id = t.id)""", cibles);
    }

    /** Supprime les lignes de la table qui ne servent plus à aucun devis ni contrat. */
    private void supprimerOrphelins(String table, List<Long> candidats, String usageDevis, String usageContrat) {
        if (candidats.isEmpty()) {
            return;
        }
        jdbc.update("DELETE FROM " + table + " t WHERE t.id IN (:ids) AND NOT EXISTS (SELECT 1 FROM " + usageDevis
                + ") AND NOT EXISTS (SELECT 1 FROM " + usageContrat + ")", new MapSqlParameterSource(IDS, candidats));
    }

    private static List<Long> colonne(List<Map<String, Object>> lignes, String nom) {
        return lignes.stream().map(ligne -> (Long) ligne.get(nom)).filter(Objects::nonNull).toList();
    }
}
