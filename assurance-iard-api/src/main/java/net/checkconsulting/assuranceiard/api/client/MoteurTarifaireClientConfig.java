package net.checkconsulting.assuranceiard.api.client;

import feign.RequestInterceptor;
import feign.codec.ErrorDecoder;
import net.checkconsulting.assuranceiard.api.logging.RequestIdMdcFilter;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.json.JsonMapper;

public class MoteurTarifaireClientConfig {

    @Bean
    public ErrorDecoder moteurTarifaireErreurs(JsonMapper jsonMapper) {
        return new MoteurTarifaireErreurDecoder(jsonMapper);
    }

    /**
     * Propage le {@code requestId} courant (posé dans le MDC par {@link RequestIdMdcFilter}) vers moteurtarifaire
     * via l'en-tête {@code X-Request-ID}. Les deux backends partagent ainsi le même identifiant pour une même
     * demande client, ce qui permet de suivre une action bout en bout dans Grafana.
     */
    @Bean
    public RequestInterceptor propagationRequestId() {
        return template -> {
            String requestId = MDC.get(RequestIdMdcFilter.MDC_CLE);
            if (requestId != null && !requestId.isBlank()) {
                template.header(RequestIdMdcFilter.HEADER, requestId);
            }
        };
    }
}
