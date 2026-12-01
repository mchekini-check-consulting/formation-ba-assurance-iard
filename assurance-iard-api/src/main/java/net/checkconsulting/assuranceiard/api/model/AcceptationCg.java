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
 * US-67 : suivi de l'acceptation des nouvelles conditions générales par un contrat. Une ligne par couple
 * (contrat, version CG), avec contrainte unique. etat : PROPOSE, ACCEPTE, ECHEC_DEFINITIF.
 */
@Entity
@Table(name = "acceptation_cg")
@Getter
@Setter
@NoArgsConstructor
public class AcceptationCg extends EntiteHorodatee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "contrat_id", nullable = false)
    private Long contratId;

    @Column(name = "document_cg_id", nullable = false)
    private Long documentCgId;

    @Column(nullable = false, length = 20)
    private String etat;

    @Column(name = "date_proposition", nullable = false)
    private Instant dateProposition;

    @Column(name = "date_relance_j15")
    private Instant dateRelanceJ15;

    @Column(name = "date_relance_j30")
    private Instant dateRelanceJ30;

    @Column(name = "date_acceptation")
    private Instant dateAcceptation;

    @Column(name = "nombre_echecs", nullable = false)
    private int nombreEchecs;
}
