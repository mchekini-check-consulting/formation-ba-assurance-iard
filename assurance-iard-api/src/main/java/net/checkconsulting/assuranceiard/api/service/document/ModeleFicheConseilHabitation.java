package net.checkconsulting.assuranceiard.api.service.document;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.checkconsulting.assuranceiard.api.dto.DonneesContrat;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * US-17, AC2 : fiche conseil d'un contrat habitation (devoir de conseil) : besoins exprimés au devis, formule
 * conseillée et ses raisons, formule et options choisies. Rattachée au contrat (référence vide), ce qui la distingue
 * de la fiche conseil auto, rattachée au devis auto.
 */
@Component
public class ModeleFicheConseilHabitation implements ModeleDocument {

    private final DonneesContratRepository contrats;
    private final JdbcTemplate jdbc;

    public ModeleFicheConseilHabitation(DonneesContratRepository contrats, JdbcTemplate jdbc) {
        this.contrats = contrats;
        this.jdbc = jdbc;
    }

    @Override
    public TypeDocument type() {
        return TypeDocument.FICHE_CONSEIL;
    }

    @Override
    public boolean convientA(Document document) {
        return document.getContratId() != null
                && (document.getReference() == null || document.getReference().isEmpty())
                && DonneesContrat.HABITATION.equals(contrats.produit(document.getContratId()).orElse(null));
    }

    @Override
    public ContenuDocument rediger(Document document) {
        DonneesContrat contrat = contrats.lire(document.getContratId())
                .orElseThrow(() -> new IllegalStateException("Contrat introuvable : " + document.getContratId()));
        Conseil conseil = jdbc.query("""
                        SELECT r.valeur_contenu, r.objets_valeur, r.appareils_couteux, r.remboursement, r.assistance,
                               r.litiges, r.priorite, r.formule, r.raisons
                        FROM contrat c
                        JOIN dossier_souscription d ON d.id = c.dossier_id
                        JOIN recommandation_devis r ON r.reference = d.reference_devis
                        WHERE c.id = ?""", (ligne, rang) -> conseil(ligne), document.getContratId())
                .stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Conseil introuvable : " + document.getContratId()));

        List<String> options = contrat.options().stream().map(option -> MiseEnForme.option(option.code())).toList();
        String choix = conseil.formule().equals(contrat.formule()) ? "Conforme au conseil."
                : "Choix différent du conseil, fait par le client.";
        return new ContenuDocument("Fiche conseil – Assurance habitation", contrat.numero(), List.of(
                new ContenuDocument.Section("Vos besoins", besoins(conseil)),
                new ContenuDocument.Section("Formule conseillée",
                        "Formule : " + MiseEnForme.formule(conseil.formule()),
                        "Raisons : " + (conseil.raisons().isEmpty() ? "–" : String.join(" ; ", conseil.raisons()))),
                new ContenuDocument.Section("Formule choisie",
                        "Formule : " + MiseEnForme.formule(contrat.formule()),
                        choix,
                        "Options : " + (options.isEmpty() ? "aucune" : String.join(", ", options)))));
    }

    private static List<String> besoins(Conseil conseil) {
        List<String> lignes = new ArrayList<>();
        lignes.add("Valeur du contenu : " + conseil.valeurContenu() + " €");
        lignes.add("Objets de valeur : " + oui(conseil.objetsValeur()));
        lignes.add("Appareils coûteux : " + oui(conseil.appareilsCouteux()));
        lignes.add("Remboursement souhaité : " + conseil.remboursement());
        lignes.add("Assistance : " + oui(conseil.assistance()));
        lignes.add("Accompagnement en cas de litige : " + oui(conseil.litiges()));
        lignes.add("Priorité : " + conseil.priorite());
        return lignes;
    }

    private static String oui(boolean valeur) {
        return valeur ? "Oui" : "Non";
    }

    private static Conseil conseil(ResultSet ligne) throws SQLException {
        Array raisons = ligne.getArray("raisons");
        return new Conseil(ligne.getInt("valeur_contenu"), ligne.getBoolean("objets_valeur"),
                ligne.getBoolean("appareils_couteux"), ligne.getString("remboursement"),
                ligne.getBoolean("assistance"), ligne.getBoolean("litiges"), ligne.getString("priorite"),
                ligne.getString("formule"),
                raisons == null ? List.of() : Arrays.asList((String[]) raisons.getArray()));
    }

    record Conseil(int valeurContenu, boolean objetsValeur, boolean appareilsCouteux, String remboursement,
            boolean assistance, boolean litiges, String priorite, String formule, List<String> raisons) {
    }
}
