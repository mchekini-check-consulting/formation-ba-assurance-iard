package net.checkconsulting.assuranceiard.api.resource;

import java.util.List;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.dto.DevisAutoDetailResponse;
import net.checkconsulting.assuranceiard.api.dto.DevisAutoResumeResponse;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.model.Droit;
import net.checkconsulting.assuranceiard.api.model.Rubrique;
import net.checkconsulting.assuranceiard.api.securite.Acces;
import net.checkconsulting.assuranceiard.api.securite.TypeRessource;
import net.checkconsulting.assuranceiard.api.service.DevisAutoClientService;
import net.checkconsulting.assuranceiard.api.service.DevisAutoPdfService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * US-68 : devis auto du client connecté (Mes devis, détail, PDF). Le contrôle de propriétaire (US-04) refuse et
 * journalise l'accès au devis d'un autre client.
 */
@RestController
@RequiredArgsConstructor
public class DevisAutoClientResource {

    private static final String CHEMIN = "/devis/auto-enregistres";
    private static final String NOM_PDF = "devis-auto-assureasy.pdf";

    private final DevisAutoClientService service;
    private final DevisAutoPdfService pdf;

    @GetMapping(CHEMIN)
    @Acces(rubrique = Rubrique.DEVIS, droit = Droit.CONSULTER)
    @LogMetier(action = "Consultation de mes devis auto : {resultat.taille|devis}")
    public List<DevisAutoResumeResponse> lister(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return service.lister(authorization);
    }

    @GetMapping(CHEMIN + "/{id}")
    @Acces(rubrique = Rubrique.DEVIS, droit = Droit.CONSULTER, ressource = TypeRessource.DEVIS_AUTO, identifiant = "id")
    @LogMetier(action = "Détail d'un devis auto : devis n°{id}")
    public DevisAutoDetailResponse detail(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long id) {
        return service.detail(authorization, id);
    }

    @GetMapping(CHEMIN + "/{id}/pdf")
    @Acces(rubrique = Rubrique.DEVIS, droit = Droit.CONSULTER, ressource = TypeRessource.DEVIS_AUTO, identifiant = "id")
    @LogMetier(action = "Téléchargement d'un devis auto (PDF) : devis n°{id}")
    public ResponseEntity<byte[]> telecharger(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long id) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(NOM_PDF).build().toString())
                .body(pdf.generer(service.dossier(authorization, id)));
    }
}
