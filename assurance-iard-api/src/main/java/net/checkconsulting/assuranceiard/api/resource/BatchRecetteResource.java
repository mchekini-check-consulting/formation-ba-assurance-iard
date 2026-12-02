package net.checkconsulting.assuranceiard.api.resource;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.exception.ContratInconnuException;
import net.checkconsulting.assuranceiard.api.model.Droit;
import net.checkconsulting.assuranceiard.api.model.Rubrique;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.securite.Acces;
import net.checkconsulting.assuranceiard.api.securite.TypeRessource;
import net.checkconsulting.assuranceiard.api.service.PropositionCgService;
import net.checkconsulting.assuranceiard.api.service.PropositionCgService.Bilan;
import net.checkconsulting.assuranceiard.api.service.impaye.EtapesImpaye;
import net.checkconsulting.assuranceiard.api.service.impaye.TraitementImpayes;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * US-67 / US-65 : endpoints de recette disponibles uniquement quand
 * {@code assurance.donnees-test.actif=true} (local, dev, qualif ; jamais en preprod ni en prod).
 */
@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(name = "assurance.donnees-test.actif", havingValue = "true")
public class BatchRecetteResource {

    private final PropositionCgService propositionCgService;
    private final TraitementImpayes traitementImpayes;
    private final EtapesImpaye etapesImpaye;
    private final ContratRepository contrats;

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

    /**
     * US-65 : déclenche le batch d'impayés à la date fournie (simule J+10, J+40, J+50...).
     *
     * @param date date simulée au format AAAA-MM-JJ (ex. « 2026-12-15 »)
     */
    @PostMapping("/admin/batch/impayes/executer")
    @Acces(rubrique = Rubrique.CONTRATS, droit = Droit.MODIFIER, backOffice = true)
    public TraitementImpayes.Bilan executerImpayes(@RequestParam String date) {
        return traitementImpayes.executer(LocalDate.parse(date));
    }

    /**
     * US-65, AC5 : régularise le contrat (bouchon, local/dev/qualif uniquement). Passe les échéances IMPAYÉE à
     * PAYÉE, remet le contrat à ACTIF, garanties reprises le lendemain à 12h.
     */
    @PostMapping("/contrats/{numero}/regulariser")
    @Acces(rubrique = Rubrique.CONTRATS, droit = Droit.MODIFIER,
           ressource = TypeRessource.CONTRAT_NUMERO, identifiant = "numero")
    public void regulariser(@PathVariable String numero) {
        long contratId = contrats.parNumero(numero).orElseThrow(ContratInconnuException::new).getId();
        etapesImpaye.regulariser(contratId);
    }
}
