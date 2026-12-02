package net.checkconsulting.assuranceiard.api.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import net.checkconsulting.assuranceiard.api.config.PiecesProperties;
import net.checkconsulting.assuranceiard.api.dto.DonneesContrat;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.Justificatif;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import net.checkconsulting.assuranceiard.api.repository.JustificatifRepository;
import org.springframework.stereotype.Component;

/**
 * US-17/US-69 : pièces à fournir d'un contrat (habitation ou auto). Une pièce est à fournir si elle n'a jamais été
 * déposée, ou si son fichier est perdu (FICHIER_PERDU, IA-241) sans nouveau dépôt.
 */
@Component
@RequiredArgsConstructor
public class PiecesManquantes {

    /** Les justificatifs d'une souscription habitation (US-04, US-13) : catégorie et nom affiché au client. */
    static final Map<String, String> PIECES_HABITATION = Map.of(
            "identite", "Pièce d'identité",
            "domicile", "Justificatif de domicile");
    private static final List<String> ORDRE = List.of("identite", "domicile");

    private final JustificatifRepository justificatifs;
    private final PiecesProperties pieces;
    private final DonneesContratRepository donneesContrats;

    /** Pièces à fournir (noms seulement) et point de départ de leurs relances ; aucune pièce : rien à relancer. */
    public record Etat(List<String> pieces, Instant depart) {

        static final Etat COMPLET = new Etat(List.of(), null);

        public boolean complet() {
            return pieces.isEmpty();
        }
    }

    /** Correctif US-17 : vrai si la catégorie est une pièce attendue d'une souscription habitation. */
    public static boolean estAttendue(String categorie) {
        return PIECES_HABITATION.containsKey(categorie);
    }

    /**
     * Correctif US-17 : catégories des pièces attendues jamais déposées pour ce contrat habitation (aucune ligne
     * justificatif), dans l'ordre d'affichage. Une pièce perdue n'en fait pas partie : elle a sa ligne « Déposer à
     * nouveau » (IA-241).
     */
    public List<String> jamaisDeposees(Contrat contrat) {
        if (contrat.getDossier() == null) {
            return List.of();
        }
        List<String> deposees = justificatifs.findByDossier(contrat.getDossier()).stream()
                .map(Justificatif::getCategorie)
                .toList();
        return ORDRE.stream().filter(categorie -> !deposees.contains(categorie)).toList();
    }

    public Etat pour(Contrat contrat) {
        if (contrat.getDateDepartRelances() == null) {
            return Etat.COMPLET;
        }
        if (contrat.getDossier() != null) {
            return pourHabitation(contrat);
        }
        return pourAuto(contrat);
    }

    private Etat pourHabitation(Contrat contrat) {
        List<Justificatif> deposes = justificatifs.findByDossier(contrat.getDossier());
        List<String> manquantes = new ArrayList<>();
        Instant depart = null;
        for (String categorie : ORDRE) {
            List<Justificatif> deCetteCategorie = deposes.stream()
                    .filter(justificatif -> categorie.equals(justificatif.getCategorie()))
                    .toList();
            if (deCetteCategorie.stream().anyMatch(justificatif -> !justificatif.estPerdu())) {
                continue;
            }
            Instant departPiece = deCetteCategorie.stream()
                    .map(Justificatif::getDatePerte)
                    .filter(Objects::nonNull)
                    .max(Instant::compareTo)
                    .orElse(contrat.getDateDepartRelances());
            manquantes.add(PIECES_HABITATION.get(categorie));
            depart = depart == null || departPiece.isBefore(depart) ? departPiece : depart;
        }
        return manquantes.isEmpty() ? Etat.COMPLET : new Etat(List.copyOf(manquantes), depart);
    }

    private Etat pourAuto(Contrat contrat) {
        DonneesContrat.Conducteur conducteur = donneesContrats.lire(contrat.getId())
                .map(DonneesContrat::conducteur).orElse(null);
        boolean avecReleve = conducteur != null
                && conducteur.anneesAssurance() != null && conducteur.anneesAssurance() > 0;
        List<String> deposees = justificatifs.findByContrat(contrat).stream()
                .filter(j -> !j.estPerdu())
                .map(Justificatif::getCategorie)
                .toList();
        List<String> manquantes = pieces.auto().entrySet().stream()
                .filter(e -> !PiecesProperties.RELEVE_INFO.equals(e.getKey()) || avecReleve)
                .filter(e -> !deposees.contains(e.getKey()))
                .map(Map.Entry::getValue)
                .toList();
        if (manquantes.isEmpty()) return Etat.COMPLET;
        return new Etat(manquantes, contrat.getDateDepartRelances());
    }
}
