package net.checkconsulting.assuranceiard.api.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import net.checkconsulting.assuranceiard.api.service.SessionService;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Pose dans le MDC l'identifiant technique du compte connecté sous la clé {@code user}, pour que chaque ligne de
 * log soit corrélable à un client sans jamais loguer son e-mail ni son nom. Parcours public (en-tête
 * Authorization absent) ou session invalide → clé {@code user} absente du MDC.
 *
 * <p>Un échec de résolution du compte n'interrompt jamais la requête HTTP : on préfère logguer anonyme plutôt que
 * casser l'application pour un détail de trace. Dans les tests {@code @WebMvcTest} qui ne chargent pas
 * {@link SessionService}, le filter se comporte comme un parcours anonyme.
 */
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
@Component
public class UtilisateurMdcFilter extends OncePerRequestFilter {

    static final String MDC_CLE = "user";

    private final ObjectProvider<SessionService> sessionServiceProvider;

    public UtilisateurMdcFilter(ObjectProvider<SessionService> sessionServiceProvider) {
        this.sessionServiceProvider = sessionServiceProvider;
    }

    @Override
    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        SessionService service = authorization != null && !authorization.isBlank()
                ? sessionServiceProvider.getIfAvailable()
                : null;
        if (service != null) {
            try {
                Long compteId = service.compteConnecte(authorization).getId();
                if (compteId != null) {
                    MDC.put(MDC_CLE, String.valueOf(compteId));
                }
            } catch (RuntimeException ignored) {
                // Session invalide, base indisponible... : parcours anonyme, on ne bloque pas la requête
            }
        }
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_CLE);
        }
    }
}
