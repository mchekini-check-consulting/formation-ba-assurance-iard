package net.checkconsulting.assuranceiard.api.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** US-64 : contrats de recette des prélèvements (jours 5, 10 et 15, IBAN acceptés, 0002 et 0003). */
@Component
@Order(DonneesRecette.ORDRE + 9)
@ConditionalOnProperty(name = "assurance.donnees-test.actif", havingValue = "true")
public class DonneesRecetteUs64 extends ChargementScriptDonneesTest {

    static final String SCRIPT = "db/donnees-test/donnees_recette_us64.sql";

    public DonneesRecetteUs64(JdbcTemplate jdbc) {
        super(jdbc, SCRIPT, "US-64");
    }
}
