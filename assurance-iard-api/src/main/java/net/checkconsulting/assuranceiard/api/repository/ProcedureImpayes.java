package net.checkconsulting.assuranceiard.api.repository;

import java.util.Optional;
import net.checkconsulting.assuranceiard.api.model.ProcedureImpaye;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** US-65 : accès à la table procedure_impaye. */
public interface ProcedureImpayes extends JpaRepository<ProcedureImpaye, Long> {

    @Query(value = """
            SELECT * FROM procedure_impaye
            WHERE contrat_id = :contratId
              AND resiliation_le IS NULL AND regularisee_le IS NULL
            LIMIT 1""", nativeQuery = true)
    Optional<ProcedureImpaye> activeParContrat(@Param("contratId") long contratId);
}
