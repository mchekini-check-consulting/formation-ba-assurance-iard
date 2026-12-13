package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

/** US-17, RG5 : la tâche planifiée lance un passage du traitement des relances. */
class TacheRelancesPiecesTest {

    @Test
    void lanceLeTraitement() {
        RelancesPiecesService service = mock(RelancesPiecesService.class);
        when(service.executer()).thenReturn(new RelancesPiecesService.Bilan(10, 3, 1, 0));

        int relances = new TacheRelancesPieces(service).relancer();

        verify(service).executer();
        assertThat(relances).isEqualTo(3);
    }
}
