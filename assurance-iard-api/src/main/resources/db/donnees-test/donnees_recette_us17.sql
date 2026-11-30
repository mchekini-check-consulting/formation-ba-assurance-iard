-- US-17 (recette) : quatre contrats habitation de Bruno (recette.assure2) avec des pièces à fournir, dont le point de
-- départ des relances déclenche chacun un palier au prochain passage du traitement :
--   AE-RECETTE-US17-J3  : justificatif de domicile jamais déposé, départ il y a 3 jours   -> e-mail J+3
--   AE-RECETTE-US17-J10 : justificatif de domicile FICHIER_PERDU, perdu il y a 10 jours   -> e-mail J+10
--   AE-RECETTE-US17-J20 : justificatif de domicile jamais déposé, départ il y a 20 jours  -> e-mail J+20
--   AE-RECETTE-US17-J30 : justificatif de domicile FICHIER_PERDU, perdu il y a 30 jours   -> alerte gestionnaire J+30
-- La pièce d'identité est déposée (contenu en base) sur les quatre contrats.
--
-- Chargé seulement si DONNEES_TEST_ACTIVES=true (local, dev, qualif ; jamais en preprod ni en prod), après les comptes
-- de recette. Jamais dans une migration. Rejouable : un contrat déjà présent n'est jamais recréé ni modifié (ses dates
-- avancent donc avec le temps ; pour rejouer les paliers, voir la procédure de recette d'US-17).
DO $$
DECLARE
    v_compte  BIGINT;
    v_cas     RECORD;
    v_ref     UUID;
    v_dossier BIGINT;
    v_justif  BIGINT;
    v_depart  TIMESTAMPTZ;
    v_pdf     BYTEA := CONVERT_TO(E'%PDF-1.4\n% Document de recette Assur''Easy US-17\n%%EOF\n', 'UTF8');
BEGIN
    SELECT id INTO v_compte FROM compte WHERE email = 'recette.assure2@assureasy.fr';
    IF v_compte IS NULL THEN
        RAISE NOTICE 'Données de test US-17 : compte recette.assure2 absent, contrats ignorés';
        RETURN;
    END IF;

    FOR v_cas IN
        SELECT * FROM (VALUES ('J3', 3, FALSE), ('J10', 10, TRUE), ('J20', 20, FALSE), ('J30', 30, TRUE))
            AS cas(palier, jours, perdu)
    LOOP
        CONTINUE WHEN EXISTS (SELECT 1 FROM contrat WHERE numero = 'AE-RECETTE-US17-' || v_cas.palier);

        v_depart := NOW() - MAKE_INTERVAL(days => v_cas.jours);
        v_ref := GEN_RANDOM_UUID();

        INSERT INTO recommandation_devis (reference, valeur_contenu, objets_valeur, appareils_couteux, remboursement,
                                          assistance, litiges, priorite, formule, raisons, options, date_creation)
        VALUES (v_ref, 20000, FALSE, FALSE, 'neuf', FALSE, FALSE, 'prix', 'confort',
                ARRAY['Données de recette US-17'], ARRAY[]::TEXT[], v_depart);

        INSERT INTO dossier_souscription (compte_id, reference_devis, colocataires, date_creation)
        VALUES (v_compte, v_ref, ARRAY[]::TEXT[], v_depart)
        RETURNING id INTO v_dossier;

        INSERT INTO mandat_sepa (dossier_id, compte_id, rum, titulaire, iban_debut, iban_fin, jour_prelevement,
                                 date_debut, date_premier_prelevement, date_creation, date_signature)
        VALUES (v_dossier, v_compte, 'AE-RUM-RECETTE-US17-' || v_cas.palier, 'Bruno Petit', 'FR76', '4321', 10,
                v_depart::DATE, (v_depart::DATE + 30), v_depart, v_depart);

        INSERT INTO contrat (dossier_id, numero, statut, adresse_logement, code_postal, ville, type_logement, surface,
                             franchise, cotisation_mensuelle, cotisation_annuelle, resiliation_hamon, date_effet,
                             date_creation, signe_le, date_depart_relances)
        VALUES (v_dossier, 'AE-RECETTE-US17-' || v_cas.palier, 'ACTIF', v_cas.jours || ' rue de la Recette', '69003',
                'Lyon', 'appartement', 50, 300.00, 18.50, 222.00, FALSE, v_depart::DATE, v_depart, v_depart,
                v_depart);

        -- Pièce d'identité déposée, contenu en base (sinon la reprise d'IA-241 la passerait en FICHIER_PERDU).
        INSERT INTO justificatif (dossier_id, categorie, type_document, nom_fichier, type_fichier, taille,
                                  cle_stockage, empreinte, statut)
        VALUES (v_dossier, 'identite', 'carte-identite', 'piece-identite-recette-us17.pdf', 'pdf',
                OCTET_LENGTH(v_pdf), 'recette-us17', ENCODE(SHA256(v_pdf), 'hex'), 'DISPONIBLE')
        RETURNING id INTO v_justif;
        INSERT INTO justificatif_contenu (justificatif_id, contenu, taille_octets)
        VALUES (v_justif, v_pdf, OCTET_LENGTH(v_pdf));
        UPDATE justificatif SET cle_stockage = 'base:justificatif_contenu/' || v_justif WHERE id = v_justif;

        -- Justificatif de domicile : perdu (sans contenu) ou jamais déposé (aucune ligne).
        IF v_cas.perdu THEN
            INSERT INTO justificatif (dossier_id, categorie, type_document, nom_fichier, type_fichier, taille,
                                      cle_stockage, statut, date_perte)
            VALUES (v_dossier, 'domicile', 'quittance-loyer', 'justificatif-domicile-recette-us17.pdf', 'pdf', 48,
                    'recette-us17-perdu.pdf', 'FICHIER_PERDU', v_depart);
        END IF;
    END LOOP;
END $$;
