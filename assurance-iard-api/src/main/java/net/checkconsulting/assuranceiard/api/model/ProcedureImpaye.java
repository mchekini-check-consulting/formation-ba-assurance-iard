package net.checkconsulting.assuranceiard.api.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** US-65 : procédure de gestion des impayés (relance, mise en demeure, suspension, résiliation). */
@Entity
@Table(name = "procedure_impaye")
@Getter
@Setter
@NoArgsConstructor
public class ProcedureImpaye {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "contrat_id", nullable = false)
    private Long contratId;

    @Column(name = "montant_du", nullable = false, precision = 10, scale = 2)
    private BigDecimal montantDu;

    @Column(name = "relance_le")
    private Instant relanceLe;

    @Column(name = "mise_en_demeure_le")
    private Instant miseEnDemeureLe;

    @Column(name = "mise_en_demeure_doc_id")
    private Long miseEnDemereDocId;

    @Column(name = "suspension_le")
    private Instant suspensionLe;

    @Column(name = "resiliation_le")
    private Instant resiliationLe;

    @Column(name = "regularisee_le")
    private Instant regulariseeLe;

    @Column(name = "garanties_reprises_le")
    private Instant garantiesReprisesLe;

    @Column(name = "creee_le", nullable = false)
    private Instant creeeLe = Instant.now();
}
