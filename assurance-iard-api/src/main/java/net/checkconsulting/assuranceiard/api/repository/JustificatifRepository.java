package net.checkconsulting.assuranceiard.api.repository;

import java.util.List;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.DossierSouscription;
import net.checkconsulting.assuranceiard.api.model.Justificatif;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JustificatifRepository extends JpaRepository<Justificatif, Long> {

    Optional<Justificatif> findByDossierAndCategorie(DossierSouscription dossier, String categorie);

    List<Justificatif> findByDossier(DossierSouscription dossier);

    /** US-04 : justificatifs habitation d'un client. */
    List<Justificatif> findByDossierCompteOrderByIdDesc(Compte compte);

    /** US-69 : justificatifs d'un contrat auto. */
    List<Justificatif> findByContrat(Contrat contrat);

    /** US-69 : vérifier si une pièce auto est déjà déposée pour ce contrat. */
    Optional<Justificatif> findByContratAndCategorie(Contrat contrat, String categorie);

    /** US-69 : justificatifs auto d'un client (via contrat.compte). */
    List<Justificatif> findByContratCompteOrderByIdDesc(Compte compte);

    /** IA-241 : justificatifs encore disponibles dont le contenu n'est pas en base (déposés avant IA-241). */
    @Query("""
            SELECT j.id FROM Justificatif j WHERE j.statut = 'DISPONIBLE'
            AND NOT EXISTS (SELECT 1 FROM JustificatifContenu c WHERE c.justificatifId = j.id)
            ORDER BY j.id""")
    List<Long> sansContenu();

    /**
     * US-04 : compte propriétaire du justificatif.
     * US-69 : un justificatif peut être rattaché à un dossier_souscription (habitation) ou directement à un contrat
     * (auto) ; on remonte le compte_id dans les deux cas via COALESCE.
     */
    @Query(nativeQuery = true, value = """
            SELECT COALESCE(ds.compte_id, c.compte_id)
            FROM justificatif j
            LEFT JOIN dossier_souscription ds ON ds.id = j.dossier_id
            LEFT JOIN contrat c ON c.id = j.contrat_id
            WHERE j.id = :id""")
    List<Long> proprietaires(@Param("id") Long id);
}
