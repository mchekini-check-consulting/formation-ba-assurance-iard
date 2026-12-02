package net.checkconsulting.assuranceiard.api.resource;

import java.time.LocalDate;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.model.Droit;
import net.checkconsulting.assuranceiard.api.model.Rubrique;
import net.checkconsulting.assuranceiard.api.securite.Acces;
import net.checkconsulting.assuranceiard.api.service.ConservationDevisAutoService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * US-68 (recette) : lance à la main la purge RGPD des devis auto, disponible uniquement quand
 * {@code assurance.donnees-test.actif=true} (local, dev, qualif ; jamais en preprod ni en prod). Réservé au back-office.
 */
@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(name = "assurance.donnees-test.actif", havingValue = "true")
public class PurgeRecetteResource {

    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    private final ConservationDevisAutoService purge;

    /** Renvoie le nombre de devis auto supprimés, comme le fait la purge de 03h30. */
    @PostMapping("/admin/batch/purge-devis-auto/executer")
    @Acces(rubrique = Rubrique.CONTRATS, droit = Droit.MODIFIER, backOffice = true)
    public int executer(@RequestParam String date) {
        return purge.supprimerSansContactDepuis3Ans(LocalDate.parse(date).atStartOfDay(FRANCE).toInstant());
    }
}
