-- Réparation des contrats AUTO incomplets (local, dev et qualif uniquement — JAMAIS en production).
-- À exécuter manuellement avant de déployer V39__validate_chk_contrat_auto_complet.sql.

-- 1. Compléter vehicule_id, conducteur_principal_id et formule depuis le devis auto lié.
UPDATE contrat c
SET vehicule_id             = COALESCE(c.vehicule_id, da.vehicule_id),
    conducteur_principal_id = COALESCE(c.conducteur_principal_id, da.conducteur_id),
    formule                 = COALESCE(c.formule, da.formule_choisie)
FROM devis_auto da
WHERE c.devis_auto_id = da.id
  AND c.produit = 'AUTO'
  AND (c.vehicule_id IS NULL OR c.conducteur_principal_id IS NULL OR c.formule IS NULL);

-- 2. Compléter mandat_sepa_id et jour_prelevement depuis le mandat le plus récent du compte.
UPDATE contrat c
SET mandat_sepa_id   = COALESCE(c.mandat_sepa_id, ms.id),
    jour_prelevement = COALESCE(c.jour_prelevement, ms.jour_prelevement)
FROM (
    SELECT DISTINCT ON (compte_id) id, compte_id, jour_prelevement
    FROM mandat_sepa
    WHERE date_signature IS NOT NULL
    ORDER BY compte_id, id DESC
) ms
WHERE ms.compte_id = c.compte_id
  AND c.produit = 'AUTO'
  AND (c.mandat_sepa_id IS NULL OR c.jour_prelevement IS NULL);

-- 3. Lister les contrats qui ne peuvent toujours pas être réparés (bloquent V39).
SELECT c.id, c.numero, c.statut,
       c.vehicule_id, c.conducteur_principal_id, c.formule,
       c.jour_prelevement, c.mandat_sepa_id
FROM contrat c
WHERE c.produit = 'AUTO'
  AND (c.vehicule_id IS NULL
    OR c.conducteur_principal_id IS NULL
    OR c.formule IS NULL
    OR c.jour_prelevement IS NULL
    OR c.mandat_sepa_id IS NULL);
