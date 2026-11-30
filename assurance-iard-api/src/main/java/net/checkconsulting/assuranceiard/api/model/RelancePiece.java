package net.checkconsulting.assuranceiard.api.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * US-17 : une relance de pièces manquantes déjà faite (e-mail J3, J10, J20 ou alerte gestionnaire J30), pour un
 * contrat et un point de départ. Unique par (contrat, palier, point de départ) : jamais envoyée deux fois (RG5).
 */
@Entity
@Table(name = "relance_piece")
@Getter
@Setter
@NoArgsConstructor
public class RelancePiece {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "contrat_id", nullable = false)
    private Long contratId;

    @Column(nullable = false, length = 3)
    private String palier;

    @Column(name = "date_depart", nullable = false)
    private Instant dateDepart;

    @Column(name = "date_traitement", nullable = false)
    private Instant dateTraitement;
}
