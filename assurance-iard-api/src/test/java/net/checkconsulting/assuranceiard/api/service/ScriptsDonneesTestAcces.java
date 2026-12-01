package net.checkconsulting.assuranceiard.api.service;

/** Donne aux tests d'intégration la lecture des scripts de données de test. */
public final class ScriptsDonneesTestAcces {

    private ScriptsDonneesTestAcces() {
    }

    public static String lire(String script) {
        return ScriptsDonneesTest.lire(script);
    }
}
