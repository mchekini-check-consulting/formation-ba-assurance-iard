package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import net.checkconsulting.assuranceiard.api.config.PiecesProperties;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.model.Justificatif;
import net.checkconsulting.assuranceiard.api.repository.DonneesContratRepository;
import net.checkconsulting.assuranceiard.api.repository.JustificatifRepository;
import org.junit.jupiter.api.Test;

/** US-17 : pièces à fournir d'un contrat habitation et point de départ de leurs relances. */
class PiecesManquantesTest {

    private static final Instant SIGNATURE = Instant.parse("2026-11-01T10:00:00Z");
    private static final Instant PERTE = Instant.parse("2026-11-20T10:00:00Z");

    private final JustificatifRepository justificatifs = mock(JustificatifRepository.class);
    private final PiecesManquantes pieces = new PiecesManquantes(
            justificatifs, mock(PiecesProperties.class), mock(DonneesContratRepository.class));
    private final DossierSouscription dossier = new DossierSouscription();

    private Contrat contrat() {
        Contrat contrat = new Contrat();
        contrat.setDossier(dossier);
        contrat.setDateDepartRelances(SIGNATURE);
        return contrat;
    }

    private static Justificatif justificatif(String categorie, String statut, Instant perte) {
        Justificatif justificatif = new Justificatif();
        justificatif.setCategorie(categorie);
        justificatif.setStatut(statut);
        justificatif.setDatePerte(perte);
        return justificatif;
    }

    @Test
    void uneDeuxPiecesJamaisDeposeePartDeLaDateDeDepartDuContrat() {
        when(justificatifs.findByDossier(dossier))
                .thenReturn(List.of(justificatif("identite", Justificatif.DISPONIBLE, null)));

        PiecesManquantes.Etat etat = pieces.pour(contrat());

        assertThat(etat.pieces()).containsExactly("Justificatif de domicile");
        assertThat(etat.depart()).isEqualTo(SIGNATURE);
    }

    @Test
    void unePiecePerduePartDeSaDateDePerte() {
        when(justificatifs.findByDossier(dossier)).thenReturn(List.of(
                justificatif("identite", Justificatif.DISPONIBLE, null),
                justificatif("domicile", Justificatif.FICHIER_PERDU, PERTE)));

        PiecesManquantes.Etat etat = pieces.pour(contrat());

        assertThat(etat.pieces()).containsExactly("Justificatif de domicile");
        assertThat(etat.depart()).isEqualTo(PERTE);
    }

    @Test
    void plusieursPiecesManquantesPartentDuDepartLePlusAncien() {
        when(justificatifs.findByDossier(dossier))
                .thenReturn(List.of(justificatif("domicile", Justificatif.FICHIER_PERDU, PERTE)));

        PiecesManquantes.Etat etat = pieces.pour(contrat());

        assertThat(etat.pieces()).containsExactly("Pièce d'identité", "Justificatif de domicile");
        assertThat(etat.depart()).isEqualTo(SIGNATURE);
    }

    @Test
    void unePiecePerduePuisRedeposeeNEstPlusAFournir() {
        when(justificatifs.findByDossier(dossier)).thenReturn(List.of(
                justificatif("identite", Justificatif.DISPONIBLE, null),
                justificatif("domicile", Justificatif.FICHIER_PERDU, PERTE),
                justificatif("domicile", Justificatif.DISPONIBLE, null)));

        assertThat(pieces.pour(contrat()).complet()).isTrue();
    }

    @Test
    void unePiecePerdueSansDateDePertePartDuDepartDuContrat() {
        when(justificatifs.findByDossier(dossier)).thenReturn(List.of(
                justificatif("identite", Justificatif.DISPONIBLE, null),
                justificatif("domicile", Justificatif.FICHIER_PERDU, null)));

        assertThat(pieces.pour(contrat()).depart()).isEqualTo(SIGNATURE);
    }

    @Test
    void unContratSansDossierOuSansDepartNEstJamaisRelance() {
        Contrat auto = new Contrat();
        Contrat nonSigne = new Contrat();
        nonSigne.setDossier(dossier);

        assertThat(pieces.pour(auto).complet()).isTrue();
        assertThat(pieces.pour(nonSigne).complet()).isTrue();
    }
}
