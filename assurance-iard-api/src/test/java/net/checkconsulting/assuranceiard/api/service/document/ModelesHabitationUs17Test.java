package net.checkconsulting.assuranceiard.api.service.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Array;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.model.TypeDocument;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import net.checkconsulting.assuranceiard.api.service.MandatService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/** US-17, AC2 : attestation, mandat SEPA et fiche conseil d'un contrat habitation. */
class ModelesHabitationUs17Test {

    private final DonneesContratRepository contrats = mock(DonneesContratRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ModeleAttestationHabitation attestation =
            new ModeleAttestationHabitation(contrats, ModelesDocumentsTest.REGLAGES);
    private final ModeleMandatSepaHabitation mandat = new ModeleMandatSepaHabitation(contrats, jdbc);
    private final ModeleFicheConseilHabitation ficheConseil = new ModeleFicheConseilHabitation(contrats, jdbc);

    @BeforeEach
    void preparer() {
        when(contrats.produit(1L)).thenReturn(Optional.of("HABITATION"));
        when(contrats.produit(2L)).thenReturn(Optional.of("AUTO"));
        when(contrats.lire(1L)).thenReturn(Optional.of(ModelesDocumentsTest.contratHabitation()));
    }

    private static Document document(Long contratId, String reference) {
        Document document = new Document();
        document.setContratId(contratId);
        document.setReference(reference);
        document.setVersion(1);
        return document;
    }

    private static String texte(ContenuDocument contenu) {
        return contenu.sections().stream()
                .map(section -> section.titre() + "\n" + String.join("\n", section.lignes()))
                .collect(Collectors.joining("\n"));
    }

    @SuppressWarnings("unchecked")
    private void ligneJdbc(ResultSet ligne) {
        when(jdbc.query(anyString(), any(RowMapper.class), eq(1L))).thenAnswer(appel -> {
            RowMapper<Object> mapper = appel.getArgument(1);
            return List.of(mapper.mapRow(ligne, 0));
        });
    }

    @Test
    void lesTroisModelesNeConviennentQuAUnContratHabitation() {
        assertThat(attestation.type()).isEqualTo(TypeDocument.ATTESTATION);
        assertThat(mandat.type()).isEqualTo(TypeDocument.MANDAT_SEPA);
        assertThat(ficheConseil.type()).isEqualTo(TypeDocument.FICHE_CONSEIL);
        for (ModeleDocument modele : List.of(attestation, mandat, ficheConseil)) {
            assertThat(modele.convientA(document(1L, null))).isTrue();
            assertThat(modele.convientA(document(2L, null))).isFalse();
            assertThat(modele.convientA(document(null, "HABITATION"))).isFalse();
        }
        assertThat(ficheConseil.convientA(document(1L, ""))).isTrue();
        assertThat(ficheConseil.convientA(document(1L, "12"))).as("fiche conseil auto (devis)").isFalse();
    }

    @Test
    void rg2LAttestationDonneLAssureLeLogementLesGarantiesEtLaValidite() {
        ContenuDocument contenu = attestation.rediger(document(1L, null));
        FormatA4.verifier(contenu); // page A4, fond blanc, bande pleine largeur

        assertThat(contenu.titre()).isEqualTo("Attestation d'assurance habitation");
        assertThat(contenu.numero()).isEqualTo("AE-2026-000001");
        assertThat(texte(contenu)).contains("Madame Alice Martin", "3 rue de la Recette, 33000 Bordeaux",
                "Formule : Confort", "Dégâts des eaux", "Du 09/03/2026 au 08/03/2027");
    }

    @Test
    void lAttestationDUnContratInconnuEchoue() {
        assertThatThrownBy(() -> attestation.rediger(document(9L, null))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void leMandatNAfficheQueLIbanMasque() throws Exception {
        ResultSet ligne = mock(ResultSet.class);
        when(ligne.getString("numero")).thenReturn("AE-2026-000001");
        when(ligne.getString("rum")).thenReturn("AE-RUM-1");
        when(ligne.getString("titulaire")).thenReturn("Alice Martin");
        when(ligne.getString("iban_debut")).thenReturn("FR76");
        when(ligne.getString("iban_fin")).thenReturn("4821");
        when(ligne.getObject("jour_prelevement", Integer.class)).thenReturn(5);
        when(ligne.getTimestamp("date_signature")).thenReturn(Timestamp.from(Instant.parse("2026-03-01T10:00:00Z")));
        when(ligne.getDate("date_premier_prelevement")).thenReturn(Date.valueOf(LocalDate.of(2026, 4, 5)));
        ligneJdbc(ligne);

        ContenuDocument contenu = mandat.rediger(document(1L, null));
        FormatA4.verifier(contenu); // page A4, fond blanc, bande pleine largeur
        String texte = texte(contenu);

        assertThat(texte).contains("AE-RUM-1", "Alice Martin", "FR76 •••• •••• •••• •••• 4821", "le 5 du mois",
                "05/04/2026", "01/03/2026", MandatService.ICS);
    }

    @Test
    void unMandatSansDatesEtSansIbanResteLisible() throws Exception {
        assertThat(ModeleMandatSepaHabitation.ibanMasque(
                new ModeleMandatSepaHabitation.Mandat("N", "R", "T", null, null, 5, null, null)))
                .isEqualTo(" •••• •••• •••• •••• ");
        ResultSet ligne = mock(ResultSet.class);
        ligneJdbc(ligne);

        assertThat(texte(mandat.rediger(document(1L, null))))
                .contains("Date de signature : non renseignée", "Référence unique du mandat (RUM)\n–");
    }

    @Test
    void unMandatIntrouvableEchoue() {
        assertThatThrownBy(() -> mandat.rediger(document(1L, null))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void laFicheConseilDonneLesBesoinsLeConseilEtLeChoix() throws Exception {
        ResultSet ligne = mock(ResultSet.class);
        Array raisons = mock(Array.class);
        when(raisons.getArray()).thenReturn(new String[] {"Contenu de valeur", "Budget"});
        when(ligne.getArray("raisons")).thenReturn(raisons);
        when(ligne.getInt("valeur_contenu")).thenReturn(20_000);
        when(ligne.getBoolean("objets_valeur")).thenReturn(true);
        when(ligne.getString("remboursement")).thenReturn("neuf");
        when(ligne.getString("priorite")).thenReturn("prix");
        when(ligne.getString("formule")).thenReturn("serenite");
        ligneJdbc(ligne);

        ContenuDocument contenu = ficheConseil.rediger(document(1L, null));
        FormatA4.verifier(contenu); // page A4, fond blanc, bande pleine largeur

        assertThat(contenu.titre()).isEqualTo("Fiche conseil – Assurance habitation");
        assertThat(texte(contenu)).contains("Valeur du contenu : 20000 €", "Objets de valeur : Oui",
                "Appareils coûteux : Non", "Formule : Sérénité", "Contenu de valeur ; Budget", "Formule : Confort",
                "Choix différent du conseil", "Options : Objets de valeur, Bris de glace");
    }

    @Test
    void laFicheConseilConformeAuConseilSansRaisons() throws Exception {
        ResultSet ligne = mock(ResultSet.class);
        when(ligne.getString("formule")).thenReturn("confort");
        ligneJdbc(ligne);

        assertThat(texte(ficheConseil.rediger(document(1L, null)))).contains("Conforme au conseil.", "Raisons : –");
    }

    @Test
    void uneFicheConseilSansConseilEchoue() {
        assertThatThrownBy(() -> ficheConseil.rediger(document(1L, null)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ficheConseil.rediger(document(9L, null)))
                .isInstanceOf(IllegalStateException.class);
    }
}
