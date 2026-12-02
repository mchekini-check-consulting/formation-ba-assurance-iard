package net.checkconsulting.assuranceiard.api.service.document;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.config.ConnexionProperties;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.service.document.ContenuDocument.Section;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** US-65 : mise en demeure (L113-3), générée au déclenchement de l'étape et enregistrée en base. */
@Component
@RequiredArgsConstructor
public class ModeleMiseEnDemeure implements ModeleDocument {

    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    private final JdbcTemplate jdbc;
    private final ConnexionProperties proprietes;
    private final Clock horloge;

    @Override
    public TypeDocument type() {
        return TypeDocument.MISE_EN_DEMEURE;
    }

    @Override
    public ContenuDocument rediger(Document document) {
        long contratId = document.getContratId();

        record InfoContrat(String civilite, String prenom, String nom, String numero,
                           String adresse, String codePostal, String ville) {}

        InfoContrat info = jdbc.queryForObject("""
                SELECT co.civilite, co.prenom, co.nom, c.numero,
                       c.adresse_logement, c.code_postal, c.ville
                FROM contrat c JOIN compte co ON co.id = c.compte_id
                WHERE c.id = ?""",
                (rs, i) -> new InfoContrat(
                        rs.getString("civilite"), rs.getString("prenom"), rs.getString("nom"),
                        rs.getString("numero"), rs.getString("adresse_logement"),
                        rs.getString("code_postal"), rs.getString("ville")),
                contratId);

        record Echeance(LocalDate date, BigDecimal montant) {}
        List<Echeance> echeances = jdbc.query("""
                SELECT date_echeance, montant_ttc FROM echeance
                WHERE contrat_id = ? AND statut = 'IMPAYEE'
                ORDER BY date_echeance""",
                (rs, i) -> new Echeance(rs.getDate("date_echeance").toLocalDate(),
                        rs.getBigDecimal("montant_ttc")),
                contratId);

        BigDecimal total = echeances.stream().map(Echeance::montant)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        LocalDate aujourd_hui = LocalDate.ofInstant(horloge.instant(), FRANCE);
        LocalDate dateSuspension = aujourd_hui.plusDays(30);
        LocalDate dateResiliation = dateSuspension.plusDays(10);

        List<Section> sections = new ArrayList<>();

        List<String> lignesDestinataire = new ArrayList<>();
        lignesDestinataire.add(MiseEnForme.personne(info.civilite(), info.prenom(), info.nom()));
        if (info.adresse() != null) {
            lignesDestinataire.add(info.adresse() + ", " + info.codePostal() + " " + info.ville());
        }
        sections.add(new Section("Destinataire", lignesDestinataire));

        sections.add(new Section("Objet : mise en demeure de régler les sommes dues",
                "En application de l'article L113-3 du Code des assurances, nous vous mettons en demeure "
                        + "de régler la somme de " + MiseEnForme.montant(total)
                        + " due au titre de votre contrat n° " + info.numero() + ".",
                "À défaut de règlement, votre contrat sera suspendu le " + MiseEnForme.date(dateSuspension)
                        + " et résilié le " + MiseEnForme.date(dateResiliation) + "."));

        if (!echeances.isEmpty()) {
            List<String> lignesEcheances = new ArrayList<>();
            echeances.forEach(e -> lignesEcheances.add(
                    "• Échéance du " + MiseEnForme.date(e.date()) + " : " + MiseEnForme.montant(e.montant())));
            lignesEcheances.add("Total dû : " + MiseEnForme.montant(total));
            sections.add(new Section("Détail des cotisations impayées", lignesEcheances));
        }

        sections.add(new Section("Comment régulariser",
                "Pour régulariser votre situation, connectez-vous à votre espace client :",
                proprietes.urlFrontend() + "/espace-client/contrats/" + info.numero()));

        sections.add(new Section("Mention", "DOCUMENT FICTIF – PROJET DE FORMATION"));

        return new ContenuDocument("Mise en demeure – Article L113-3 du Code des assurances",
                info.numero(), sections);
    }
}
