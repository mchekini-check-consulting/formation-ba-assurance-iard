package net.checkconsulting.assuranceiard.api.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.checkconsulting.assuranceiard.api.config.ConnexionProperties;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.RelancePiece;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.RelancePieceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * US-17, AC5 à AC7 : relance des pièces manquantes des contrats habitation. E-mail au client à J+3, J+10 et J+20 du
 * point de départ ({@link PiecesManquantes}), alerte au gestionnaire à J+30 ; plus rien dès que toutes les pièces sont
 * déposées.
 *
 * <p>RG5 : idempotent (chaque relance est enregistrée dans relance_piece, unique par contrat, palier et point de
 * départ : elle n'est jamais refaite) ; chaque contrat est traité dans sa propre transaction, une erreur n'arrête pas
 * les autres. Un jour manqué n'envoie que le palier le plus récent. RG6 : le journal ne contient que des nombres.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RelancesPiecesService {

    static final String PAGE_MES_DOCUMENTS = "/espace-client/documents";
    private static final ZoneId FRANCE = ZoneId.of("Europe/Paris");

    /** RG4 (validé PO le 30/11/2026) : relances à J+3, J+10 et J+20, alerte gestionnaire à J+30. */
    enum Palier {
        J3(3), J10(10), J20(20), J30(30);

        private final int jours;

        Palier(int jours) {
            this.jours = jours;
        }

        /** Le dernier palier atteint après ce nombre de jours ; vide avant J+3. */
        static Optional<Palier> atteint(long jours) {
            return Arrays.stream(values())
                    .filter(palier -> jours >= palier.jours)
                    .max(Comparator.comparingInt(palier -> palier.jours));
        }
    }

    /** Ce qu'un passage a fait, en nombres seulement. */
    public record Bilan(int examines, int relances, int alertes, int erreurs) {
    }

    private enum Resultat { RELANCE, ALERTE, RIEN }

    private final ContratRepository contrats;
    private final RelancePieceRepository relances;
    private final PiecesManquantes piecesManquantes;
    private final EnvoiRelancePieces envoi;
    private final ConnexionProperties proprietes;
    private final TransactionOperations transaction;
    private final Clock horloge;

    /** Un passage du traitement sur tous les contrats habitation en cours. */
    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    public Bilan executer() {
        List<Long> aExaminer = contrats.aRelancer();
        int relancesEnvoyees = 0;
        int alertes = 0;
        int erreurs = 0;
        for (Long id : aExaminer) {
            try {
                Resultat resultat = transaction.execute(etat -> traiter(id));
                if (resultat == Resultat.RELANCE) {
                    relancesEnvoyees++;
                } else if (resultat == Resultat.ALERTE) {
                    alertes++;
                }
            } catch (RuntimeException erreur) {
                erreurs++;
                log.warn("layer=service Relance des pièces en erreur : contrat={}", id);
            }
        }
        Bilan bilan = new Bilan(aExaminer.size(), relancesEnvoyees, alertes, erreurs);
        log.info("layer=service Relances des pièces manquantes : examines={}, relances={}, alertes={}, erreurs={}",
                bilan.examines(), bilan.relances(), bilan.alertes(), bilan.erreurs());
        return bilan;
    }

    /**
     * AC7 : vrai si l'alerte J+30 a été levée par le traitement pour le cycle en cours et que des pièces manquent
     * toujours (le dépôt des pièces fait disparaître la mention).
     */
    public boolean alerteActive(Contrat contrat) {
        PiecesManquantes.Etat etat = piecesManquantes.pour(contrat);
        return !etat.complet()
                && relances.existsByContratIdAndPalierAndDateDepart(contrat.getId(), Palier.J30.name(), etat.depart());
    }

    private Resultat traiter(Long id) {
        Contrat contrat = contrats.findById(id).orElse(null);
        if (contrat == null) {
            return Resultat.RIEN;
        }
        PiecesManquantes.Etat etat = piecesManquantes.pour(contrat);
        if (etat.complet()) {
            return Resultat.RIEN;
        }
        Optional<Palier> palier = Palier.atteint(joursDepuis(etat.depart()));
        if (palier.isEmpty()
                || relances.existsByContratIdAndPalierAndDateDepart(id, palier.get().name(), etat.depart())) {
            return Resultat.RIEN;
        }
        enregistrer(id, palier.get(), etat.depart());
        if (palier.get() == Palier.J30) {
            return Resultat.ALERTE;
        }
        // Envoyé après l'enregistrement : si l'envoi échoue, la transaction annule l'enregistrement et la relance
        // sera retentée au prochain passage.
        Compte client = contrat.getDossier() != null ? contrat.getDossier().getCompte() : contrat.getCompte();
        envoi.envoyer(client.getEmail(), contrat.getNumero(), etat.pieces(),
                proprietes.urlFrontend() + PAGE_MES_DOCUMENTS);
        return Resultat.RELANCE;
    }

    private long joursDepuis(Instant depart) {
        LocalDate debut = LocalDate.ofInstant(depart, FRANCE);
        return ChronoUnit.DAYS.between(debut, LocalDate.now(horloge.withZone(FRANCE)));
    }

    private void enregistrer(Long contratId, Palier palier, Instant depart) {
        RelancePiece relance = new RelancePiece();
        relance.setContratId(contratId);
        relance.setPalier(palier.name());
        relance.setDateDepart(depart);
        relance.setDateTraitement(horloge.instant());
        relances.saveAndFlush(relance);
    }
}
