package net.checkconsulting.assuranceiard.api.resource;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.model.Droit;
import net.checkconsulting.assuranceiard.api.model.Rubrique;
import net.checkconsulting.assuranceiard.api.securite.Acces;
import net.checkconsulting.assuranceiard.api.service.PropositionCgService;
import net.checkconsulting.assuranceiard.api.service.PropositionCgService.Bilan;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * US-67 : endpoints de déclenchement manuel des traitements batch, disponibles uniquement quand
 * {@code assurance.donnees-test.actif=true} (local, dev, qualif ; jamais en preprod ni en prod).
 */
@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(name = "assurance.donnees-test.actif", havingValue = "true")
public class BatchRecetteResource {

    private final PropositionCgService propositionCgService;

    /**
     * Déclenche le batch de propositions CG à la date fournie, pour simuler J+15 et J+30 sans attendre.
     *
     * @param date date simulée au format AAAA-MM-JJ (ex. « 2026-11-30 »)
     */
    @PostMapping("/admin/batch/proposition-cg/executer")
    @Acces(rubrique = Rubrique.CONTRATS, droit = Droit.MODIFIER, backOffice = true)
    public Bilan executerPropositionCg(@RequestParam String date) {
        return propositionCgService.executer(LocalDate.parse(date));
    }
}
