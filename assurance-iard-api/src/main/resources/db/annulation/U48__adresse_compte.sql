-- Annulation de V48 (IA-243, US-66), à exécuter à la main : jamais appliquée par l'application.
-- Les adresses saisies dans « Mon compte » sur les comptes sont perdues ; les fiches souscripteur_auto sont
-- conservées.
ALTER TABLE compte
    DROP COLUMN IF EXISTS adresse,
    DROP COLUMN IF EXISTS code_postal,
    DROP COLUMN IF EXISTS ville;
DELETE FROM flyway_schema_history WHERE version = '48';
