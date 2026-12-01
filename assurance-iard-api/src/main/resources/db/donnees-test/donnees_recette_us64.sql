-- US-64 (recette) : six contrats actifs dont une échéance, datée du dernier 5, 10 ou 15 atteint, est prélevée au
-- prochain passage du traitement un jour ouvré :
--   habitation : AE-RECETTE-US64-H05 accepté, -H10 IBAN 0002, -H15 IBAN 0003
--   auto       : AE-RECETTE-US64-A05 IBAN 0003, -A10 accepté, -A15 IBAN 0002
-- Tous sur un compte dédié, prelevement.recette@assureasy.fr (même mot de passe que les autres comptes de recette).
-- Chacun a les 12 échéances de son année d'assurance, commencée deux mois avant l'échéance à prélever : les deux
-- précédentes sont « Payée », celle-ci et les neuf suivantes « À venir ». Un septième, habitation,
--   AE-RECETTE-US64-NVA (AC2) : première année payée ; la suivante commence au 5, 10 ou 15 situé entre 14 et 30 jours
--   (au plus près de 20), pour que son échéancier annuel parte au prochain passage (30 jours avant le prélèvement).
-- Un huitième, habitation, AE-RECETTE-US64-GRP (décision PO) : effet le 1er du mois précédant le dernier 5 atteint,
--   première échéance de ce 5, jamais prélevée, regroupant deux mensualités (37,00 €), puis dix de 18,50 € ; IBAN
--   accepté : sa facture couvre depuis la date d'effet.
-- Les échéanciers sont déjà enregistrés (comme après une signature) : le rattrapage ne les touche pas.
--
-- Chargé seulement si DONNEES_TEST_ACTIVES=true (local, dev, qualif ; jamais en preprod ni en prod), après les comptes
-- de recette. Jamais dans une migration. Rejouable : un contrat déjà présent n'est jamais recréé ni modifié.
DO $$
DECLARE
    v_compte    BIGINT;
    v_cas       RECORD;
    v_numero    TEXT;
    v_rum       TEXT;
    v_ref       UUID;
    v_dossier   BIGINT;
    v_mandat    BIGINT;
    v_vehicule  BIGINT;
    v_conduct   BIGINT;
    v_devis     BIGINT;
    v_devisauto BIGINT;
    v_contrat   BIGINT;
    v_date      DATE;
    v_effet     DATE;
    v_jour      INTEGER;
    v_nouvelle  BOOLEAN;
    v_groupee   BOOLEAN;
