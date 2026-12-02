package net.checkconsulting.assuranceiard.api.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.checkconsulting.assuranceiard.api.config.DonneesTestProperties;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-65 (recette) : compte {@code recette.auto@assureasy.fr} avec contrats HABITATION positionnés aux
 * différentes étapes de la procédure d'impayé (relance, mise en demeure, suspension, résiliation).
 * Exécuté après DonneesRecette (ordre 11), avec son propre interrupteur {@code DONNEES_TEST_ACTIVES=true}.
 * Rejouable : les contrats déjà présents ne sont pas recréés.
 */
@Slf4j
@Component
@Order(DonneesRecette.ORDRE + 10)
@ConditionalOnProperty(name = "assurance.donnees-test.actif", havingValue = "true")
@RequiredArgsConstructor
public class DonneesRecetteUs65 implements ApplicationRunner {

    static final String SCRIPT = "db/donnees-test/donnees_recette_us65.sql";
    private static final String JETON_MOT_DE_PASSE = "__MOT_DE_PASSE_HASH__";

    private final JdbcTemplate jdbc;
    private final DonneesTestProperties reglages;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        String script = ScriptsDonneesTest.lire(SCRIPT)
                .replace(JETON_MOT_DE_PASSE, passwordEncoder.encode(reglages.motDePasse()));
        jdbc.execute(script);
        log.info("Données de recette US-65 vérifiées");
    }
}
