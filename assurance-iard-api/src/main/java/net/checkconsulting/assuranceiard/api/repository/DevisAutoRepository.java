package net.checkconsulting.assuranceiard.api.repository;

import java.util.Collection;
import java.util.List;
import net.checkconsulting.assuranceiard.api.logging.LogMetier;
import net.checkconsulting.assuranceiard.api.model.DevisAuto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** T-05 : accès à la table de {@link DevisAuto} (requêtes ajoutées avec les fonctionnalités du sprint 2). */
public interface DevisAutoRepository extends JpaRepository<DevisAuto, Long> {

    /** US-18 : partie auto de ces devis (véhicule). */
    @LogMetier
    List<DevisAuto> findByDevisIdIn(Collection<Long> devis);

    /**
     * US-68 : « Mes devis », devis auto du client (rattachés à son compte par la fiche souscripteur, étape 4), les
     * plus récents d'abord. Un devis sans formule choisie ni fin de validité est incomplet : il n'est pas montré.
     */
    @LogMetier
    @Query("""
            SELECT d FROM DevisAuto d
            WHERE d.dateFinValidite IS NOT NULL AND d.formuleChoisie IS NOT NULL
              AND d.id IN (SELECT s.devisAutoId FROM SouscripteurAuto s WHERE s.compteId = :compteId)
            ORDER BY d.dateCreation DESC, d.id DESC""")
    List<DevisAuto> duCompte(@Param("compteId") Long compteId);
}
