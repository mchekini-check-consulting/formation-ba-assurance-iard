-- IA-241 (recette) : un justificatif « perdu » sur le compte d'Alice (recette.assure1, contrat AE-RECETTE-1).
-- Chargé seulement si DONNEES_TEST_ACTIVES=true (local, dev, qualif ; jamais en preprod ni en prod), après les
-- données des comptes de recette. Jamais dans une migration.
--
-- Son justificatif de domicile est créé au statut FICHIER_PERDU, sans contenu en base : « Mes documents » affiche
-- « Ce document n'est plus disponible. Merci de le déposer à nouveau. » avec le bouton « Déposer à nouveau ».
-- Rejouable : rien n'est fait si ce justificatif existe déjà (perdu, ou déjà redéposé par le testeur). Pour rejouer
-- le cas après un nouveau dépôt, supprimer la ligne justificatif 'justificatif-domicile-recette-perdu.pdf'.
DO $$
DECLARE
    v_dossier BIGINT;
BEGIN
    SELECT c.dossier_id INTO v_dossier FROM contrat c WHERE c.numero = 'AE-RECETTE-1';
    IF v_dossier IS NULL THEN
        RAISE NOTICE 'Données de test IA-241 : contrat AE-RECETTE-1 absent, justificatif perdu ignoré';
        RETURN;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM justificatif WHERE dossier_id = v_dossier AND categorie = 'domicile') THEN
        INSERT INTO justificatif (dossier_id, categorie, type_document, nom_fichier, type_fichier, taille,
                                  cle_stockage, statut)
        VALUES (v_dossier, 'domicile', 'quittance-loyer', 'justificatif-domicile-recette-perdu.pdf', 'pdf', 48,
                'recette-ia241-perdu.pdf', 'FICHIER_PERDU');
    END IF;
END $$;
