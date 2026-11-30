-- Répare les contrats AUTO créés avant V44 (sans devis_auto_id), puis valide la contrainte.

DO $$
DECLARE
    v_contrat    RECORD;
    v_devis_id   BIGINT;
    v_devis_auto BIGINT;
BEGIN
    FOR v_contrat IN
        SELECT c.id, c.compte_id, c.vehicule_id, c.conducteur_principal_id, c.date_effet
        FROM contrat c
        WHERE c.produit = 'AUTO' AND c.devis_auto_id IS NULL
    LOOP
        INSERT INTO devis_enregistre (compte_id, produit, statut_devis, date_creation,
                                      date_fin_validite, date_dernier_contact)
        VALUES (v_contrat.compte_id, 'AUTO', 'RECAP_VALIDE', NOW(), CURRENT_DATE + 30, NOW())
        RETURNING id INTO v_devis_id;

        INSERT INTO devis_auto (devis_id, vehicule_id, conducteur_id, assure_plus_un_an,
                                date_effet_souhaitee)
        VALUES (v_devis_id, v_contrat.vehicule_id, v_contrat.conducteur_principal_id,
                FALSE, GREATEST(v_contrat.date_effet, CURRENT_DATE + 1))
        RETURNING id INTO v_devis_auto;

        UPDATE contrat SET devis_auto_id = v_devis_auto, devis_id = v_devis_id
        WHERE id = v_contrat.id;
    END LOOP;
END $$;

-- Renseigner devis_id sur les contrats auto qui ont devis_auto_id mais pas devis_id.
UPDATE contrat c
SET devis_id = da.devis_id
FROM devis_auto da
WHERE c.devis_auto_id = da.id
  AND c.devis_id IS NULL
  AND c.produit = 'AUTO'
  AND da.devis_id IS NOT NULL;

ALTER TABLE contrat VALIDATE CONSTRAINT chk_contrat_auto_complet;
