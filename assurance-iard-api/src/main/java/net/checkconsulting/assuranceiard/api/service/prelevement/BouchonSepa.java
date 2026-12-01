package net.checkconsulting.assuranceiard.api.service.prelevement;

import java.util.Optional;
import org.springframework.stereotype.Component;

/** US-64, RG3 : bouchon de prélèvement SEPA, selon les quatre derniers caractères de l'IBAN. */
@Component
public class BouchonSepa {

    public static final String PROVISION_INSUFFISANTE = "PROVISION_INSUFFISANTE";
    public static final String MANDAT_REVOQUE = "MANDAT_REVOQUE";

    /** Le motif du rejet ; vide si le prélèvement est accepté. */
    public Optional<String> prelever(String ibanFin) {
        if ("0002".equals(ibanFin)) {
            return Optional.of(PROVISION_INSUFFISANTE);
        }
        if ("0003".equals(ibanFin)) {
            return Optional.of(MANDAT_REVOQUE);
        }
        return Optional.empty();
    }
}
