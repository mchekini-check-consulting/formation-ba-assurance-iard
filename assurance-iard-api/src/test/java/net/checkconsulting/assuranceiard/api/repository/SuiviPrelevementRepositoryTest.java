package net.checkconsulting.assuranceiard.api.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/** Lecture des lignes ; les requêtes elles-mêmes sont vérifiées sur une vraie base par PrelevementsIT. */
class SuiviPrelevementRepositoryTest {

    private static final LocalDate JOUR = LocalDate.of(2026, 11, 10);

    private final ResultSet ligne = mock(ResultSet.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class, invocation -> {
        if (invocation.getArguments().length > 1 && invocation.getArgument(1) instanceof RowMapper<?> lecteur) {
            return List.of(lecteur.mapRow(ligne, 0));
        }
        return org.mockito.Mockito.RETURNS_DEFAULTS.answer(invocation);
    });
    private final SuiviPrelevementRepository suivi = new SuiviPrelevementRepository(jdbc);

    @BeforeEach
    void preparer() throws Exception {
        when(ligne.getDate(anyString())).thenReturn(Date.valueOf(JOUR));
        when(ligne.getString("resultat")).thenReturn("ACCEPTE");
        when(ligne.getString("iban_fin")).thenReturn("0001");
        when(ligne.getBigDecimal("montant_ttc")).thenReturn(BigDecimal.TEN);
        when(ligne.getTimestamp("envoye_le")).thenReturn(Timestamp.from(Instant.EPOCH));
    }

    @Test
    void litLesAnneesLesEcheancesEtLesMandats() {
        assertThat(suivi.annee(1L, JOUR)).get().extracting(SuiviPrelevementRepository.Annee::envoye)
                .isEqualTo(true);
        assertThat(suivi.verrouillerAEnvoyer(1L)).isPresent();
        assertThat(suivi.echeancesDues(JOUR)).hasSize(1);
        assertThat(suivi.mandat(1L)).get().extracting(SuiviPrelevementRepository.Mandat::premierPrelevement)
                .isEqualTo(JOUR);
        assertThat(suivi.verrouillerANotifier(1L)).get().extracting(SuiviPrelevementRepository.ANotifier::accepte)
                .isEqualTo(true);
        assertThat(suivi.destinataire(1L)).isPresent();
    }

    @Test
    void sansLigneToutEstFauxOuVide() {
        assertThat(suivi.estEnregistre(1L)).isFalse();
        assertThat(suivi.mandatRevoque(1L)).isFalse();
        assertThat(suivi.enregistreeALaSignature(1L, JOUR)).isFalse();
        assertThat(suivi.verrouillerEcheanceAPrelever(1L)).isFalse();
        assertThat(suivi.contratsAEnregistrer()).isEmpty();
        assertThat(suivi.contratsEnregistres()).isEmpty();
        assertThat(suivi.anneesAEnvoyer()).isEmpty();
        assertThat(suivi.anneeAEnvoyer(1L)).isEmpty();
        assertThat(suivi.prelevementsANotifier()).isEmpty();
        suivi.verrouillerContrat(1L);
        suivi.enregistrerAnnee(1L, JOUR, "SIGNATURE", false, Instant.EPOCH);
        suivi.marquerEnvoyee(1L, Instant.EPOCH, null);
        suivi.marquerNotifie(1L, null, Instant.EPOCH);
        suivi.enregistrerPrelevement(new SuiviPrelevementRepository.EcheanceDue(1L, 1L, JOUR), 1L, BigDecimal.ONE,
                Instant.EPOCH, null);
    }
}
