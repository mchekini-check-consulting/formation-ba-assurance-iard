package net.checkconsulting.assuranceiard.api.repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** US-65 : listes de travail du batch d'impayés (verrous et requêtes complexes). */
@Repository
@RequiredArgsConstructor
public class SuiviImpayesRepository {

    private final JdbcTemplate jdbc;

    /** Verrou jusqu'à la fin de la transaction. */
    public void verrouillerContrat(long contratId) {
        jdbc.queryForList("SELECT id FROM contrat WHERE id = ? FOR UPDATE", Long.class, contratId);
    }

    public void verrouillerProcedure(long procedureId) {
        jdbc.queryForList("SELECT id FROM procedure_impaye WHERE id = ? FOR UPDATE", Long.class, procedureId);
    }

    /** Contrats IMPAYÉ sans procédure active : à relancer. */
    public List<Long> contratsImpayesSansProcedure() {
        return jdbc.queryForList("""
                SELECT c.id FROM contrat c
                WHERE c.statut = 'IMPAYE'
                  AND NOT EXISTS (
                      SELECT 1 FROM procedure_impaye pi
                      WHERE pi.contrat_id = c.id
                        AND pi.resiliation_le IS NULL AND pi.regularisee_le IS NULL)
                ORDER BY c.id""", Long.class);
    }

    /** Montant dû = somme des échéances IMPAYÉE du contrat. */
    public Optional<BigDecimal> montantDu(long contratId) {
        BigDecimal somme = jdbc.queryForObject(
                "SELECT COALESCE(SUM(montant_ttc), 0) FROM echeance WHERE contrat_id = ? AND statut = 'IMPAYEE'",
                BigDecimal.class, contratId);
        return Optional.ofNullable(somme).filter(s -> s.compareTo(BigDecimal.ZERO) > 0);
    }

    /** Date de la plus ancienne échéance IMPAYÉE du contrat (pour le délai L113-3). */
    public Optional<LocalDate> premiereEcheanceImpayee(long contratId) {
        return jdbc.query(
                "SELECT MIN(date_echeance) FROM echeance WHERE contrat_id = ? AND statut = 'IMPAYEE'",
                (rs, i) -> rs.getDate(1) == null ? null : rs.getDate(1).toLocalDate(),
                contratId).stream().filter(d -> d != null).findFirst();
    }

    /**
     * Procédures actives prêtes pour la mise en demeure :
     * relance envoyée, pas aujourd'hui, 1re échéance impayée >= 10 j, mise en demeure pas encore envoyée.
     */
    public List<Long> proceduresAMettreEnDemeure(LocalDate aujourd_hui) {
        return jdbc.queryForList("""
                SELECT pi.id FROM procedure_impaye pi
                JOIN (SELECT contrat_id, MIN(date_echeance) AS premiere
                      FROM echeance WHERE statut = 'IMPAYEE' GROUP BY contrat_id) e
                  ON e.contrat_id = pi.contrat_id
                WHERE pi.relance_le IS NOT NULL
                  AND pi.relance_le::date != ?
                  AND pi.mise_en_demeure_le IS NULL
                  AND pi.resiliation_le IS NULL AND pi.regularisee_le IS NULL
                  AND e.premiere + INTERVAL '10 days' <= ?
                ORDER BY pi.id""",
                Long.class, Date.valueOf(aujourd_hui), Date.valueOf(aujourd_hui));
    }

    /** Procédures actives prêtes pour la suspension : mise en demeure >= 30 j et pas aujourd'hui. */
    public List<Long> proceduresASuspendre(LocalDate aujourd_hui) {
        return jdbc.queryForList("""
                SELECT id FROM procedure_impaye
                WHERE mise_en_demeure_le IS NOT NULL
                  AND mise_en_demeure_le::date != ?
                  AND suspension_le IS NULL
                  AND resiliation_le IS NULL AND regularisee_le IS NULL
                  AND mise_en_demeure_le::date + INTERVAL '30 days' <= ?
                ORDER BY id""",
                Long.class, Date.valueOf(aujourd_hui), Date.valueOf(aujourd_hui));
    }

    /** Procédures actives prêtes pour la résiliation : suspension >= 10 j et pas aujourd'hui. */
    public List<Long> proceduresAResilier(LocalDate aujourd_hui) {
        return jdbc.queryForList("""
                SELECT id FROM procedure_impaye
                WHERE suspension_le IS NOT NULL
                  AND suspension_le::date != ?
                  AND resiliation_le IS NULL AND regularisee_le IS NULL
                  AND suspension_le::date + INTERVAL '10 days' <= ?
                ORDER BY id""",
                Long.class, Date.valueOf(aujourd_hui), Date.valueOf(aujourd_hui));
    }

    /** E-mail du titulaire du contrat (prénom + e-mail). */
    public record Destinataire(String email, String prenom) {
    }

    public Optional<Destinataire> destinataire(long contratId) {
        return jdbc.query("""
                SELECT co.email, co.prenom FROM contrat c
                JOIN compte co ON co.id = c.compte_id
                WHERE c.id = ?""",
                (rs, i) -> new Destinataire(rs.getString("email"), rs.getString("prenom")),
                contratId).stream().findFirst();
    }
}
