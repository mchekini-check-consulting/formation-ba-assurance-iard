package net.checkconsulting.assuranceiard.api.repository;

import java.time.Instant;
import net.checkconsulting.assuranceiard.api.model.RelancePiece;
import org.springframework.data.jpa.repository.JpaRepository;

/** US-17 : relances de pièces manquantes déjà faites. */
public interface RelancePieceRepository extends JpaRepository<RelancePiece, Long> {

    boolean existsByContratIdAndPalierAndDateDepart(Long contratId, String palier, Instant dateDepart);
}
