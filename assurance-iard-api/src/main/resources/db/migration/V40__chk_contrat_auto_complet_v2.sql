-- US-33 : renforcer chk_contrat_auto_complet en exigeant devis_auto_id NOT NULL pour les contrats AUTO.
-- Exécuter scripts/reparer-devis-auto-id.sql sur chaque environnement avant la migration V41.
ALTER TABLE contrat DROP CONSTRAINT chk_contrat_auto_complet;

ALTER TABLE contrat
    ADD CONSTRAINT chk_contrat_auto_complet
    CHECK (produit <> 'AUTO' OR (
        compte_id IS NOT NULL AND vehicule_id IS NOT NULL AND
        conducteur_principal_id IS NOT NULL AND formule IS NOT NULL AND
        jour_prelevement IS NOT NULL AND mandat_sepa_id IS NOT NULL AND
        devis_auto_id IS NOT NULL
    )) NOT VALID;
