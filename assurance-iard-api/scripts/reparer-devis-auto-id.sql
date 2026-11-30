-- À exécuter sur LOCAL, DEV et QUALIF UNIQUEMENT, entre la migration V40 et V41.
-- Répare deux liens manquants sur les contrats AUTO existants.

-- 1. Renseigner contrat.devis_id depuis devis_auto.devis_id (source de vérité du souscripteur).
UPDATE contrat c
SET devis_id = da.devis_id
FROM devis_auto da
WHERE c.devis_auto_id = da.id
  AND c.devis_id IS NULL
  AND c.produit = 'AUTO'
  AND da.devis_id IS NOT NULL;

-- 2. Lister les contrats AUTO qui restent sans devis_auto_id (doivent être zéro après correction des données).
SELECT c.id, c.numero, c.compte_id, c.vehicule_id, c.statut
FROM contrat c
WHERE c.produit = 'AUTO'
  AND c.devis_auto_id IS NULL
ORDER BY c.id;
