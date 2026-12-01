package net.checkconsulting.assuranceiard.api.service.document;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import net.checkconsulting.assuranceiard.api.dto.DonneesContrat;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import net.checkconsulting.assuranceiard.api.service.MandatService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * US-17, AC2 : mandat de prélèvement SEPA d'un contrat habitation (signé à l'étape paiement, US-04). US-04, RG4 :
 * l'IBAN n'apparaît que masqué (début et 4 derniers caractères).
 */
@Component
public class ModeleMandatSepaHabitation implements ModeleDocument {

    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    private final DonneesContratRepository contrats;
    private final JdbcTemplate jdbc;

    public ModeleMandatSepaHabitation(DonneesContratRepository contrats, JdbcTemplate jdbc) {
        this.contrats = contrats;
        this.jdbc = jdbc;
    }

    @Override
    public TypeDocument type() {
        return TypeDocument.MANDAT_SEPA;
    }

    @Override
    public boolean convientA(Document document) {
        return document.getContratId() != null
                && DonneesContrat.HABITATION.equals(contrats.produit(document.getContratId()).orElse(null));
    }

    @Override
    public ContenuDocument rediger(Document document) {
        Mandat mandat = jdbc.query("""
                        SELECT c.numero, m.rum, m.titulaire, m.iban_debut, m.iban_fin, m.jour_prelevement,
                               m.date_signature, m.date_premier_prelevement
                        FROM contrat c JOIN mandat_sepa m ON m.dossier_id = c.dossier_id
                        WHERE c.id = ?""", (ligne, rang) -> mandat(ligne), document.getContratId())
                .stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Mandat introuvable : " + document.getContratId()));
        return new ContenuDocument("Mandat de prélèvement SEPA", mandat.numero(), List.of(
                new ContenuDocument.Section("Créancier",
                        "Nom : " + MandatService.CREANCIER,
                        "Identifiant créancier SEPA (ICS) : " + MandatService.ICS),
                new ContenuDocument.Section("Référence unique du mandat (RUM)", valeur(mandat.rum())),
                new ContenuDocument.Section("Débiteur",
                        "Titulaire du compte : " + valeur(mandat.titulaire()),
                        "IBAN : " + ibanMasque(mandat)),
                new ContenuDocument.Section("Type de paiement",
                        "Récurrent, mensuel",
                        "Jour de prélèvement : le " + mandat.jourPrelevement() + " du mois",
                        "Premier prélèvement : " + MiseEnForme.date(mandat.premierPrelevement()),
                        "Date de signature : " + MiseEnForme.date(mandat.signature()),
                        MandatService.MENTION_JOUR_NON_OUVRE),
                new ContenuDocument.Section("Droits du débiteur",
                        "Remboursement possible d'un prélèvement autorisé sous 8 semaines.",
                        "Remboursement possible sous 13 mois si le prélèvement n'a pas été autorisé.")));
    }

    private static String valeur(String texte) {
        return texte == null ? "–" : texte;
    }

    static String ibanMasque(Mandat mandat) {
        String debut = mandat.ibanDebut() == null ? "" : mandat.ibanDebut();
        String fin = mandat.ibanFin() == null ? "" : mandat.ibanFin();
        return debut + " •••• •••• •••• •••• " + fin;
    }

    private static Mandat mandat(ResultSet ligne) throws SQLException {
        Timestamp signature = ligne.getTimestamp("date_signature");
        java.sql.Date premier = ligne.getDate("date_premier_prelevement");
        return new Mandat(ligne.getString("numero"), ligne.getString("rum"), ligne.getString("titulaire"),
                ligne.getString("iban_debut"), ligne.getString("iban_fin"),
                ligne.getObject("jour_prelevement", Integer.class),
                signature == null ? null : LocalDate.ofInstant(signature.toInstant(), FRANCE),
                premier == null ? null : premier.toLocalDate());
    }

    record Mandat(String numero, String rum, String titulaire, String ibanDebut, String ibanFin,
            Integer jourPrelevement, LocalDate signature, LocalDate premierPrelevement) {
    }
}
