package net.checkconsulting.assuranceiard.api.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * IA-241 (recette) : un justificatif de domicile « perdu » (FICHIER_PERDU) sur le compte d'Alice, à déposer à nouveau
 * depuis « Mes documents ». Exécuté après les comptes de recette, avec le même interrupteur
 * ({@code DONNEES_TEST_ACTIVES=true} : local, dev, qualif ; jamais en preprod ni en prod). Rejouable.
 */
@Component
@Order(DonneesRecette.ORDRE + 7)
@ConditionalOnProperty(name = "assurance.donnees-test.actif", havingValue = "true")
public class DonneesRecetteIa241 extends ChargementScriptDonneesTest {

    static final String SCRIPT = "db/donnees-test/donnees_recette_ia241.sql";

    public DonneesRecetteIa241(JdbcTemplate jdbc) {
        super(jdbc, SCRIPT, "IA-241");
    }
}
