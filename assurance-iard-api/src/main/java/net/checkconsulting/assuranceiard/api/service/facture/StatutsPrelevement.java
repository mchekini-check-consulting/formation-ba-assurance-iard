package net.checkconsulting.assuranceiard.api.service.facture;

import java.util.Set;

/** US-64, RG5 : statuts de contrat sans aucun prélèvement. */
public final class StatutsPrelevement {

    public static final Set<String> EXCLUS = Set.of("SUSPENDU", "RESILIE", "RENONCE", "EN_ATTENTE_DE_SIGNATURE");

    private StatutsPrelevement() {
    }
}
