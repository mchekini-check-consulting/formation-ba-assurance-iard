package net.checkconsulting.assuranceiard.api.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.logging.Niveau;
import net.checkconsulting.assuranceiard.api.repository.PurgeDevisAutoRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * US-68, RGPD : un devis auto est supprimé 3 ans après le dernier contact, avec les données personnelles qui ne
 * servent qu'à lui. Même durée et même créneau que la purge des devis habitation ({@link ConservationDevisService}).
 * RG3 : un devis devenu contrat n'est jamais purgé. RG4 : le journal ne contient que le nombre de devis supprimés.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConservationDevisAutoService {

    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    private final PurgeDevisAutoRepository purge;
    private final Clock horloge;

    @Scheduled(cron = "0 30 3 * * *", zone = "Europe/Paris")
    @LogMetier(action = "Purge RGPD des devis auto : {resultat|devis supprimé|devis supprimés} (plus de 3 ans)",
            niveau = Niveau.INFO, niveauEchec = Niveau.ERROR)
    public int supprimerDevisAutoTropAnciens() {
        return supprimerSansContactDepuis3Ans(horloge.instant());
    }

    /** Purge comme si l'on était à {@code maintenant} (la recette simule ainsi le passage des années). */
    public int supprimerSansContactDepuis3Ans(Instant maintenant) {
        Instant limite = maintenant.atZone(FRANCE).minusYears(ConservationDevisService.DUREE_CONSERVATION_ANS)
                .toInstant();
        int supprimes = purge.supprimerSansContactAvant(limite);
        log.info("Purge RGPD des devis auto : {} devis supprimé(s)", supprimes);
        return supprimes;
    }
}
