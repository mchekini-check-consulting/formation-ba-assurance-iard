package net.checkconsulting.assuranceiard.api.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.config.JustificatifsProperties;
import net.checkconsulting.assuranceiard.api.model.Justificatif;
import net.checkconsulting.assuranceiard.api.model.JustificatifContenu;
import net.checkconsulting.assuranceiard.api.repository.JustificatifContenuRepository;
import net.checkconsulting.assuranceiard.api.service.sinistre.PiecesJointesSinistreService;
import net.checkconsulting.assuranceiard.api.utils.TypesFichier;
import org.springframework.stereotype.Service;

/**
 * IA-241 : le fichier d'un justificatif est conservé en base (table justificatif_contenu), comme les PDF générés
 * (T-03) et les pièces jointes de sinistre (US-24), avec son empreinte SHA-256. Clé :
 * {@code base:justificatif_contenu/<id du justificatif>}.
 *
 * <p>L'ancien dossier de fichiers (JUSTIFICATIFS_DOSSIER) n'est plus que lu, par la reprise des justificatifs déposés
 * avant IA-241 ({@link RepriseJustificatifs}) : rien n'y est plus écrit.
 */
@Service
public class StockageJustificatifs {

    public static final String PREFIXE_CLE = "base:justificatif_contenu/";

    private final JustificatifContenuRepository contenus;
    private final Path ancienDossier;

    public StockageJustificatifs(JustificatifContenuRepository contenus, JustificatifsProperties reglages) {
        this.contenus = contenus;
        this.ancienDossier = Path.of(reglages.dossier()).toAbsolutePath().normalize();
    }

    /**
     * Range le fichier en base (remplace le précédent) et met à jour la clé, l'empreinte et le statut du justificatif,
     * qui doit déjà avoir son identifiant.
     */
    public void stocker(Justificatif justificatif, byte[] contenu) {
        JustificatifContenu ligne = contenus.findByJustificatifId(justificatif.getId())
                .orElseGet(JustificatifContenu::new);
        ligne.setJustificatifId(justificatif.getId());
        ligne.setContenu(contenu);
        ligne.setTailleOctets(contenu.length);
        contenus.save(ligne);
        justificatif.setCleStockage(PREFIXE_CLE + justificatif.getId());
        justificatif.setEmpreinte(PiecesJointesSinistreService.empreinte(contenu));
        justificatif.setStatut(Justificatif.DISPONIBLE);
        justificatif.setDatePerte(null);
    }

    /** Le fichier en base ; vide s'il n'y est pas. */
    public Optional<byte[]> lire(Justificatif justificatif) {
        return contenus.findByJustificatifId(justificatif.getId()).map(JustificatifContenu::getContenu);
    }

    /**
     * Le fichier déposé avant IA-241 dans l'ancien dossier, s'il existe encore et peut être gardé en base (1 octet à
     * 5 Mo) ; vide sinon. Une clé qui sortirait du dossier n'est jamais lue.
     */
    public Optional<byte[]> lireAncienFichier(String cle) {
        if (cle == null || cle.isBlank() || cle.startsWith(PREFIXE_CLE)) {
            return Optional.empty();
        }
        Path fichier = ancienDossier.resolve(cle).normalize();
        if (!fichier.startsWith(ancienDossier) || !Files.isRegularFile(fichier)) {
            return Optional.empty();
        }
        try {
            long taille = Files.size(fichier);
            if (taille == 0 || taille > TypesFichier.TAILLE_MAX) {
                return Optional.empty();
            }
            return Optional.of(Files.readAllBytes(fichier));
        } catch (IOException erreur) {
            throw new UncheckedIOException(erreur);
        }
    }
}
