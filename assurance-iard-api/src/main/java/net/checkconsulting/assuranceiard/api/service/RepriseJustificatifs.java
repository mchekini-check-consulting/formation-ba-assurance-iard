package net.checkconsulting.assuranceiard.api.service;

import java.io.UncheckedIOException;
import java.time.Clock;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.checkconsulting.assuranceiard.api.model.Justificatif;
import net.checkconsulting.assuranceiard.api.repository.JustificatifRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

/**
 * IA-241 : au démarrage, chaque justificatif encore DISPONIBLE dont le contenu n'est pas en base (déposé avant
 * IA-241) est
 * <ul>
 *   <li>importé en base si son fichier existe encore dans l'ancien dossier ;</li>
 *   <li>sinon passé au statut FICHIER_PERDU : le client voit qu'il doit le déposer à nouveau.</li>
 * </ul>
 * Rejouable : un justificatif traité n'est plus jamais repris. Un justificatif par transaction ; une erreur de lecture
 * du disque le laisse tel quel (repris au démarrage suivant). Le journal ne contient que des nombres.
 *
 * <p>Exécuté avant les données de recette ({@link DonneesRecette}), qui redéposent les justificatifs de test.
 */
@Slf4j
@Component
@Order(RepriseJustificatifs.ORDRE)
@RequiredArgsConstructor
public class RepriseJustificatifs implements ApplicationRunner {

    static final int ORDRE = DonneesRecette.ORDRE - 1;

    /** Ce qu'un passage a fait, en nombres seulement. */
    public record Bilan(int importes, int perdus, int enErreur) {
    }

    private enum Resultat { IMPORTE, PERDU, EN_ERREUR, DEJA_TRAITE }

    private final JustificatifRepository justificatifs;
    private final StockageJustificatifs stockage;
    private final TransactionOperations transaction;
    private final Clock horloge;

    @Override
    public void run(ApplicationArguments arguments) {
        reprendre();
    }

    /** Un passage de la reprise. */
    public Bilan reprendre() {
        List<Long> aReprendre = justificatifs.sansContenu();
        int importes = 0;
        int perdus = 0;
        int enErreur = 0;
        for (Long id : aReprendre) {
            switch (traiter(id)) {
                case IMPORTE -> importes++;
                case PERDU -> perdus++;
                case EN_ERREUR -> enErreur++;
                case DEJA_TRAITE -> { }
            }
        }
        if (!aReprendre.isEmpty()) {
            log.info("Reprise des justificatifs : {} importés en base, {} passés en FICHIER_PERDU, {} en erreur",
                    importes, perdus, enErreur);
        }
        return new Bilan(importes, perdus, enErreur);
    }

    private Resultat traiter(Long id) {
        try {
            Resultat resultat = transaction.execute(etat -> justificatifs.findById(id)
                    .filter(justificatif -> Justificatif.DISPONIBLE.equals(justificatif.getStatut()))
                    .filter(justificatif -> stockage.lire(justificatif).isEmpty())
                    .map(this::reprendre)
                    .orElse(Resultat.DEJA_TRAITE));
            return resultat == null ? Resultat.DEJA_TRAITE : resultat;
        } catch (UncheckedIOException erreurDisque) {
            return Resultat.EN_ERREUR;
        }
    }

    private Resultat reprendre(Justificatif justificatif) {
        return stockage.lireAncienFichier(justificatif.getCleStockage())
                .map(contenu -> {
                    stockage.stocker(justificatif, contenu);
                    return Resultat.IMPORTE;
                })
                .orElseGet(() -> {
                    justificatif.setStatut(Justificatif.FICHIER_PERDU);
                    // US-17 : point de départ des relances de cette pièce.
                    justificatif.setDatePerte(horloge.instant());
                    return Resultat.PERDU;
                });
    }
}