BEGIN
    INSERT INTO compte (email, mot_de_passe_hash, date_creation, profil, civilite, nom, prenom, date_naissance,
                        telephone)
    SELECT 'prelevement.recette@assureasy.fr', mot_de_passe_hash, NOW(), 'ASSURE', 'madame', 'Martin', 'Dominique',
           DATE '1988-04-12', '0612345671'
    FROM compte WHERE email = 'recette.assure1@assureasy.fr'
    AND NOT EXISTS (SELECT 1 FROM compte WHERE email = 'prelevement.recette@assureasy.fr');

    SELECT id INTO v_compte FROM compte WHERE email = 'prelevement.recette@assureasy.fr';
    IF v_compte IS NULL THEN
        RAISE NOTICE 'Données de test US-64 : comptes de recette absents, contrats ignorés';
        RETURN;
    END IF;

    FOR v_cas IN
        SELECT * FROM (VALUES ('H05', FALSE, 5, '0001'), ('H10', FALSE, 10, '0002'), ('H15', FALSE, 15, '0003'),
                              ('A05', TRUE, 5, '0003'), ('A10', TRUE, 10, '0001'), ('A15', TRUE, 15, '0002'),
                              ('NVA', FALSE, NULL, '0001'),
                              ('GRP', FALSE, 5, '0001'))
            AS cas(code, auto, jour, iban_fin)
    LOOP
        v_numero := 'AE-RECETTE-US64-' || v_cas.code;
        v_rum := 'AE-RUM-RECETTE-US64-' || v_cas.code;
        CONTINUE WHEN EXISTS (SELECT 1 FROM contrat WHERE numero = v_numero);

        v_nouvelle := v_cas.code = 'NVA';
        v_groupee := v_cas.code = 'GRP';
        IF v_nouvelle THEN
            -- Premier prélèvement de la nouvelle année : à défaut d'un 5, 10 ou 15 à 14 jours ou plus, le plus proche.
            SELECT jours.d INTO v_date
            FROM (SELECT g::DATE AS d
                  FROM GENERATE_SERIES(CURRENT_DATE + 1, CURRENT_DATE + 30, INTERVAL '1 day') AS g
                  WHERE EXTRACT(DAY FROM g) IN (5, 10, 15)) AS jours
            ORDER BY (jours.d >= CURRENT_DATE + 14) DESC, ABS(jours.d - (CURRENT_DATE + 20))
            LIMIT 1;
            v_jour := EXTRACT(DAY FROM v_date);
            v_effet := (v_date - INTERVAL '1 year')::DATE;
        ELSE
            v_jour := v_cas.jour;
            v_date := DATE_TRUNC('month', CURRENT_DATE)::DATE + (v_jour - 1);
            IF v_date > CURRENT_DATE THEN
                v_date := (v_date - INTERVAL '1 month')::DATE;
            END IF;
            v_effet := (v_date - INTERVAL '2 months')::DATE;
            IF v_groupee THEN
                v_effet := (DATE_TRUNC('month', v_date) - INTERVAL '1 month')::DATE;
            END IF;
        END IF;

        IF v_cas.auto THEN
            INSERT INTO mandat_sepa (compte_id, rum, titulaire, iban_debut, iban_fin, bic, banque, jour_prelevement,
                                     date_debut, date_premier_prelevement, date_creation, date_signature, statut)
            VALUES (v_compte, v_rum, 'Dominique Martin', 'FR76', v_cas.iban_fin, 'AGRIFRPPXXX', 'Banque de recette',
                    v_jour, v_effet, v_effet, NOW(), NOW(), 'ACTIF')
            RETURNING id INTO v_mandat;

            INSERT INTO vehicule (immatriculation, marque, modele, version, energie, date_mise_circulation,
                                  date_acquisition, mode_achat, titulaire_carte_grise, usage, km_annuel,
                                  stationnement, valeur_estimee, source)
            VALUES ('US-0' || v_jour + 40 || '-RC', 'Renault', 'Clio', 'V TCe 90', 'ESSENCE', DATE '2021-03-01',
                    DATE '2021-06-15', 'CREDIT', 'SOUSCRIPTEUR', 'TRAJET_TRAVAIL', 12000, 'PARKING_PRIVE', 11500,
                    'PLAQUE')
            RETURNING id INTO v_vehicule;

            INSERT INTO conducteur (est_souscripteur, date_naissance, date_permis, coefficient_bonus_malus,
                                    annees_assurance, nb_sinistres_3_ans, eligible_en_ligne)
            VALUES (TRUE, DATE '1988-04-12', DATE '2007-05-20', 0.68, 15, 0, TRUE)
            RETURNING id INTO v_conduct;

            INSERT INTO devis_enregistre (compte_id, produit, statut_devis, date_creation, date_fin_validite,
                                          date_dernier_contact)
            VALUES (v_compte, 'AUTO', 'RECAP_VALIDE', NOW(), CURRENT_DATE + 30, NOW())
            RETURNING id INTO v_devis;

            INSERT INTO devis_auto (devis_id, vehicule_id, conducteur_id, assure_plus_un_an, date_effet_souhaitee,
                                    formule_choisie, prix_mensuel_ttc, prix_annuel_ttc, date_creation,
                                    date_modification)
            VALUES (v_devis, v_vehicule, v_conduct, FALSE, v_effet, 'TIERS', 42.00, 504.00, v_effet - 10, NOW())
            RETURNING id INTO v_devisauto;

            INSERT INTO contrat (numero, produit, compte_id, statut, formule, franchise, cotisation_mensuelle,
                                 cotisation_annuelle, resiliation_hamon, date_effet, frequence_paiement,
                                 jour_prelevement, mandat_sepa_id, vehicule_id, conducteur_principal_id,
                                 devis_auto_id, devis_id, signe_le, justificatifs_recus, date_creation)
            VALUES (v_numero, 'AUTO', v_compte, 'ACTIF', 'TIERS', 300.00, 42.00, 504.00, FALSE, v_effet, 'MENSUEL',
                    v_jour, v_mandat, v_vehicule, v_conduct, v_devisauto, v_devis, NOW(), TRUE, NOW())
            RETURNING id INTO v_contrat;
        ELSE
            v_ref := GEN_RANDOM_UUID();
            INSERT INTO recommandation_devis (reference, valeur_contenu, objets_valeur, appareils_couteux,
                                              remboursement, assistance, litiges, priorite, formule, raisons,
                                              options, date_creation)
            VALUES (v_ref, 20000, FALSE, FALSE, 'neuf', FALSE, FALSE, 'prix', 'confort',
                    ARRAY['Données de recette US-64'], ARRAY[]::TEXT[], NOW());

            INSERT INTO dossier_souscription (compte_id, reference_devis, colocataires, date_creation)
            VALUES (v_compte, v_ref, ARRAY[]::TEXT[], NOW())
            RETURNING id INTO v_dossier;

            INSERT INTO mandat_sepa (dossier_id, compte_id, rum, titulaire, iban_debut, iban_fin, jour_prelevement,
                                     date_debut, date_premier_prelevement, date_creation, date_signature)
            VALUES (v_dossier, v_compte, v_rum, 'Dominique Martin', 'FR76', v_cas.iban_fin, v_jour, v_effet,
                    CASE WHEN v_groupee THEN v_date ELSE v_effet END, NOW(), NOW());

            INSERT INTO contrat (dossier_id, numero, statut, adresse_logement, code_postal, ville, type_logement,
                                 surface, franchise, cotisation_mensuelle, cotisation_annuelle, resiliation_hamon,
                                 date_effet, date_creation, signe_le)
            VALUES (v_dossier, v_numero, 'ACTIF', v_jour || ' rue des Prélèvements', '69003', 'Lyon',
                    'appartement', 50, 300.00, 18.50, 222.00, FALSE, v_effet, NOW(), NOW())
            RETURNING id INTO v_contrat;
        END IF;

        INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut)
        SELECT v_contrat, mois.d,
               mois.nombre * CASE WHEN v_cas.auto THEN 31.58 ELSE 16.97 END,
               mois.nombre * CASE WHEN v_cas.auto THEN 10.42 ELSE 1.53 END,
               mois.nombre * CASE WHEN v_cas.auto THEN 42.00 ELSE 18.50 END, CASE WHEN mois.d < (CASE WHEN v_nouvelle THEN CURRENT_DATE ELSE v_date END)
                    THEN 'PAYEE' ELSE 'A_VENIR' END
        FROM (SELECT ((CASE WHEN v_groupee THEN v_date ELSE v_effet END) + MAKE_INTERVAL(months => n))::DATE AS d,
                     CASE WHEN v_groupee AND n = 0 THEN 2 ELSE 1 END AS nombre
              FROM GENERATE_SERIES(0, CASE WHEN v_groupee THEN 10 ELSE 11 END) AS n) AS mois;

        INSERT INTO echeancier_annuel (contrat_id, debut_annee, origine)
        VALUES (v_contrat, v_effet, 'SIGNATURE');
    END LOOP;
END $$;
