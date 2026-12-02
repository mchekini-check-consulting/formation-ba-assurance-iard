package net.checkconsulting.assuranceiard.api.securite;

import java.util.Set;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.repository.SouscripteurAutoRepository;
import org.springframework.stereotype.Component;

/**
 * US-68 (contrôle d'accès de l'US-04) : un devis auto appartient au compte de son souscripteur. Un identifiant qui
 * n'est pas un nombre, ou un devis sans souscripteur rattaché à un compte, ne désigne aucun propriétaire : la route
 * répond « introuvable ».
 */
@Component
@RequiredArgsConstructor
public class ProprietairesDevisAuto implements RessourceProtegee {

    private final SouscripteurAutoRepository repository;

    @Override
    public TypeRessource type() {
        return TypeRessource.DEVIS_AUTO;
    }

    @Override
    public Set<Long> proprietaires(String identifiant) {
        return Identifiants.nombre(identifiant).map(id -> Set.copyOf(repository.proprietaires(id))).orElse(Set.of());
    }
}
