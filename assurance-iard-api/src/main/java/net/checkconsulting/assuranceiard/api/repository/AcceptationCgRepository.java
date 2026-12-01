package net.checkconsulting.assuranceiard.api.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.model.AcceptationCg;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** US-67 : accès à la table acceptation_cg. */
public interface AcceptationCgRepository extends JpaRepository<AcceptationCg, Long> {

    /** Proposition en cours pour ce contrat (au plus une, les CG remplacées ayant été clôturées). */
    Optional<AcceptationCg> findByContratIdAndEtat(Long contratId, String etat);

    /** True si ce contrat a une proposition en cours (bannière côté frontend). */
    boolean existsByContratIdAndEtat(Long contratId, String etat);

    /**
     * Contrats AUTO éligibles sans ligne pour ce document CG : produit = référence de la CG (AUTO/HABITATION),
     * statut actif, signés avant la publication de la CG, sans entrée existante pour ce document.
     */
    @Query(value = """
            SELECT c.id FROM contrat c
            WHERE c.produit = :produit
              AND c.statut IN ('ACTIF', 'ACTIF_JUSTIFICATIFS_ATTENDUS')
              AND (c.signe_le IS NULL OR c.signe_le < :dateCg)
              AND NOT EXISTS (
                SELECT 1 FROM acceptation_cg a
                WHERE a.contrat_id = c.id AND a.document_cg_id = :documentCgId
              )
            ORDER BY c.id""", nativeQuery = true)
    List<Long> contratsAProposer(@Param("documentCgId") Long documentCgId,
            @Param("dateCg") Instant dateCg, @Param("produit") String produit);

    /**
     * Propositions à relancer à J+15 : PROPOSE, pas encore relancées, dépassant la limite de date,
     * contrat encore actif.
     */
    @Query(value = """
            SELECT a.id FROM acceptation_cg a
            JOIN contrat c ON c.id = a.contrat_id
            WHERE a.etat = 'PROPOSE'
              AND a.date_relance_j15 IS NULL
              AND a.date_proposition <= :limite
              AND c.statut IN ('ACTIF', 'ACTIF_JUSTIFICATIFS_ATTENDUS')
            ORDER BY a.id""", nativeQuery = true)
    List<Long> aRelancerJ15(@Param("limite") Instant limite);

    /**
     * Propositions à relancer à J+30 : PROPOSE, pas encore relancées au palier 30, dépassant la limite,
     * contrat encore actif.
     */
    @Query(value = """
            SELECT a.id FROM acceptation_cg a
            JOIN contrat c ON c.id = a.contrat_id
            WHERE a.etat = 'PROPOSE'
              AND a.date_relance_j30 IS NULL
              AND a.date_proposition <= :limite
              AND c.statut IN ('ACTIF', 'ACTIF_JUSTIFICATIFS_ATTENDUS')
            ORDER BY a.id""", nativeQuery = true)
    List<Long> aRelancerJ30(@Param("limite") Instant limite);

    /**
     * Clôture les propositions dont la CG a été remplacée par une version plus récente : le client doit accepter
     * la version en vigueur, pas une version dépassée.
     */
    @Modifying
    @Query(value = """
            UPDATE acceptation_cg a
            SET etat = 'ECHEC_DEFINITIF', date_modification = NOW()
            FROM document d
            WHERE a.document_cg_id = d.id
              AND d.statut = 'REMPLACE'
              AND a.etat = 'PROPOSE'""", nativeQuery = true)
    int clorerSupersedees();
}
