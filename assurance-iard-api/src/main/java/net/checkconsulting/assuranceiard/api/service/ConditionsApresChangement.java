package net.checkconsulting.assuranceiard.api.service;

import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.model.Document;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import net.checkconsulting.assuranceiard.api.service.document.DocumentsGeneresService;
import net.checkconsulting.assuranceiard.api.service.document.MotifRegeneration;
import net.checkconsulting.assuranceiard.api.service.document.RegenerationContratService;
import org.springframework.stereotype.Component;

/**
 * US-66, AC5 : après un changement de coordonnées, nouvelle version des conditions particulières de chaque contrat
 * (méthode d'US-21, motif COORDONNEES), puis un seul e-mail avec tous les PDF (décision PO). Rien ne remonte au
 * client : un contrat en échec n'empêche pas les autres ; un PDF pas encore produit est repris par T-03
 * (sans e-mail, décision PO).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConditionsApresChangement {

    private final RegenerationContratService regeneration;
    private final DocumentsGeneresService documentsGeneres;
    private final DonneesContratRepository contrats;
    private final EnvoiConditionsApresChangement envoi;

    @LogMetier
    public void regenererEtEnvoyer(List<Long> contratIds, String email, String prenom) {
        List<EnvoiConditionsApresChangement.Conditions> jointes = contratIds.stream()
                .map(this::regenerer)
                .filter(Objects::nonNull)
                .toList();
        if (!jointes.isEmpty()) {
            envoyer(email, prenom, jointes);
        }
    }

    /** Le PDF de la nouvelle version ; null s'il n'a pas pu être produit. */
    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    private EnvoiConditionsApresChangement.Conditions regenerer(long contratId) {
        try {
            Document document = regeneration.regenererSansEnvoi(contratId, MotifRegeneration.COORDONNEES);
            if (!Boolean.TRUE.equals(document.getStocke())) {
                return null;
            }
            DocumentService.Fichier fichier = documentsGeneres.telecharger(document.getId());
            return new EnvoiConditionsApresChangement.Conditions(contrats.numero(contratId).orElseThrow(),
                    document.getVersion(), fichier.nom(), fichier.contenu());
        } catch (RuntimeException erreur) {
            log.warn("Conditions particulières non régénérées après un changement de coordonnées : contrat={} ({})",
                    contratId, erreur.getClass().getSimpleName());
            return null;
        }
    }

    /** Un échec d'envoi ne remet en cause ni la modification ni les nouvelles versions. */
    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    private void envoyer(String email, String prenom, List<EnvoiConditionsApresChangement.Conditions> jointes) {
        try {
            envoi.envoyer(email, prenom, jointes);
        } catch (RuntimeException erreur) {
            log.warn("E-mail du changement de coordonnées non envoyé : {} document(s) ({})", jointes.size(),
                    erreur.getClass().getSimpleName());
        }
    }
}
