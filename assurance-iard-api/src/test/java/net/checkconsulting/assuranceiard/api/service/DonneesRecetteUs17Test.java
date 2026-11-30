package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** US-17 (recette) : contrats à relancer créés par un script rejouable, qui ne supprime rien. */
class DonneesRecetteUs17Test {

    @Test
    void executeLeScriptDeRecette() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);

        new DonneesRecetteUs17(jdbc).run(null);

        verify(jdbc).execute(ScriptsDonneesTest.lire(DonneesRecetteUs17.SCRIPT));
    }

    @Test
    void leScriptCreeUnCasParPalierSansRienSupprimerNiRecreer() {
        String script = ScriptsDonneesTest.lire(DonneesRecetteUs17.SCRIPT);

        assertThat(script).contains("recette.assure2", "('J3', 3, FALSE)", "('J10', 10, TRUE)", "('J20', 20, FALSE)",
                "('J30', 30, TRUE)", "FICHIER_PERDU", "date_depart_relances", "CONTINUE WHEN EXISTS");
        assertThat(script.toUpperCase(Locale.ROOT)).doesNotContain("DELETE", "TRUNCATE", "DROP ");
    }
}
