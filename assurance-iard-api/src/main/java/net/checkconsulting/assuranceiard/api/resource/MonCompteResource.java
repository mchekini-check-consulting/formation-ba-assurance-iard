package net.checkconsulting.assuranceiard.api.resource;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.dto.MonCompteRequest;
import net.checkconsulting.assuranceiard.api.dto.MonCompteResponse;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.model.Droit;
import net.checkconsulting.assuranceiard.api.model.Rubrique;
import net.checkconsulting.assuranceiard.api.securite.Acces;
import net.checkconsulting.assuranceiard.api.service.MonCompteService;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * US-66 : « Mon compte ». AC4 : aucune route ne prend d'identifiant de compte, le compte est toujours celui de la
 * session. Droit CONTRATS/CONSULTER, accordé au Prospect comme à l'Assuré (le profil Assuré n'a pas
 * CONTRATS/MODIFIER, alors qu'il doit pouvoir rectifier ses informations, RG1).
 */
@RestController
@RequiredArgsConstructor
public class MonCompteResource {

    private final MonCompteService service;

    @GetMapping("/mon-compte")
    @Acces(rubrique = Rubrique.CONTRATS, droit = Droit.CONSULTER)
    @LogMetier
    public MonCompteResponse lire(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return service.lire(authorization);
    }

    @PutMapping("/mon-compte")
    @Acces(rubrique = Rubrique.CONTRATS, droit = Droit.CONSULTER)
    @LogMetier
    public MonCompteResponse modifier(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @Valid @RequestBody MonCompteRequest demande) {
        return service.modifier(authorization, demande);
    }
}
