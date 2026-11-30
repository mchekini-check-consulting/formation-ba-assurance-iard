-- US-33 correctif : garde-fou NOT VALID — ne contrôle pas les lignes existantes.
-- Exécuter scripts/reparer-contrats-auto.sql sur chaque environnement avant de déployer V39.
ALTER TABLE contrat
    ADD CONSTRAINT chk_contrat_auto_complet
    CHECK (produit <> 'AUTO' OR (
        compte_id              IS NOT NULL AND
        vehicule_id            IS NOT NULL AND
        conducteur_principal_id IS NOT NULL AND
        formule                IS NOT NULL AND
        jour_prelevement       IS NOT NULL AND
        mandat_sepa_id         IS NOT NULL
    )) NOT VALID;
