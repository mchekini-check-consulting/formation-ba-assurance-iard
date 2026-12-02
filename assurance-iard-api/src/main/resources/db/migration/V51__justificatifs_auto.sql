-- US-69 : permettre le rattachement d'un justificatif directement à un contrat auto,
-- sans passer par dossier_souscription (habitation seulement).
-- Contrainte d'intégrité : exactement l'un des deux (dossier_id ou contrat_id) est renseigné.

-- 1. Allonger la colonne categorie (10 → 20 car) pour les pièces auto (ex. « carte_grise »)
ALTER TABLE justificatif ALTER COLUMN categorie TYPE VARCHAR(20);

-- 2. Rendre dossier_id nullable : les justificatifs auto ne passent pas par un dossier_souscription
ALTER TABLE justificatif ALTER COLUMN dossier_id DROP NOT NULL;

-- 3. Ajouter contrat_id (FK vers contrat, utilisé pour les justificatifs auto)
ALTER TABLE justificatif
    ADD COLUMN contrat_id BIGINT,
    ADD CONSTRAINT fk_justificatif_contrat FOREIGN KEY (contrat_id) REFERENCES contrat (id) ON DELETE CASCADE;

-- 4. Exactement l'un des deux doit être renseigné (num_nonnulls = 1 ↔ XOR)
ALTER TABLE justificatif
    ADD CONSTRAINT ck_justificatif_rattachement CHECK (num_nonnulls(dossier_id, contrat_id) = 1);

-- 5. Remplacer l'index d'unicité global (dossier_id, categorie) par deux index partiels :
--    - habitation : un seul fichier par catégorie par dossier_souscription
--    - auto       : un seul fichier par catégorie par contrat
ALTER TABLE justificatif DROP CONSTRAINT uk_justificatif_categorie;

CREATE UNIQUE INDEX uk_justificatif_categorie_dossier
    ON justificatif (dossier_id, categorie) WHERE dossier_id IS NOT NULL;

CREATE UNIQUE INDEX uk_justificatif_categorie_contrat
    ON justificatif (contrat_id, categorie) WHERE contrat_id IS NOT NULL;

-- 6. Préremplir date_depart_relances pour les contrats auto ACTIF_JUSTIFICATIFS_ATTENDUS
--    déjà signés mais sans date de départ.
--    On utilise NOW() (date de mise en ligne d'US-69, pas la date de signature) pour éviter
--    que le premier passage du batch génère des relances J+3/J+10/J+20/J+30 en rafale sur
--    des contrats signés il y a plusieurs semaines.
--    Les contrats EN_ATTENTE_EFFET ne sont pas touchés ici (question PO).
UPDATE contrat
SET date_depart_relances = NOW()
WHERE produit = 'AUTO'
  AND statut = 'ACTIF_JUSTIFICATIFS_ATTENDUS'
  AND signe_le IS NOT NULL
  AND date_depart_relances IS NULL;
