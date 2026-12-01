package net.checkconsulting.assuranceiard.api.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** US-66 : fiches souscripteur des contrats auto de recette, pour la recette de « Mon compte ». */
@Component
@Order(DonneesRecette.ORDRE + 10)
@ConditionalOnProperty(name = "assurance.donnees-test.actif", havingValue = "true")
public class DonneesRecetteUs66 extends ChargementScriptDonneesTest {

    static final String SCRIPT = "db/donnees-test/donnees_recette_us66.sql";

    public DonneesRecetteUs66(JdbcTemplate jdbc) {
        super(jdbc, SCRIPT, "US-66");
    }
}
