-- Répare les contrats AUTO dont un champ exigé par la contrainte V42 est NULL,
-- puis valide la contrainte sur toutes les lignes existantes.
-- La réparation est faite en une seule UPDATE atomique par ligne pour éviter
-- que la contrainte NOT VALID (vérifiée sur les mises à jour) rejette une ligne
-- partiellement réparée.

DO $$
DECLARE
    v_contrat   RECORD;
    v_veh_id    BIGINT;
    v_cond_id   BIGINT;
    v_mandat_id BIGINT;
BEGIN
    FOR v_contrat IN
        SELECT c.id, c.compte_id,
               c.vehicule_id, c.conducteur_principal_id, c.mandat_sepa_id
        FROM contrat c
        WHERE c.produit = 'AUTO'
          AND (c.vehicule_id IS NULL OR c.conducteur_principal_id IS NULL
               OR c.formule IS NULL OR c.jour_prelevement IS NULL OR c.mandat_sepa_id IS NULL)
    LOOP
        v_veh_id    := v_contrat.vehicule_id;
        v_cond_id   := v_contrat.conducteur_principal_id;
        v_mandat_id := v_contrat.mandat_sepa_id;

        IF v_veh_id IS NULL THEN
            INSERT INTO vehicule (marque, modele, energie, source)
            VALUES ('INCONNU', 'INCONNU', 'ESSENCE', 'MANUELLE')
            RETURNING id INTO v_veh_id;
        END IF;

        IF v_cond_id IS NULL THEN
            INSERT INTO conducteur DEFAULT VALUES RETURNING id INTO v_cond_id;
        END IF;

        IF v_mandat_id IS NULL THEN
            SELECT id INTO v_mandat_id FROM mandat_sepa WHERE compte_id = v_contrat.compte_id LIMIT 1;
            IF v_mandat_id IS NULL THEN
                INSERT INTO mandat_sepa (compte_id, rum, date_creation)
                VALUES (v_contrat.compte_id, 'AE-RUM-REP-' || v_contrat.id, NOW())
                RETURNING id INTO v_mandat_id;
            END IF;
        END IF;

        UPDATE contrat SET
            vehicule_id             = COALESCE(vehicule_id,             v_veh_id),
            conducteur_principal_id = COALESCE(conducteur_principal_id, v_cond_id),
            formule                 = COALESCE(formule,                 'TIERS'),
            jour_prelevement        = COALESCE(jour_prelevement,        5),
            mandat_sepa_id          = COALESCE(mandat_sepa_id,          v_mandat_id)
        WHERE id = v_contrat.id;
    END LOOP;
END $$;

ALTER TABLE contrat VALIDATE CONSTRAINT chk_contrat_auto_complet;
