package net.checkconsulting.assuranceiard.api.repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** US-64 : tables echeancier_annuel et prelevement. Les méthodes « verrouiller » s'utilisent dans une transaction. */
@Repository
@RequiredArgsConstructor
public class SuiviPrelevementRepository {

    private static final String COLONNE_ID = "id";
    private static final String COLONNE_CONTRAT_ID = "contrat_id";

    private final JdbcTemplate jdbc;

    /** Une année d'assurance enregistrée. */
    public record Annee(long id, long contratId, LocalDate debut, boolean envoiRequis, boolean envoye,
            LocalDate prelevableDu) {

        /** Faux tant que l'échéancier à envoyer n'est pas parti, ou avant la date de report. */
        public boolean permetDePrelever(LocalDate jour) {
            return (!envoiRequis || envoye) && (prelevableDu == null || !jour.isBefore(prelevableDu));
        }
    }

    public record EcheanceDue(long echeanceId, long contratId, LocalDate date) {
    }

    public record Mandat(long id, String ibanFin, LocalDate premierPrelevement) {
    }

    public record ANotifier(long id, long contratId, LocalDate dateEcheance, BigDecimal montantTtc,
            boolean accepte) {
    }

    public record Destinataire(String email, String prenom) {
    }

    public boolean estEnregistre(long contratId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM echeancier_annuel WHERE contrat_id = ?)", Boolean.class, contratId));
    }

    /** Vrai si cette année a été enregistrée à la signature : un nouveau contrat, pas un rattrapage. */
    public boolean enregistreeALaSignature(long contratId, LocalDate debut) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM echeancier_annuel
                               WHERE contrat_id = ? AND debut_annee = ? AND origine = 'SIGNATURE')""",
                Boolean.class, contratId, Date.valueOf(debut)));
    }

    /** Contrats signés dont aucune année n'est encore enregistrée. */
    public List<Long> contratsAEnregistrer() {
        return jdbc.queryForList("""
                SELECT c.id FROM contrat c WHERE c.statut <> 'EN_ATTENTE_DE_SIGNATURE'
                AND NOT EXISTS (SELECT 1 FROM echeancier_annuel a WHERE a.contrat_id = c.id)
                ORDER BY c.id""", Long.class);
    }

    public List<Long> contratsEnregistres() {
        return jdbc.queryForList("SELECT DISTINCT contrat_id FROM echeancier_annuel ORDER BY contrat_id",
                Long.class);
    }

    /** Verrou jusqu'à la fin de la transaction : un seul traitement à la fois par contrat. */
    public void verrouillerContrat(long contratId) {
        jdbc.queryForList("SELECT id FROM contrat WHERE id = ? FOR UPDATE", Long.class, contratId);
    }

    public Optional<Annee> annee(long contratId, LocalDate debut) {
        return jdbc.query(SELECT_ANNEE + " WHERE contrat_id = ? AND debut_annee = ?",
                (ligne, rang) -> annee(ligne), contratId, Date.valueOf(debut)).stream().findFirst();
    }

    public void enregistrerAnnee(long contratId, LocalDate debut, String origine, boolean envoiRequis,
            Instant maintenant) {
        jdbc.update("""
                INSERT INTO echeancier_annuel (contrat_id, debut_annee, origine, envoi_requis, enregistre_le)
                VALUES (?, ?, ?, ?, ?) ON CONFLICT (contrat_id, debut_annee) DO NOTHING""",
                contratId, Date.valueOf(debut), origine, envoiRequis, Timestamp.from(maintenant));
    }

    public List<Long> anneesAEnvoyer() {
        return jdbc.queryForList(
                "SELECT id FROM echeancier_annuel WHERE envoi_requis AND envoye_le IS NULL ORDER BY id", Long.class);
    }

    public Optional<Long> anneeAEnvoyer(long contratId) {
        return jdbc.queryForList("""
                SELECT id FROM echeancier_annuel
                WHERE contrat_id = ? AND envoi_requis AND envoye_le IS NULL ORDER BY debut_annee""",
                Long.class, contratId).stream().findFirst();
    }

    /** L'année encore à envoyer ;vide si un autre traitement l'a déjà prise. */
    public Optional<Annee> verrouillerAEnvoyer(long id) {
        return jdbc.query(SELECT_ANNEE + " WHERE id = ? AND envoi_requis AND envoye_le IS NULL FOR UPDATE",
                (ligne, rang) -> annee(ligne), id).stream().findFirst();
    }

    public void marquerEnvoyee(long id, Instant envoyeLe, LocalDate prelevableDu) {
        jdbc.update("UPDATE echeancier_annuel SET envoye_le = ?, prelevable_a_partir_du = ? WHERE id = ?",
                Timestamp.from(envoyeLe), prelevableDu == null ? null : Date.valueOf(prelevableDu), id);
    }

    /** Échéances à venir arrivées à leur date, des contrats enregistrés, jamais prélevées. */
    public List<EcheanceDue> echeancesDues(LocalDate jour) {
        return jdbc.query("""
                SELECT e.id, e.contrat_id, e.date_echeance FROM echeance e
                WHERE e.statut = 'A_VENIR' AND e.date_echeance <= ?
                AND EXISTS (SELECT 1 FROM echeancier_annuel a WHERE a.contrat_id = e.contrat_id)
                AND NOT EXISTS (SELECT 1 FROM prelevement p WHERE p.echeance_id = e.id)
                ORDER BY e.date_echeance, e.id""",
                (ligne, rang) -> new EcheanceDue(ligne.getLong(COLONNE_ID), ligne.getLong(COLONNE_CONTRAT_ID),
                        ligne.getDate("date_echeance").toLocalDate()),
                Date.valueOf(jour));
    }

    /** Vrai si l'échéance, verrouillée, est toujours à prélever. */
    public boolean verrouillerEcheanceAPrelever(long echeanceId) {
        List<String> statut = jdbc.queryForList("SELECT statut FROM echeance WHERE id = ? FOR UPDATE", String.class,
                echeanceId);
        return statut.contains("A_VENIR") && !Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM prelevement WHERE echeance_id = ?)", Boolean.class, echeanceId));
    }

    public Optional<Mandat> mandat(long contratId) {
        return jdbc.query("""
                SELECT m.id, m.iban_fin, m.date_premier_prelevement
                FROM contrat c JOIN mandat_sepa m ON m.id = c.mandat_sepa_id WHERE c.id = ?""",
                (ligne, rang) -> {
                    Date premier = ligne.getDate("date_premier_prelevement");
                    return new Mandat(ligne.getLong(COLONNE_ID), ligne.getString("iban_fin"),
                            premier == null ? null : premier.toLocalDate());
                }, contratId).stream().findFirst();
    }

    public boolean mandatRevoque(long mandatId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM prelevement
                               WHERE mandat_sepa_id = ? AND motif_rejet = 'MANDAT_REVOQUE')""",
                Boolean.class, mandatId));
    }

    public void enregistrerPrelevement(EcheanceDue echeance, long mandatId, BigDecimal montantTtc,
            Instant envoyeLe, String motifRejet) {
        jdbc.update("""
                INSERT INTO prelevement (echeance_id, contrat_id, mandat_sepa_id, montant_ttc, envoye_le, resultat,
                                         motif_rejet) VALUES (?, ?, ?, ?, ?, ?, ?)""",
                echeance.echeanceId(), echeance.contratId(), mandatId, montantTtc, Timestamp.from(envoyeLe),
                motifRejet == null ? "ACCEPTE" : "REJETE", motifRejet);
    }

    public List<Long> prelevementsANotifier() {
        return jdbc.queryForList("SELECT id FROM prelevement WHERE notifie_le IS NULL ORDER BY id", Long.class);
    }

    /** Le prélèvement encore à notifier ; vide si un autre traitement l'a déjà pris. */
    public Optional<ANotifier> verrouillerANotifier(long id) {
        return jdbc.query("""
                SELECT p.id, p.contrat_id, e.date_echeance, p.montant_ttc, p.resultat
                FROM prelevement p JOIN echeance e ON e.id = p.echeance_id
                WHERE p.id = ? AND p.notifie_le IS NULL FOR UPDATE OF p""",
                (ligne, rang) -> new ANotifier(ligne.getLong(COLONNE_ID), ligne.getLong(COLONNE_CONTRAT_ID),
                        ligne.getDate("date_echeance").toLocalDate(), ligne.getBigDecimal("montant_ttc"),
                        "ACCEPTE".equals(ligne.getString("resultat"))), id).stream().findFirst();
    }

    public void marquerNotifie(long id, Long factureId, Instant notifieLe) {
        jdbc.update("UPDATE prelevement SET facture_id = ?, notifie_le = ? WHERE id = ?", factureId,
                Timestamp.from(notifieLe), id);
    }

    /** L'adresse du compte, et le prénom du souscripteur (auto) ou du compte. */
    public Optional<Destinataire> destinataire(long contratId) {
        return jdbc.query("""
                SELECT co.email, COALESCE(sa.prenom, co.prenom) AS prenom
                FROM contrat c JOIN compte co ON co.id = c.compte_id
                LEFT JOIN souscripteur_auto sa ON sa.devis_auto_id = c.devis_auto_id WHERE c.id = ?""",
                (ligne, rang) -> new Destinataire(ligne.getString("email"), ligne.getString("prenom")), contratId)
                .stream().findFirst();
    }

    private static final String SELECT_ANNEE = "SELECT id, contrat_id, debut_annee, envoi_requis, envoye_le, "
            + "prelevable_a_partir_du FROM echeancier_annuel";

    private static Annee annee(java.sql.ResultSet ligne) throws java.sql.SQLException {
        Date prelevable = ligne.getDate("prelevable_a_partir_du");
        return new Annee(ligne.getLong(COLONNE_ID), ligne.getLong(COLONNE_CONTRAT_ID),
                ligne.getDate("debut_annee").toLocalDate(),
                ligne.getBoolean("envoi_requis"), ligne.getTimestamp("envoye_le") != null,
                prelevable == null ? null : prelevable.toLocalDate());
    }
}
