package net.checkconsulting.assuranceiard.api.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import net.checkconsulting.assuranceiard.api.exception.InformationRefuseeException;
import net.checkconsulting.assuranceiard.api.utils.TypesFichier;
import org.springframework.web.multipart.MultipartFile;

/**
 * US-13, RG4 : un justificatif est un PDF, JPG ou PNG de 5 Mo maximum, contrôlé sur son contenu réel. Commun au
 * premier dépôt (US-13) et au nouveau dépôt d'un fichier perdu (IA-241).
 */
public final class ControleJustificatif {

    static final String ATTENDU = "Déposez un fichier PDF, JPG ou PNG de 5 Mo maximum.";
    private static final int LONGUEUR_NOM_MAX = 255;

    /** Un fichier accepté : nom affiché (255 caractères au plus), type réel et contenu. */
    public record FichierControle(String nom, String type, byte[] contenu) {
    }

    private ControleJustificatif() {
    }

    /** @throws InformationRefuseeException sur {@code champ} si le fichier est refusé */
    public static FichierControle controler(String champ, MultipartFile fichier) {
        if (fichier.getSize() > TypesFichier.TAILLE_MAX) {
            throw new InformationRefuseeException(champ, "Ce fichier dépasse 5 Mo. " + ATTENDU);
        }
        byte[] contenu = lireContenu(fichier);
        String nom = fichier.getOriginalFilename();
        String type = TypesFichier.typeReel(contenu)
                .filter(trouve -> TypesFichier.extensionAcceptee(nom))
                .orElseThrow(() -> new InformationRefuseeException(champ, "Ce format n'est pas accepté. " + ATTENDU));
        return new FichierControle(nom.substring(0, Math.min(nom.length(), LONGUEUR_NOM_MAX)), type, contenu);
    }

    private static byte[] lireContenu(MultipartFile fichier) {
        try {
            return fichier.getBytes();
        } catch (IOException erreur) {
            throw new UncheckedIOException(erreur);
        }
    }
}
