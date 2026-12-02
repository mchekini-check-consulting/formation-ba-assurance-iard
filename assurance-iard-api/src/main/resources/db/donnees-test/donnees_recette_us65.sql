-- US-65 (recette) : compte recette.impaye@assureasy.fr avec contrats HABITATION positionnés aux différentes
-- étapes de la procédure d'impayé, datées dynamiquement depuis CURRENT_DATE pour rester valables à tout moment.
--   IMP-01 : IMPAYÉ, 1 échéance, pas de procédure → batch = relance
--   IMP-02 : IMPAYÉ, procédure relancée il y a 11 j, 1re échéance 11 j → batch = mise en demeure
--   IMP-03 : IMPAYÉ, procédure avec mise en demeure il y a 31 j → batch = suspension
--   IMP-04 : SUSPENDU, procédure avec suspension il y a 11 j → batch = résiliation
--   IMP-05 : IMPAYÉ, 2 échéances impayées → montant cumulé à la relance
--   IMP-06 : ACTIF, procédure régularisée hier, garanties reprises demain 12 h
--   IMP-07 : IMPAYÉ, 1 échéance récente (5 j) → pas encore éligible à la mise en demeure
--   IMP-08 : SUSPENDU, suspension il y a 9 j → résiliation demain au plus tôt
--   IMP-09 : RÉSILIIÉ, procédure complète (historique)
--   IMP-10 : ACTIF, en règle (référence)
-- Chargé seulement si DONNEES_TEST_ACTIVES=true. Rejouable.
DO $$
DECLARE
    v_compte    BIGINT;
    v_numero    TEXT;
    v_ref       UUID;
    v_dossier   BIGINT;
    v_contrat   BIGINT;
    v_procedure BIGINT;
