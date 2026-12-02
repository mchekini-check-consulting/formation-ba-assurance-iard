-- US-68 (IA-242, recette « Mes devis », PDF et purge RGPD des devis auto) : compte dédié test.us68@assureasy.fr
-- (Sophie Leroy) avec :
--   * un devis auto valide (créé il y a 5 jours, Peugeot 208, formule Intermédiaire, 2 options) ;
--   * un devis auto expiré (créé il y a 45 jours, Citroën C3, Tous risques) ;
--   * un devis auto sans contact depuis plus de 3 ans, À PURGER (Renault Twingo, avec fiche souscripteur, conducteur
--     et véhicule) ;
--   * un devis auto devenu contrat (AE-RECETTE-US68-A, Toyota Yaris) : jamais purgé ;
--   * un autre devis de plus de 3 ans, sans fiche souscripteur (donc invisible dans « Mes devis »), qui partage le
--     véhicule et le conducteur du contrat : la purge le supprime mais garde le véhicule et le conducteur ;
--   * deux devis habitation (un valide, un expiré) pour la non-régression.
-- Le contrat est comme un contrat signé normalement : prélèvement le 5, le 10 ou le 15, 12 échéances de l'année
-- (Payée jusqu'à aujourd'hui, À venir ensuite), échéancier annuel enregistré.
-- Ses échéances payées ont leur prélèvement accepté et leur facture (une par mois, PDF généré par l'application).
-- Un second compte (test.us68.autre@assureasy.fr) porte un devis auto valide : il sert à vérifier qu'un client ne
-- voit jamais le devis d'un autre.
--
-- Chargé seulement si DONNEES_TEST_ACTIVES=true (local, dev, qualif ; jamais en preprod ni en prod), jamais dans une
-- migration. Rejouable : un cas déjà présent n'est jamais recréé ni modifié (un devis purgé est recréé au démarrage
-- suivant). __MOT_DE_PASSE_HASH__ est remplacé au chargement par l'empreinte du mot de passe de recette commun.
DO $$
DECLARE
    v_compte     BIGINT;
    v_autre      BIGINT;
    v_mandat     BIGINT;
    v_vehicule   BIGINT;
    v_conducteur BIGINT;
    v_devis_auto BIGINT;
    v_contrat    BIGINT;
    v_cas        RECORD;
    v_jour       DATE := CURRENT_DATE;
    v_maintenant TIMESTAMPTZ := NOW();
    v_creation   TIMESTAMPTZ;
    v_dernier    DATE;
    v_effet      DATE;
    v_prelev     INTEGER;
    v_signe      TIMESTAMPTZ;
    v_ech        RECORD;
    v_document   BIGINT;
    v_facture    BIGINT;
    v_numero_fac TEXT;
    v_ref        UUID;
