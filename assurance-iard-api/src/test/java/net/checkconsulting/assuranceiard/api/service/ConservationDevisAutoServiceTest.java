package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import net.checkconsulting.assuranceiard.api.repository.PurgeDevisAutoRepository;
import org.junit.jupiter.api.Test;

class ConservationDevisAutoServiceTest {

    private final PurgeDevisAutoRepository purge = mock(PurgeDevisAutoRepository.class);
    private final Clock horloge = Clock.fixed(Instant.parse("2026-11-05T10:00:00Z"), ZoneOffset.UTC);
    private final ConservationDevisAutoService service = new ConservationDevisAutoService(purge, horloge);

    @Test
    void ac5SupprimeLesDevisAutoSansContactDepuisPlusDeTroisAnsEtRenvoieLeNombre() {
        when(purge.supprimerSansContactAvant(Instant.parse("2023-11-05T10:00:00Z"))).thenReturn(3);

        assertThat(service.supprimerDevisAutoTropAnciens()).isEqualTo(3);

        verify(purge).supprimerSansContactAvant(Instant.parse("2023-11-05T10:00:00Z"));
    }

    @Test
    void laRecettePeutSimulerUneAutreDate() {
        service.supprimerSansContactDepuis3Ans(Instant.parse("2030-01-01T00:00:00Z"));

        verify(purge).supprimerSansContactAvant(Instant.parse("2027-01-01T00:00:00Z"));
    }
}
