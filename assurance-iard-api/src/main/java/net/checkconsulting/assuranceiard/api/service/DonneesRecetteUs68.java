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
 * US-68 (recette) : compte {@code test.us68@assureasy.fr} avec des devis auto (valide, expiré, à purger, devenu
 * contrat) et des devis habitation. Chargé avec {@code DONNEES_TEST_ACTIVES=true} (local, dev, qualif ; jamais en
 * preprod ni en prod), après les autres données de recette. Rejouable : un cas déjà présent n'est pas recréé.
 */
@Slf4j
@Component
@Order(DonneesRecette.ORDRE + 11)
@ConditionalOnProperty(name = "assurance.donnees-test.actif", havingValue = "true")
@RequiredArgsConstructor
public class DonneesRecetteUs68 implements ApplicationRunner {

    static final String SCRIPT = "db/donnees-test/donnees_recette_us68.sql";
    static final String JETON_MOT_DE_PASSE = "__MOT_DE_PASSE_HASH__";

    private final JdbcTemplate jdbc;
    private final DonneesTestProperties reglages;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        jdbc.execute(ScriptsDonneesTest.lire(SCRIPT)
                .replace(JETON_MOT_DE_PASSE, passwordEncoder.encode(reglages.motDePasse())));
        log.info("Données de recette US-68 vérifiées");
    }
}
