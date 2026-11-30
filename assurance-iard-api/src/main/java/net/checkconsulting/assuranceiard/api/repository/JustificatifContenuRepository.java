package net.checkconsulting.assuranceiard.api.repository;

import java.util.Optional;
import net.checkconsulting.assuranceiard.api.model.JustificatifContenu;
import org.springframework.data.jpa.repository.JpaRepository;

/** IA-241 : contenu des justificatifs (en base). */
public interface JustificatifContenuRepository extends JpaRepository<JustificatifContenu, Long> {

    Optional<JustificatifContenu> findByJustificatifId(Long justificatifId);
}
