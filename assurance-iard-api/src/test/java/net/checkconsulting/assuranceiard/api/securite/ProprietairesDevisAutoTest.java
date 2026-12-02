package net.checkconsulting.assuranceiard.api.securite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import net.checkconsulting.assuranceiard.api.repository.SouscripteurAutoRepository;
import org.junit.jupiter.api.Test;

class ProprietairesDevisAutoTest {

    private final SouscripteurAutoRepository repository = mock(SouscripteurAutoRepository.class);
    private final ProprietairesDevisAuto proprietaires = new ProprietairesDevisAuto(repository);

    @Test
    void leProprietaireEstLeCompteDuSouscripteur() {
        when(repository.proprietaires(42L)).thenReturn(List.of(7L, 7L));

        assertThat(proprietaires.type()).isEqualTo(TypeRessource.DEVIS_AUTO);
        assertThat(proprietaires.proprietaires("42")).containsExactly(7L);
    }

    @Test
    void unIdentifiantQuiNEstPasUnNombreNeDesigneAucunDevis() {
        assertThat(proprietaires.proprietaires("abc")).isEmpty();
        assertThat(proprietaires.proprietaires(null)).isEmpty();
        verifyNoInteractions(repository);
    }
}
