-- US-67 (recette) : compte dédié recette.us67@assureasy.fr avec trois contrats AUTO (signe_le il y a un an),
-- pour déclencher la proposition de nouvelles CG AUTO dès le prochain passage du batch :
--   AE-RECETTE-US67-A (immat AE-067-AA) : ACTIF    -> éligible, doit recevoir une proposition CG
--   AE-RECETTE-US67-B (immat AE-067-AB) : SUSPENDU -> non éligible (statut)
--   AE-RECETTE-US67-C (immat AE-067-AC) : IMPAYE   -> non éligible (statut)
--
-- Chargé seulement si DONNEES_TEST_ACTIVES=true (local, dev, qualif ; jamais en preprod ni en prod).
-- Rejouable : le compte et les contrats déjà présents ne sont pas recréés.
-- __MOT_DE_PASSE_HASH__ est remplacé au chargement par l'empreinte du mot de passe de recette commun.
DO $$
DECLARE
    v_compte     BIGINT;
    v_mandat     BIGINT;
    v_vehicule   BIGINT;
    v_conducteur BIGINT;
    v_devis      BIGINT;
    v_devis_auto BIGINT;
    v_contrat    BIGINT;
    v_signe      TIMESTAMPTZ := NOW() - INTERVAL '1 year';
    v_cas        RECORD;
BEGIN
    SELECT id INTO v_compte FROM compte WHERE email = 'test.us67@assureasy.fr';
    IF v_compte IS NULL THEN
        INSERT INTO compte (email, mot_de_passe_hash, date_creation, profil, civilite, nom, prenom, date_naissance,
                            telephone)
        VALUES ('test.us67@assureasy.fr', '__MOT_DE_PASSE_HASH__', NOW(), 'ASSURE',
                'M', 'Martin', 'Florian', DATE '1985-07-14', '0601010101')
        RETURNING id INTO v_compte;
    END IF;

    SELECT id INTO v_mandat FROM mandat_sepa WHERE compte_id = v_compte AND rum = 'AE-RUM-US67-A';
    IF v_mandat IS NULL THEN
        INSERT INTO mandat_sepa (compte_id, rum, iban_fin, bic, titulaire, date_signature, statut,
                                 date_creation, date_modification)
        VALUES (v_compte, 'AE-RUM-US67-A', '0185', 'BDFEFRPPCCT',
                'Florian Martin', NOW(), 'ACTIF', NOW(), NOW())
        RETURNING id INTO v_mandat;
    END IF;

    FOR v_cas IN
        SELECT * FROM (VALUES
            ('AE-RECETTE-US67-A', 'ACTIF',    'AE-067-AA'),
            ('AE-RECETTE-US67-B', 'SUSPENDU', 'AE-067-AB'),
            ('AE-RECETTE-US67-C', 'IMPAYE',   'AE-067-AC')
        ) AS cas(numero, statut, immat)
    LOOP
        CONTINUE WHEN EXISTS (SELECT 1 FROM contrat WHERE numero = v_cas.numero);

        INSERT INTO vehicule (immatriculation, marque, modele, energie, date_mise_circulation, date_acquisition,
                              usage, km_annuel, stationnement, source)
        VALUES (v_cas.immat, 'Renault', 'Clio', 'ESSENCE', DATE '2021-03-01', DATE '2021-06-15',
                'TRAJET_TRAVAIL', 12000, 'PARKING_PRIVE', 'PLAQUE')
        RETURNING id INTO v_vehicule;

        INSERT INTO conducteur (est_souscripteur, date_naissance, date_permis, coefficient_bonus_malus,
                                annees_assurance, nb_sinistres_3_ans, eligible_en_ligne)
        VALUES (TRUE, DATE '1985-07-14', DATE '2004-08-10', 0.68, 18, 0, TRUE)
        RETURNING id INTO v_conducteur;

        INSERT INTO devis_enregistre (compte_id, produit, statut_devis, date_creation,
                                      date_fin_validite, date_dernier_contact)
        VALUES (v_compte, 'AUTO', 'RECAP_VALIDE', v_signe, (v_signe::DATE + 30), v_signe)
        RETURNING id INTO v_devis;

        INSERT INTO devis_auto (devis_id, vehicule_id, conducteur_id, assure_plus_un_an,
                                date_effet_souhaitee, formule_choisie, prix_mensuel_ttc, prix_annuel_ttc,
                                date_creation, date_modification)
        VALUES (v_devis, v_vehicule, v_conducteur, TRUE, (v_signe::DATE + 1),
                'TIERS', 30.00, 360.00, v_signe, v_signe)
        RETURNING id INTO v_devis_auto;

        INSERT INTO contrat (numero, produit, compte_id, statut, formule, franchise, cotisation_mensuelle,
                             cotisation_annuelle, resiliation_hamon, date_effet, frequence_paiement,
                             jour_prelevement, mandat_sepa_id, vehicule_id, conducteur_principal_id,
                             devis_auto_id, devis_id, signe_le, justificatifs_recus, date_creation)
        VALUES (v_cas.numero, 'AUTO', v_compte, v_cas.statut, 'TIERS', 400.00, 30.00, 360.00, FALSE,
                v_signe::DATE, 'MENSUEL', 5, v_mandat, v_vehicule, v_conducteur, v_devis_auto, v_devis,
                v_signe, TRUE, v_signe)
        RETURNING id INTO v_contrat;

        INSERT INTO historique_statut_contrat (contrat_id, statut_avant, statut_apres, change_le, motif, auteur)
        VALUES (v_contrat, NULL, v_cas.statut, v_signe, 'Données de recette US-67', 'SYSTEME');

        INSERT INTO document (contrat_id, type, version, statut, motif, stocke)
        VALUES (v_contrat, 'CONDITIONS_PARTICULIERES', 1, 'EN_VIGUEUR', 'Données de recette US-67', FALSE);

    END LOOP;
END $$;
