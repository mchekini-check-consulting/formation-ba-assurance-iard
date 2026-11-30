package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** IA-241 (recette) : le justificatif « perdu » d'Alice est créé par un script rejouable, qui ne supprime rien. */
class DonneesRecetteIa241Test {

    @Test
    void executeLeScriptDeRecette() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);

        new DonneesRecetteIa241(jdbc).run(null);

        verify(jdbc).execute(ScriptsDonneesTest.lire(DonneesRecetteIa241.SCRIPT));
    }

    @Test
    void leScriptCreeUnJustificatifPerduChezAliceSansRienSupprimer() {
        String script = ScriptsDonneesTest.lire(DonneesRecetteIa241.SCRIPT);

        assertThat(script).contains("AE-RECETTE-1", "FICHIER_PERDU", "NOT EXISTS");
        assertThat(script.toUpperCase(Locale.ROOT)).doesNotContain("DELETE", "TRUNCATE", "DROP ", "UPDATE ");
    }
}
