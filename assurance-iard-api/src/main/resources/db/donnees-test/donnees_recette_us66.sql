-- US-66 (IA-243, recette « Mon compte ») : fiches souscripteur des contrats auto de recette de Camille
-- (recette.auto@assureasy.fr), qui n'en avaient pas. Avec le contrat habitation AE-RECETTE-H01 (T-05), Camille a ainsi
-- des contrats habitation et auto à régénérer ; les fiches des contrats AE-RECETTE-A09 (Résilié) et AE-RECETTE-A10
-- (Renoncé) ne doivent pas changer. Le compte de Camille reste sans adresse : « Mon compte » propose celle de sa
-- dernière souscription auto. Le prospect sans contrat (recette.prospect) vient de T-05.
--
-- Chargé seulement si DONNEES_TEST_ACTIVES=true (local, dev, qualif ; jamais en preprod ni en prod), après les comptes
-- de recette. Jamais dans une migration. Rejouable : une fiche déjà présente n'est jamais recréée ni modifiée.
INSERT INTO souscripteur_auto (devis_auto_id, compte_id, civilite, nom, prenom, date_naissance, telephone, adresse,
                               code_postal, ville, date_creation, date_modification)
SELECT c.devis_auto_id, co.id, co.civilite, co.nom, co.prenom, co.date_naissance, co.telephone, '8 allée des Tests',
       '33000', 'Bordeaux', NOW(), NOW()
FROM contrat c
JOIN compte co ON co.id = c.compte_id
WHERE co.email = 'recette.auto@assureasy.fr'
  AND c.numero ~ '^AE-RECETTE-A(0[1-9]|10)$'
  AND c.devis_auto_id IS NOT NULL
  AND co.civilite IS NOT NULL AND co.nom IS NOT NULL AND co.prenom IS NOT NULL
  AND co.date_naissance IS NOT NULL AND co.telephone IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM souscripteur_auto s WHERE s.devis_auto_id = c.devis_auto_id);
