package net.checkconsulting.assuranceiard.api.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Pose dans le MDC l'en-tête {@code X-Request-ID} de la requête (si envoyé par le gateway ou un traceur externe),
 * sinon un UUID court de 8 caractères généré localement. Le même identifiant est renvoyé dans la réponse pour
 * qu'il soit visible par le client (et citable dans un ticket).
 */
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@Component
public class RequestIdMdcFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Request-ID";
    public static final String MDC_CLE = "requestId";
    static final int TAILLE_COURTE = 8;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = request.getHeader(HEADER);
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString().substring(0, TAILLE_COURTE);
        }
        MDC.put(MDC_CLE, requestId);
        response.setHeader(HEADER, requestId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_CLE);
        }
    }
}
