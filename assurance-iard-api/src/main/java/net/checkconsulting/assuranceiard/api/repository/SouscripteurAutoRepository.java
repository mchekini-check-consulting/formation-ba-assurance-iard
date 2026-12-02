package net.checkconsulting.assuranceiard.api.repository;

import java.util.List;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.model.SouscripteurAuto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** US-31 : accès à la table souscripteur_auto. */
public interface SouscripteurAutoRepository extends JpaRepository<SouscripteurAuto, Long> {

    Optional<SouscripteurAuto> findByDevisAutoId(Long devisAutoId);

    /** US-66 : la fiche la plus récemment saisie par ce client (adresse proposée dans « Mon compte »). */
    Optional<SouscripteurAuto> findFirstByCompteIdOrderByDateModificationDescIdDesc(Long compteId);

    /** US-68 (US-04) : compte propriétaire d'un devis auto, celui de son souscripteur. */
    @Query("SELECT s.compteId FROM SouscripteurAuto s WHERE s.devisAutoId = :devisAutoId AND s.compteId IS NOT NULL")
    List<Long> proprietaires(@Param("devisAutoId") Long devisAutoId);
}