BEGIN
    INSERT INTO compte (email, mot_de_passe_hash, date_creation, profil, civilite, nom, prenom, date_naissance,
                        telephone)
    SELECT 'recette.impaye@assureasy.fr', '__MOT_DE_PASSE_HASH__', NOW(), 'ASSURE', 'monsieur', 'Martin',
           'Camille', DATE '1985-07-14', '0607080910'
    WHERE NOT EXISTS (SELECT 1 FROM compte WHERE email = 'recette.impaye@assureasy.fr');

    SELECT id INTO v_compte FROM compte WHERE email = 'recette.impaye@assureasy.fr';
    IF v_compte IS NULL THEN
        RAISE NOTICE 'Données de recette US-65 : compte absent, ignoré';
        RETURN;
    END IF;

    -- ── IMP-01 : IMPAYÉ sans procédure ──────────────────────────────────────────────────────────────────────
    v_numero := 'AE-IMP-01';
    IF NOT EXISTS (SELECT 1 FROM contrat WHERE numero = v_numero) THEN
        v_ref := GEN_RANDOM_UUID();
        INSERT INTO recommandation_devis (reference, valeur_contenu, objets_valeur, appareils_couteux,
            remboursement, assistance, litiges, priorite, formule, raisons, options, date_creation)
        VALUES (v_ref, 20000, FALSE, FALSE, 'neuf', FALSE, FALSE, 'prix', 'confort', ARRAY['Recette US-65'], ARRAY[]::TEXT[], NOW());
        INSERT INTO dossier_souscription (compte_id, reference_devis, colocataires, date_creation)
        VALUES (v_compte, v_ref, ARRAY[]::TEXT[], NOW()) RETURNING id INTO v_dossier;
        INSERT INTO mandat_sepa (dossier_id, compte_id, rum, titulaire, iban_debut, iban_fin,
            jour_prelevement, date_debut, date_premier_prelevement, date_creation, date_signature)
        VALUES (v_dossier, v_compte, 'AE-RUM-IMP-01', 'Camille Martin', 'FR76', '0101',
            5, CURRENT_DATE - 90, CURRENT_DATE - 90, NOW(), NOW());
        INSERT INTO contrat (dossier_id, numero, statut, adresse_logement, code_postal, ville,
            type_logement, surface, franchise, cotisation_mensuelle, cotisation_annuelle, resiliation_hamon,
            date_effet, date_creation, signe_le)
        VALUES (v_dossier, v_numero, 'IMPAYE', '1 rue des Impayés', '75001', 'Paris', 'appartement',
            50, 300.00, 42.00, 504.00, FALSE, CURRENT_DATE - 90, NOW(), NOW() - INTERVAL '90 days')
        RETURNING id INTO v_contrat;
        INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut)
        VALUES (v_contrat, CURRENT_DATE - 10, 31.58, 10.42, 42.00, 'IMPAYEE');
    END IF;

    -- ── IMP-02 : IMPAYÉ, relance faite il y a 11 j → eligible mise en demeure ───────────────────────────────
    v_numero := 'AE-IMP-02';
    IF NOT EXISTS (SELECT 1 FROM contrat WHERE numero = v_numero) THEN
        v_ref := GEN_RANDOM_UUID();
        INSERT INTO recommandation_devis (reference, valeur_contenu, objets_valeur, appareils_couteux,
            remboursement, assistance, litiges, priorite, formule, raisons, options, date_creation)
        VALUES (v_ref, 20000, FALSE, FALSE, 'neuf', FALSE, FALSE, 'prix', 'confort', ARRAY['Recette US-65'], ARRAY[]::TEXT[], NOW());
        INSERT INTO dossier_souscription (compte_id, reference_devis, colocataires, date_creation)
        VALUES (v_compte, v_ref, ARRAY[]::TEXT[], NOW()) RETURNING id INTO v_dossier;
        INSERT INTO mandat_sepa (dossier_id, compte_id, rum, titulaire, iban_debut, iban_fin,
            jour_prelevement, date_debut, date_premier_prelevement, date_creation, date_signature)
        VALUES (v_dossier, v_compte, 'AE-RUM-IMP-02', 'Camille Martin', 'FR76', '0102',
            5, CURRENT_DATE - 90, CURRENT_DATE - 90, NOW(), NOW());
        INSERT INTO contrat (dossier_id, numero, statut, adresse_logement, code_postal, ville,
            type_logement, surface, franchise, cotisation_mensuelle, cotisation_annuelle, resiliation_hamon,
            date_effet, date_creation, signe_le)
        VALUES (v_dossier, v_numero, 'IMPAYE', '2 rue des Impayés', '75001', 'Paris', 'appartement',
            50, 300.00, 42.00, 504.00, FALSE, CURRENT_DATE - 90, NOW(), NOW() - INTERVAL '90 days')
        RETURNING id INTO v_contrat;
        INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut)
        VALUES (v_contrat, CURRENT_DATE - 11, 31.58, 10.42, 42.00, 'IMPAYEE');
        INSERT INTO procedure_impaye (contrat_id, montant_du, relance_le, creee_le)
        VALUES (v_contrat, 42.00, NOW() - INTERVAL '11 days', NOW() - INTERVAL '11 days');
    END IF;

    -- ── IMP-03 : IMPAYÉ, mise en demeure il y a 31 j → eligible suspension ──────────────────────────────────
    v_numero := 'AE-IMP-03';
    IF NOT EXISTS (SELECT 1 FROM contrat WHERE numero = v_numero) THEN
        v_ref := GEN_RANDOM_UUID();
        INSERT INTO recommandation_devis (reference, valeur_contenu, objets_valeur, appareils_couteux,
            remboursement, assistance, litiges, priorite, formule, raisons, options, date_creation)
        VALUES (v_ref, 20000, FALSE, FALSE, 'neuf', FALSE, FALSE, 'prix', 'confort', ARRAY['Recette US-65'], ARRAY[]::TEXT[], NOW());
        INSERT INTO dossier_souscription (compte_id, reference_devis, colocataires, date_creation)
        VALUES (v_compte, v_ref, ARRAY[]::TEXT[], NOW()) RETURNING id INTO v_dossier;
        INSERT INTO mandat_sepa (dossier_id, compte_id, rum, titulaire, iban_debut, iban_fin,
            jour_prelevement, date_debut, date_premier_prelevement, date_creation, date_signature)
        VALUES (v_dossier, v_compte, 'AE-RUM-IMP-03', 'Camille Martin', 'FR76', '0103',
            5, CURRENT_DATE - 90, CURRENT_DATE - 90, NOW(), NOW());
        INSERT INTO contrat (dossier_id, numero, statut, adresse_logement, code_postal, ville,
            type_logement, surface, franchise, cotisation_mensuelle, cotisation_annuelle, resiliation_hamon,
            date_effet, date_creation, signe_le)
        VALUES (v_dossier, v_numero, 'IMPAYE', '3 rue des Impayés', '75001', 'Paris', 'appartement',
            50, 300.00, 42.00, 504.00, FALSE, CURRENT_DATE - 90, NOW(), NOW() - INTERVAL '90 days')
        RETURNING id INTO v_contrat;
        INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut)
        VALUES (v_contrat, CURRENT_DATE - 42, 31.58, 10.42, 42.00, 'IMPAYEE');
        INSERT INTO procedure_impaye (contrat_id, montant_du, relance_le, mise_en_demeure_le, creee_le)
        VALUES (v_contrat, 42.00, NOW() - INTERVAL '41 days', NOW() - INTERVAL '31 days',
                NOW() - INTERVAL '41 days');
    END IF;

    -- ── IMP-04 : SUSPENDU, suspension il y a 11 j → eligible résiliation ────────────────────────────────────
    v_numero := 'AE-IMP-04';
    IF NOT EXISTS (SELECT 1 FROM contrat WHERE numero = v_numero) THEN
        v_ref := GEN_RANDOM_UUID();
        INSERT INTO recommandation_devis (reference, valeur_contenu, objets_valeur, appareils_couteux,
            remboursement, assistance, litiges, priorite, formule, raisons, options, date_creation)
        VALUES (v_ref, 20000, FALSE, FALSE, 'neuf', FALSE, FALSE, 'prix', 'confort', ARRAY['Recette US-65'], ARRAY[]::TEXT[], NOW());
        INSERT INTO dossier_souscription (compte_id, reference_devis, colocataires, date_creation)
        VALUES (v_compte, v_ref, ARRAY[]::TEXT[], NOW()) RETURNING id INTO v_dossier;
        INSERT INTO mandat_sepa (dossier_id, compte_id, rum, titulaire, iban_debut, iban_fin,
            jour_prelevement, date_debut, date_premier_prelevement, date_creation, date_signature)
        VALUES (v_dossier, v_compte, 'AE-RUM-IMP-04', 'Camille Martin', 'FR76', '0104',
            5, CURRENT_DATE - 90, CURRENT_DATE - 90, NOW(), NOW());
        INSERT INTO contrat (dossier_id, numero, statut, adresse_logement, code_postal, ville,
            type_logement, surface, franchise, cotisation_mensuelle, cotisation_annuelle, resiliation_hamon,
            date_effet, date_creation, signe_le)
        VALUES (v_dossier, v_numero, 'SUSPENDU', '4 rue des Impayés', '75001', 'Paris', 'appartement',
            50, 300.00, 42.00, 504.00, FALSE, CURRENT_DATE - 90, NOW(), NOW() - INTERVAL '90 days')
        RETURNING id INTO v_contrat;
        INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut)
        VALUES (v_contrat, CURRENT_DATE - 52, 31.58, 10.42, 42.00, 'IMPAYEE');
        INSERT INTO procedure_impaye (contrat_id, montant_du, relance_le, mise_en_demeure_le,
            suspension_le, creee_le)
        VALUES (v_contrat, 42.00, NOW() - INTERVAL '51 days', NOW() - INTERVAL '41 days',
                NOW() - INTERVAL '11 days', NOW() - INTERVAL '51 days');
    END IF;

    -- ── IMP-05 : IMPAYÉ, 2 échéances impayées → montant cumulé ─────────────────────────────────────────────
    v_numero := 'AE-IMP-05';
    IF NOT EXISTS (SELECT 1 FROM contrat WHERE numero = v_numero) THEN
        v_ref := GEN_RANDOM_UUID();
        INSERT INTO recommandation_devis (reference, valeur_contenu, objets_valeur, appareils_couteux,
            remboursement, assistance, litiges, priorite, formule, raisons, options, date_creation)
        VALUES (v_ref, 20000, FALSE, FALSE, 'neuf', FALSE, FALSE, 'prix', 'confort', ARRAY['Recette US-65'], ARRAY[]::TEXT[], NOW());
        INSERT INTO dossier_souscription (compte_id, reference_devis, colocataires, date_creation)
        VALUES (v_compte, v_ref, ARRAY[]::TEXT[], NOW()) RETURNING id INTO v_dossier;
        INSERT INTO mandat_sepa (dossier_id, compte_id, rum, titulaire, iban_debut, iban_fin,
            jour_prelevement, date_debut, date_premier_prelevement, date_creation, date_signature)
        VALUES (v_dossier, v_compte, 'AE-RUM-IMP-05', 'Camille Martin', 'FR76', '0105',
            5, CURRENT_DATE - 90, CURRENT_DATE - 90, NOW(), NOW());
        INSERT INTO contrat (dossier_id, numero, statut, adresse_logement, code_postal, ville,
            type_logement, surface, franchise, cotisation_mensuelle, cotisation_annuelle, resiliation_hamon,
            date_effet, date_creation, signe_le)
        VALUES (v_dossier, v_numero, 'IMPAYE', '5 rue des Impayés', '75001', 'Paris', 'appartement',
            50, 300.00, 42.00, 504.00, FALSE, CURRENT_DATE - 90, NOW(), NOW() - INTERVAL '90 days')
        RETURNING id INTO v_contrat;
        INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut)
        VALUES (v_contrat, CURRENT_DATE - 25, 31.58, 10.42, 42.00, 'IMPAYEE'),
               (v_contrat, CURRENT_DATE - 10, 31.58, 10.42, 42.00, 'IMPAYEE');
    END IF;

    -- ── IMP-06 : ACTIF, régularisé hier, garanties reprises demain 12 h ─────────────────────────────────────
    v_numero := 'AE-IMP-06';
    IF NOT EXISTS (SELECT 1 FROM contrat WHERE numero = v_numero) THEN
        v_ref := GEN_RANDOM_UUID();
        INSERT INTO recommandation_devis (reference, valeur_contenu, objets_valeur, appareils_couteux,
            remboursement, assistance, litiges, priorite, formule, raisons, options, date_creation)
        VALUES (v_ref, 20000, FALSE, FALSE, 'neuf', FALSE, FALSE, 'prix', 'confort', ARRAY['Recette US-65'], ARRAY[]::TEXT[], NOW());
        INSERT INTO dossier_souscription (compte_id, reference_devis, colocataires, date_creation)
        VALUES (v_compte, v_ref, ARRAY[]::TEXT[], NOW()) RETURNING id INTO v_dossier;
        INSERT INTO mandat_sepa (dossier_id, compte_id, rum, titulaire, iban_debut, iban_fin,
            jour_prelevement, date_debut, date_premier_prelevement, date_creation, date_signature)
        VALUES (v_dossier, v_compte, 'AE-RUM-IMP-06', 'Camille Martin', 'FR76', '0106',
            5, CURRENT_DATE - 90, CURRENT_DATE - 90, NOW(), NOW());
        INSERT INTO contrat (dossier_id, numero, statut, adresse_logement, code_postal, ville,
            type_logement, surface, franchise, cotisation_mensuelle, cotisation_annuelle, resiliation_hamon,
            date_effet, date_creation, signe_le)
        VALUES (v_dossier, v_numero, 'ACTIF', '6 rue des Impayés', '75001', 'Paris', 'appartement',
            50, 300.00, 42.00, 504.00, FALSE, CURRENT_DATE - 90, NOW(), NOW() - INTERVAL '90 days')
        RETURNING id INTO v_contrat;
        INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut)
        VALUES (v_contrat, CURRENT_DATE - 25, 31.58, 10.42, 42.00, 'PAYEE');
        INSERT INTO procedure_impaye (contrat_id, montant_du, relance_le, mise_en_demeure_le,
            suspension_le, regularisee_le, garanties_reprises_le, creee_le)
        VALUES (v_contrat, 42.00, NOW() - INTERVAL '50 days', NOW() - INTERVAL '40 days',
                NOW() - INTERVAL '10 days', NOW() - INTERVAL '1 day',
                (CURRENT_DATE + 1 || ' 12:00:00 Europe/Paris')::TIMESTAMPTZ,
                NOW() - INTERVAL '50 days');
    END IF;

    -- ── IMP-07 : IMPAYÉ, échéance récente (5 j) → pas encore éligible à la mise en demeure ────────────────
    v_numero := 'AE-IMP-07';
    IF NOT EXISTS (SELECT 1 FROM contrat WHERE numero = v_numero) THEN
        v_ref := GEN_RANDOM_UUID();
        INSERT INTO recommandation_devis (reference, valeur_contenu, objets_valeur, appareils_couteux,
            remboursement, assistance, litiges, priorite, formule, raisons, options, date_creation)
        VALUES (v_ref, 20000, FALSE, FALSE, 'neuf', FALSE, FALSE, 'prix', 'confort', ARRAY['Recette US-65'], ARRAY[]::TEXT[], NOW());
        INSERT INTO dossier_souscription (compte_id, reference_devis, colocataires, date_creation)
        VALUES (v_compte, v_ref, ARRAY[]::TEXT[], NOW()) RETURNING id INTO v_dossier;
        INSERT INTO mandat_sepa (dossier_id, compte_id, rum, titulaire, iban_debut, iban_fin,
            jour_prelevement, date_debut, date_premier_prelevement, date_creation, date_signature)
        VALUES (v_dossier, v_compte, 'AE-RUM-IMP-07', 'Camille Martin', 'FR76', '0107',
            5, CURRENT_DATE - 90, CURRENT_DATE - 90, NOW(), NOW());
        INSERT INTO contrat (dossier_id, numero, statut, adresse_logement, code_postal, ville,
            type_logement, surface, franchise, cotisation_mensuelle, cotisation_annuelle, resiliation_hamon,
            date_effet, date_creation, signe_le)
        VALUES (v_dossier, v_numero, 'IMPAYE', '7 rue des Impayés', '75001', 'Paris', 'appartement',
            50, 300.00, 42.00, 504.00, FALSE, CURRENT_DATE - 90, NOW(), NOW() - INTERVAL '90 days')
        RETURNING id INTO v_contrat;
        INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut)
        VALUES (v_contrat, CURRENT_DATE - 5, 31.58, 10.42, 42.00, 'IMPAYEE');
        INSERT INTO procedure_impaye (contrat_id, montant_du, relance_le, creee_le)
        VALUES (v_contrat, 42.00, NOW() - INTERVAL '3 days', NOW() - INTERVAL '3 days');
    END IF;

    -- ── IMP-08 : SUSPENDU, suspension il y a 9 j → résiliation le lendemain au plus tôt ─────────────────────
    v_numero := 'AE-IMP-08';
    IF NOT EXISTS (SELECT 1 FROM contrat WHERE numero = v_numero) THEN
        v_ref := GEN_RANDOM_UUID();
        INSERT INTO recommandation_devis (reference, valeur_contenu, objets_valeur, appareils_couteux,
            remboursement, assistance, litiges, priorite, formule, raisons, options, date_creation)
        VALUES (v_ref, 20000, FALSE, FALSE, 'neuf', FALSE, FALSE, 'prix', 'confort', ARRAY['Recette US-65'], ARRAY[]::TEXT[], NOW());
        INSERT INTO dossier_souscription (compte_id, reference_devis, colocataires, date_creation)
        VALUES (v_compte, v_ref, ARRAY[]::TEXT[], NOW()) RETURNING id INTO v_dossier;
        INSERT INTO mandat_sepa (dossier_id, compte_id, rum, titulaire, iban_debut, iban_fin,
            jour_prelevement, date_debut, date_premier_prelevement, date_creation, date_signature)
        VALUES (v_dossier, v_compte, 'AE-RUM-IMP-08', 'Camille Martin', 'FR76', '0108',
            5, CURRENT_DATE - 90, CURRENT_DATE - 90, NOW(), NOW());
        INSERT INTO contrat (dossier_id, numero, statut, adresse_logement, code_postal, ville,
            type_logement, surface, franchise, cotisation_mensuelle, cotisation_annuelle, resiliation_hamon,
            date_effet, date_creation, signe_le)
        VALUES (v_dossier, v_numero, 'SUSPENDU', '8 rue des Impayés', '75001', 'Paris', 'appartement',
            50, 300.00, 42.00, 504.00, FALSE, CURRENT_DATE - 90, NOW(), NOW() - INTERVAL '90 days')
        RETURNING id INTO v_contrat;
        INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut)
        VALUES (v_contrat, CURRENT_DATE - 50, 31.58, 10.42, 42.00, 'IMPAYEE');
        INSERT INTO procedure_impaye (contrat_id, montant_du, relance_le, mise_en_demeure_le,
            suspension_le, creee_le)
        VALUES (v_contrat, 42.00, NOW() - INTERVAL '49 days', NOW() - INTERVAL '39 days',
                NOW() - INTERVAL '9 days', NOW() - INTERVAL '49 days');
    END IF;

    -- ── IMP-09 : RÉSILIÉ, procédure complète (historique) ──────────────────────────────────────────────────
    v_numero := 'AE-IMP-09';
    IF NOT EXISTS (SELECT 1 FROM contrat WHERE numero = v_numero) THEN
        v_ref := GEN_RANDOM_UUID();
        INSERT INTO recommandation_devis (reference, valeur_contenu, objets_valeur, appareils_couteux,
            remboursement, assistance, litiges, priorite, formule, raisons, options, date_creation)
        VALUES (v_ref, 20000, FALSE, FALSE, 'neuf', FALSE, FALSE, 'prix', 'confort', ARRAY['Recette US-65'], ARRAY[]::TEXT[], NOW());
        INSERT INTO dossier_souscription (compte_id, reference_devis, colocataires, date_creation)
        VALUES (v_compte, v_ref, ARRAY[]::TEXT[], NOW()) RETURNING id INTO v_dossier;
        INSERT INTO mandat_sepa (dossier_id, compte_id, rum, titulaire, iban_debut, iban_fin,
            jour_prelevement, date_debut, date_premier_prelevement, date_creation, date_signature)
        VALUES (v_dossier, v_compte, 'AE-RUM-IMP-09', 'Camille Martin', 'FR76', '0109',
            5, CURRENT_DATE - 90, CURRENT_DATE - 90, NOW(), NOW());
        INSERT INTO contrat (dossier_id, numero, statut, adresse_logement, code_postal, ville,
            type_logement, surface, franchise, cotisation_mensuelle, cotisation_annuelle, resiliation_hamon,
            date_effet, date_creation, signe_le)
        VALUES (v_dossier, v_numero, 'RESILIE', '9 rue des Impayés', '75001', 'Paris', 'appartement',
            50, 300.00, 42.00, 504.00, FALSE, CURRENT_DATE - 90, NOW(), NOW() - INTERVAL '90 days')
        RETURNING id INTO v_contrat;
        INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut)
        VALUES (v_contrat, CURRENT_DATE - 65, 31.58, 10.42, 42.00, 'IMPAYEE');
        INSERT INTO procedure_impaye (contrat_id, montant_du, relance_le, mise_en_demeure_le,
            suspension_le, resiliation_le, creee_le)
        VALUES (v_contrat, 42.00, NOW() - INTERVAL '64 days', NOW() - INTERVAL '54 days',
                NOW() - INTERVAL '24 days', NOW() - INTERVAL '14 days', NOW() - INTERVAL '64 days');
    END IF;

    -- ── IMP-10 : ACTIF, en règle (référence) ────────────────────────────────────────────────────────────────
    v_numero := 'AE-IMP-10';
    IF NOT EXISTS (SELECT 1 FROM contrat WHERE numero = v_numero) THEN
        v_ref := GEN_RANDOM_UUID();
        INSERT INTO recommandation_devis (reference, valeur_contenu, objets_valeur, appareils_couteux,
            remboursement, assistance, litiges, priorite, formule, raisons, options, date_creation)
        VALUES (v_ref, 20000, FALSE, FALSE, 'neuf', FALSE, FALSE, 'prix', 'confort', ARRAY['Recette US-65'], ARRAY[]::TEXT[], NOW());
        INSERT INTO dossier_souscription (compte_id, reference_devis, colocataires, date_creation)
        VALUES (v_compte, v_ref, ARRAY[]::TEXT[], NOW()) RETURNING id INTO v_dossier;
        INSERT INTO mandat_sepa (dossier_id, compte_id, rum, titulaire, iban_debut, iban_fin,
            jour_prelevement, date_debut, date_premier_prelevement, date_creation, date_signature)
        VALUES (v_dossier, v_compte, 'AE-RUM-IMP-10', 'Camille Martin', 'FR76', '0110',
            5, CURRENT_DATE - 90, CURRENT_DATE - 90, NOW(), NOW());
        INSERT INTO contrat (dossier_id, numero, statut, adresse_logement, code_postal, ville,
            type_logement, surface, franchise, cotisation_mensuelle, cotisation_annuelle, resiliation_hamon,
            date_effet, date_creation, signe_le)
        VALUES (v_dossier, v_numero, 'ACTIF', '10 rue des Impayés', '75001', 'Paris', 'appartement',
            50, 300.00, 42.00, 504.00, FALSE, CURRENT_DATE - 90, NOW(), NOW() - INTERVAL '90 days')
        RETURNING id INTO v_contrat;
        INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut)
        VALUES (v_contrat, CURRENT_DATE - 60, 31.58, 10.42, 42.00, 'PAYEE'),
               (v_contrat, CURRENT_DATE - 30, 31.58, 10.42, 42.00, 'PAYEE');
    END IF;

END $$;
