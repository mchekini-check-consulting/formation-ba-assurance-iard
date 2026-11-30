package net.checkconsulting.assuranceiard.api.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * US-13 : description d'un fichier déposé. IA-241 : le fichier lui-même est en base (justificatif_contenu), sous
 * cleStockage ; son empreinte SHA-256 est vérifiée à chaque lecture.
 */
@Entity
@Table(name = "justificatif")
@Getter
@Setter
@NoArgsConstructor
public class Justificatif {

    /** IA-241 : le fichier est en base. */
    public static final String DISPONIBLE = "DISPONIBLE";
    /** IA-241 : le fichier a disparu avec l'ancien dossier temporaire ; le client doit le déposer à nouveau. */
    public static final String FICHIER_PERDU = "FICHIER_PERDU";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dossier_id", nullable = false)
    private DossierSouscription dossier;

    @Column(nullable = false, length = 10)
    private String categorie;

    @Column(name = "type_document", nullable = false, length = 20)
    private String typeDocument;

    @Column(name = "nom_fichier", nullable = false)
    private String nomFichier;

    @Column(name = "type_fichier", nullable = false, length = 3)
    private String typeFichier;

    @Column(nullable = false)
    private int taille;

    @Column(name = "cle_stockage", nullable = false, length = 40)
    private String cleStockage;

    @Column(name = "empreinte", length = 64)
    private String empreinte;

    @Column(name = "statut", nullable = false, length = 20)
    private String statut = DISPONIBLE;

    /** US-17 : passage au statut FICHIER_PERDU, point de départ des relances de cette pièce ; vide sinon. */
    @Column(name = "date_perte")
    private Instant datePerte;

    public boolean estPerdu() {
        return FICHIER_PERDU.equals(statut);
    }
}
