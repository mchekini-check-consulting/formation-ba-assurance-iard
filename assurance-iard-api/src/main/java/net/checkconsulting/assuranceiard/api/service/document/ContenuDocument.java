package net.checkconsulting.assuranceiard.api.service.document;

import java.util.ArrayList;
import java.util.List;

/**
 * T-03 : ce qu'un modèle rédige ; la mise en page (charte, pied de page, mentions de l'assureur) est commune.
 *
 * @param titre titre de la première page.
 * @param numero numéro affiché dans le pied de page (n° de contrat, de facture...).
 * @param sections sections dans l'ordre.
 * @param provisoire vrai : chaque page porte la mention « DOCUMENT PROVISOIRE – À REMPLACER PAR LE PO ».
 * @param projet vrai : chaque page porte un bandeau « PROJET – Document non signé » et un filigrane
 *     diagonal « PROJET » (utilisé pour relire un contrat avant signature, sans que le document soit
 *     persisté comme contrat signé).
 */
public record ContenuDocument(String titre, String numero, List<Section> sections, boolean provisoire,
        boolean projet) {

    public ContenuDocument {
        sections = List.copyOf(sections);
    }

    public ContenuDocument(String titre, String numero, List<Section> sections) {
        this(titre, numero, sections, false, false);
    }

    public ContenuDocument(String titre, String numero, List<Section> sections, boolean provisoire) {
        this(titre, numero, sections, provisoire, false);
    }

    /** Le même contenu, marqué comme « projet » pour la relecture avant signature. */
    public ContenuDocument commeProjet() {
        return new ContenuDocument(titre, numero, sections, provisoire, true);
    }

    /** Le même contenu, avec une section ajoutée à la fin. */
    public ContenuDocument avec(Section section) {
        List<Section> toutes = new ArrayList<>(sections);
        toutes.add(section);
        return new ContenuDocument(titre, numero, toutes, provisoire, projet);
    }

    /** Un titre de section et ses lignes (une ligne trop longue passe à la ligne toute seule). */
    public record Section(String titre, List<String> lignes, boolean insecable) {

        public Section {
            lignes = List.copyOf(lignes);
        }

        public Section(String titre, List<String> lignes) {
            this(titre, lignes, false);
        }

        public Section(String titre, String... lignes) {
            this(titre, List.of(lignes), false);
        }

        /** US-68 : cette section ne se coupe jamais entre deux pages (titre et lignes restent ensemble). */
        public static Section insecable(String titre, String... lignes) {
            return new Section(titre, List.of(lignes), true);
        }

        /** Sans l'indicateur de mise en page : l'empreinte des documents déjà produits ne change pas. */
        @Override
        public String toString() {
            return "Section[titre=" + titre + ", lignes=" + lignes + "]";
        }
    }
}
