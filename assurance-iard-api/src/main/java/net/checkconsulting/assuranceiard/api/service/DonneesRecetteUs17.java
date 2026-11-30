package net.checkconsulting.assuranceiard.api.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * US-17 (recette) : quatre contrats habitation de Bruno dont les pièces manquantes déclenchent les relances J+3,
 * J+10, J+20 et l'alerte J+30. Exécuté après les comptes de recette, avec le même interrupteur
 * ({@code DONNEES_TEST_ACTIVES=true} : local, dev, qualif ; jamais en preprod ni en prod). Rejouable.
 */
@Component
@Order(DonneesRecette.ORDRE + 8)
@ConditionalOnProperty(name = "assurance.donnees-test.actif", havingValue = "true")
public class DonneesRecetteUs17 extends ChargementScriptDonneesTest {

    static final String SCRIPT = "db/donnees-test/donnees_recette_us17.sql";

    public DonneesRecetteUs17(JdbcTemplate jdbc) {
        super(jdbc, SCRIPT, "US-17");
    }
}