BEGIN
    -- Contrat devenu contrat : comme un contrat signé normalement (RG1 d'US-64). Le jour de prélèvement est le 5, le 10
    -- ou le 15 (le dernier atteint), la date d'effet tombe ce jour-là deux mois plus tôt, le contrat a signé 20 jours
    -- avant son effet, et l'année d'assurance compte 12 échéances : « Payée » jusqu'à aujourd'hui, « À venir » ensuite.
    SELECT g::DATE INTO v_dernier
    FROM GENERATE_SERIES(CURRENT_DATE - 31, CURRENT_DATE, INTERVAL '1 day') AS g
    WHERE EXTRACT(DAY FROM g) IN (5, 10, 15)
    ORDER BY g DESC LIMIT 1;
    v_prelev := EXTRACT(DAY FROM v_dernier);
    v_effet := (v_dernier - INTERVAL '2 months')::DATE;
    v_signe := v_maintenant - MAKE_INTERVAL(days => v_jour - (v_effet - 20));

    SELECT id INTO v_compte FROM compte WHERE email = 'test.us68@assureasy.fr';
    IF v_compte IS NULL THEN
        INSERT INTO compte (email, mot_de_passe_hash, date_creation, profil, civilite, nom, prenom, date_naissance,
                            telephone)
        VALUES ('test.us68@assureasy.fr', '__MOT_DE_PASSE_HASH__', v_maintenant, 'ASSURE', 'madame', 'Leroy',
                'Sophie', DATE '1990-09-23', '0611223344')
        RETURNING id INTO v_compte;
    END IF;

    SELECT id INTO v_autre FROM compte WHERE email = 'test.us68.autre@assureasy.fr';
    IF v_autre IS NULL THEN
        INSERT INTO compte (email, mot_de_passe_hash, date_creation, profil, civilite, nom, prenom, date_naissance,
                            telephone)
        VALUES ('test.us68.autre@assureasy.fr', '__MOT_DE_PASSE_HASH__', v_maintenant, 'ASSURE', 'monsieur',
                'Bernard', 'Paul', DATE '1982-02-02', '0655443322')
        RETURNING id INTO v_autre;
    END IF;

    -- Devis auto : un cas par ligne (marqueur, compte, créé il y a n jours, formule, options, mensuel, annuel,
    -- marque, modèle, immatriculation, bonus-malus).
    FOR v_cas IN
        SELECT * FROM (VALUES
            ('VALIDE',  v_compte, 5,    'INTER', 'ASSISTANCE_0KM,PROTECTION_CONDUCTEUR', 39.90, 478.80,
             'Peugeot', '208',     'AE-068-VA', 0.80),
            ('EXPIRE',  v_compte, 45,   'TR',    NULL,                                    62.50, 750.00,
             'Citroën', 'C3',      'AE-068-EX', 0.95),
            ('PURGE',   v_compte, 1135, 'TIERS', NULL,                                    31.00, 372.00,
             'Renault', 'Twingo',  'AE-068-PU', 1.00),
            ('AUTRE',   v_autre,  3,    'INTER', 'BRIS_GLACE',                            44.20, 530.40,
             'Dacia',   'Sandero', 'AE-068-AU', 0.90)
        ) AS cas(marqueur, compte, jours, formule, options, mensuel, annuel, marque, modele, immat, bonus_malus)
    LOOP
        CONTINUE WHEN EXISTS (SELECT 1 FROM devis_auto WHERE ancien_assureur = 'Recette US-68 : ' || v_cas.marqueur);
        v_creation := v_maintenant - make_interval(days => v_cas.jours);

        INSERT INTO vehicule (immatriculation, marque, modele, version, energie, date_mise_circulation, usage,
                              km_annuel, stationnement, source)
        VALUES (v_cas.immat, v_cas.marque, v_cas.modele, 'Recette US-68', 'ESSENCE', DATE '2021-03-01', 'PRIVE',
                10000, 'GARAGE_FERME', 'PLAQUE')
        RETURNING id INTO v_vehicule;

        INSERT INTO conducteur (est_souscripteur, date_naissance, date_permis, coefficient_bonus_malus,
                                annees_assurance, nb_sinistres_3_ans, eligible_en_ligne, conducteur_principal)
        VALUES (TRUE, DATE '1990-09-23', DATE '2009-06-15', v_cas.bonus_malus, 12, 0, TRUE, 'MOI_MEME')
        RETURNING id INTO v_conducteur;

        INSERT INTO devis_auto (vehicule_id, conducteur_id, assure_vehicule, ancien_assureur,
                                formule_choisie, options_choisies, prix_mensuel_ttc, prix_annuel_ttc,
                                date_fin_validite, date_creation, date_modification)
        VALUES (v_vehicule, v_conducteur, 'NON', 'Recette US-68 : ' || v_cas.marqueur,
                v_cas.formule, v_cas.options, v_cas.mensuel, v_cas.annuel,
                v_creation::DATE + 30, v_creation, v_creation)
        RETURNING id INTO v_devis_auto;

        INSERT INTO souscripteur_auto (devis_auto_id, compte_id, civilite, nom, prenom, date_naissance, telephone,
                                       adresse, code_postal, ville, date_creation, date_modification)
        SELECT v_devis_auto, c.id, c.civilite, c.nom, c.prenom, c.date_naissance, c.telephone,
               '14 rue des Tulipes', '69003', 'Lyon', v_creation, v_creation
        FROM compte c WHERE c.id = v_cas.compte;
    END LOOP;

    -- Devis auto devenu contrat (jamais purgé).
    IF NOT EXISTS (SELECT 1 FROM contrat WHERE numero = 'AE-RECETTE-US68-A') THEN
        v_creation := v_signe - INTERVAL '2 days';

        INSERT INTO mandat_sepa (compte_id, rum, titulaire, iban_debut, iban_fin, bic, banque, jour_prelevement,
                                 date_debut, date_premier_prelevement, date_creation, date_signature, statut)
        VALUES (v_compte, 'AE-RUM-US68-A', 'Sophie Leroy', 'FR76', '4455', 'AGRIFRPPXXX', 'Banque de recette', v_prelev,
                v_effet, v_effet, v_signe, v_signe, 'ACTIF')
        RETURNING id INTO v_mandat;

        INSERT INTO vehicule (immatriculation, marque, modele, version, energie, date_mise_circulation, usage,
                              km_annuel, stationnement, source)
        VALUES ('AE-068-CO', 'Toyota', 'Yaris', 'Recette US-68', 'HYBRIDE', DATE '2022-05-01', 'PRIVE', 9000,
                'GARAGE_FERME', 'PLAQUE')
        RETURNING id INTO v_vehicule;

        INSERT INTO conducteur (est_souscripteur, date_naissance, date_permis, coefficient_bonus_malus,
                                annees_assurance, nb_sinistres_3_ans, eligible_en_ligne, conducteur_principal)
        VALUES (TRUE, DATE '1990-09-23', DATE '2009-06-15', 0.85, 12, 0, TRUE, 'MOI_MEME')
        RETURNING id INTO v_conducteur;

        INSERT INTO devis_auto (vehicule_id, conducteur_id, assure_vehicule, ancien_assureur, formule_choisie,
                                prix_mensuel_ttc, prix_annuel_ttc, date_fin_validite, date_creation,
                                date_modification)
        VALUES (v_vehicule, v_conducteur, 'NON', 'Recette US-68 : CONTRAT', 'TIERS', 28.40, 340.80,
                v_creation::DATE + 30, v_creation, v_creation)
        RETURNING id INTO v_devis_auto;

        INSERT INTO souscripteur_auto (devis_auto_id, compte_id, civilite, nom, prenom, date_naissance, telephone,
                                       adresse, code_postal, ville, date_creation, date_modification)
        SELECT v_devis_auto, c.id, c.civilite, c.nom, c.prenom, c.date_naissance, c.telephone,
               '14 rue des Tulipes', '69003', 'Lyon', v_creation, v_creation
        FROM compte c WHERE c.id = v_compte;

        INSERT INTO contrat (numero, produit, compte_id, statut, formule, franchise, cotisation_mensuelle,
                             cotisation_annuelle, resiliation_hamon, date_effet, frequence_paiement,
                             jour_prelevement, mandat_sepa_id, vehicule_id, conducteur_principal_id,
                             devis_auto_id, signe_le, justificatifs_recus, date_creation)
        VALUES ('AE-RECETTE-US68-A', 'AUTO', v_compte, 'ACTIF', 'TIERS', 0.00, 28.40, 340.80, FALSE,
                v_effet, 'MENSUEL', v_prelev, v_mandat, v_vehicule, v_conducteur, v_devis_auto, v_signe, TRUE,
                v_signe)
        RETURNING id INTO v_contrat;

        INSERT INTO historique_statut_contrat (contrat_id, statut_avant, statut_apres, change_le, motif, auteur)
        VALUES (v_contrat, NULL, 'ACTIF', v_signe, 'Données de recette US-68', 'SYSTEME');
    END IF;

    -- Reprise d'un contrat chargé avant cette correction (effet un 27, échéancier de « rattrapage » créé par
    -- l'application) : mêmes dates que ci-dessus, sans recréer le contrat. Ses échéances (toutes « À venir », jamais
    -- prélevées) sont remplacées par les 12 de l'année d'assurance. Un contrat déjà prélevé ou déjà signé normalement
    -- (échéancier d'origine « SIGNATURE ») n'est pas touché.
    SELECT c.id INTO v_contrat FROM contrat c
    WHERE c.numero = 'AE-RECETTE-US68-A'
      AND NOT EXISTS (SELECT 1 FROM echeancier_annuel a WHERE a.contrat_id = c.id AND a.origine = 'SIGNATURE')
      AND NOT EXISTS (SELECT 1 FROM prelevement p WHERE p.contrat_id = c.id);
    IF v_contrat IS NOT NULL THEN
        v_creation := v_signe - INTERVAL '2 days';
        UPDATE mandat_sepa SET jour_prelevement = v_prelev, date_debut = v_effet, date_premier_prelevement = v_effet,
                               date_creation = v_signe, date_signature = v_signe
        WHERE id = (SELECT mandat_sepa_id FROM contrat WHERE id = v_contrat);
        UPDATE devis_auto SET date_creation = v_creation, date_modification = v_creation,
                              date_fin_validite = v_creation::DATE + 30
        WHERE id = (SELECT devis_auto_id FROM contrat WHERE id = v_contrat);
        UPDATE souscripteur_auto SET date_creation = v_creation, date_modification = v_creation
        WHERE devis_auto_id = (SELECT devis_auto_id FROM contrat WHERE id = v_contrat);
        UPDATE contrat SET date_effet = v_effet, jour_prelevement = v_prelev, signe_le = v_signe,
                           date_creation = v_signe
        WHERE id = v_contrat;
        UPDATE historique_statut_contrat SET change_le = v_signe WHERE contrat_id = v_contrat;

        DELETE FROM echeancier_annuel WHERE contrat_id = v_contrat;
        DELETE FROM echeance WHERE contrat_id = v_contrat;

        INSERT INTO echeance (contrat_id, date_echeance, montant_ht, taxe, montant_ttc, statut)
        SELECT v_contrat, (v_effet + MAKE_INTERVAL(months => n))::DATE, 24.07, 4.33, 28.40,
               CASE WHEN (v_effet + MAKE_INTERVAL(months => n))::DATE <= CURRENT_DATE THEN 'PAYEE' ELSE 'A_VENIR' END
        FROM GENERATE_SERIES(0, 11) AS n;

        INSERT INTO echeancier_annuel (contrat_id, debut_annee, origine) VALUES (v_contrat, v_effet, 'SIGNATURE');
    END IF;

    -- Factures et prélèvements acceptés des échéances payées du contrat, comme après un prélèvement accepté : une facture par mois, numéro
    -- FAC-AAAA-NNNNNN pris dans le compteur des factures, période du mois de l'échéance, PDF généré ensuite par
    -- l'application (document « FACTURE » pas encore stocké). 28,40 € TTC = 24,07 € HT + 4,33 € de taxe (taux auto
    -- 18 %), la répartition de l'application ; les échéances de recette d'origine (21,40 + 7,00) sont alignées dessus.
    -- Une échéance qui a déjà sa facture n'en reçoit pas de seconde.
    SELECT id INTO v_contrat FROM contrat WHERE numero = 'AE-RECETTE-US68-A';
    IF v_contrat IS NOT NULL THEN
        UPDATE echeance SET montant_ht = 24.07, taxe = 4.33
        WHERE contrat_id = v_contrat AND montant_ht = 21.40 AND taxe = 7.00;
        FOR v_ech IN
            SELECT e.* FROM echeance e
            WHERE e.contrat_id = v_contrat AND e.statut = 'PAYEE'
              AND NOT EXISTS (SELECT 1 FROM facture f WHERE f.contrat_id = v_contrat AND f.periode_debut = e.date_echeance)
            ORDER BY e.date_echeance
        LOOP
            v_facture := NEXTVAL(PG_GET_SERIAL_SEQUENCE('facture', 'id'));
            v_numero_fac := 'FAC-' || EXTRACT(YEAR FROM v_ech.date_echeance)::INT || '-' || LPAD(v_facture::TEXT, 6, '0');
            INSERT INTO document (contrat_id, type, reference, version, statut, motif, stocke)
            VALUES (v_contrat, 'FACTURE', v_numero_fac, 1, 'EN_VIGUEUR', 'Facture générée après le prélèvement', FALSE)
            RETURNING id INTO v_document;
            INSERT INTO facture (id, numero, contrat_id, periode_debut, periode_fin, montant_ht, taxe, montant_ttc,
                                 document_id, generee_le)
            VALUES (v_facture, v_numero_fac, v_contrat, v_ech.date_echeance,
                    (v_ech.date_echeance + INTERVAL '1 month' - INTERVAL '1 day')::DATE, v_ech.montant_ht, v_ech.taxe,
                    v_ech.montant_ttc, v_document,
                    v_ech.date_echeance + CASE EXTRACT(ISODOW FROM v_ech.date_echeance)::INT WHEN 6 THEN 2 WHEN 7 THEN 1 ELSE 0 END
                    + TIME '08:00');
        END LOOP;

        -- Le prélèvement accepté de chaque échéance payée, relié à sa facture : le traitement de 08h00 d'un jour ouvré
        -- (un week-end, le lundi), notification déjà faite (rien n'est renvoyé).
        INSERT INTO prelevement (echeance_id, contrat_id, mandat_sepa_id, montant_ttc, envoye_le, resultat, facture_id,
                                 notifie_le)
        SELECT e.id, e.contrat_id, c.mandat_sepa_id, e.montant_ttc, t.envoi, 'ACCEPTE', f.id, t.envoi + INTERVAL '2 minutes'
        FROM echeance e
        JOIN contrat c ON c.id = e.contrat_id
        JOIN facture f ON f.contrat_id = e.contrat_id AND f.periode_debut = e.date_echeance
        CROSS JOIN LATERAL (
            SELECT e.date_echeance + CASE EXTRACT(ISODOW FROM e.date_echeance)::INT WHEN 6 THEN 2 WHEN 7 THEN 1 ELSE 0 END
                   + TIME '08:00' AS envoi) t
        WHERE e.contrat_id = v_contrat AND e.statut = 'PAYEE'
          AND NOT EXISTS (SELECT 1 FROM prelevement p WHERE p.echeance_id = e.id);
    END IF;

    -- Ancien devis sans fiche souscripteur, qui utilise le même véhicule et le même conducteur que le contrat.
    INSERT INTO devis_auto (vehicule_id, conducteur_id, assure_vehicule, ancien_assureur, formule_choisie,
                            prix_mensuel_ttc, prix_annuel_ttc, date_fin_validite, date_creation, date_modification)
    SELECT c.vehicule_id, c.conducteur_principal_id, 'NON', 'Recette US-68 : PURGE PARTAGE', 'TIERS', 28.40,
           340.80, (v_maintenant - INTERVAL '1200 days')::DATE + 30, v_maintenant - INTERVAL '1200 days',
           v_maintenant - INTERVAL '1200 days'
    FROM contrat c
    WHERE c.numero = 'AE-RECETTE-US68-A'
      AND NOT EXISTS (SELECT 1 FROM devis_auto WHERE ancien_assureur = 'Recette US-68 : PURGE PARTAGE');

    -- Devis habitation (non-régression).
    FOR v_cas IN
        SELECT * FROM (VALUES
            ('Recette US-68 habitation valide',  8,  'confort',     14.72),
            ('Recette US-68 habitation expiré', 50,  'essentielle', 10.10)
        ) AS cas(adresse, jours, formule, mensuel)
    LOOP
        CONTINUE WHEN EXISTS (SELECT 1 FROM devis_enregistre WHERE compte_id = v_compte AND adresse = v_cas.adresse);
        v_creation := v_maintenant - make_interval(days => v_cas.jours);
        v_ref := GEN_RANDOM_UUID();

        INSERT INTO recommandation_devis (reference, valeur_contenu, objets_valeur, appareils_couteux, remboursement,
                                          assistance, litiges, priorite, formule, raisons, options, date_creation)
        VALUES (v_ref, 20000, FALSE, FALSE, 'neuf', FALSE, FALSE, 'prix', v_cas.formule,
                ARRAY['Données de recette US-68'], ARRAY[]::TEXT[], v_creation);

        INSERT INTO devis_enregistre (compte_id, reference, produit, type_logement, adresse, code_postal, ville,
                                      surface, formule, options, franchise, prix_mensuel, date_creation,
                                      date_fin_validite, date_dernier_contact)
        VALUES (v_compte, v_ref, 'HABITATION', 'appartement', v_cas.adresse, '69003', 'Lyon', 55, v_cas.formule,
                ARRAY[]::TEXT[], '300', v_cas.mensuel, v_creation, v_creation::DATE + 30, v_creation);
    END LOOP;
END $$;
