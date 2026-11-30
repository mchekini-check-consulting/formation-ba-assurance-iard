package net.checkconsulting.assuranceiard.api.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

/** US-17, RG5 : la tâche planifiée lance un passage du traitement des relances. */
class TacheRelancesPiecesTest {

    @Test
    void lanceLeTraitement() {
        RelancesPiecesService service = mock(RelancesPiecesService.class);

        new TacheRelancesPieces(service).relancer();

        verify(service).executer();
    }
}
