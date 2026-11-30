package net.checkconsulting.assuranceiard.api.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** IA-241 : le fichier d'un justificatif (US-13), conservé en base (5 Mo au plus), jamais sur le disque. */
@Entity
@Table(name = "justificatif_contenu")
@Getter
@Setter
@NoArgsConstructor
public class JustificatifContenu extends EntiteHorodatee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "justificatif_id", nullable = false, unique = true)
    private Long justificatifId;

    @Column(name = "contenu", nullable = false)
    private byte[] contenu;

    @Column(name = "taille_octets", nullable = false)
    private Integer tailleOctets;
}
