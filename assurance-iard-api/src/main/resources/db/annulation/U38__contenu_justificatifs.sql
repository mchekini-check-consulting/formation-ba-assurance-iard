-- IA-241 : annulation de V38__contenu_justificatifs.sql.
--
-- NE JAMAIS EXÉCUTER AUTOMATIQUEMENT. Ce dossier (db/annulation) n'est pas lu par Flyway : ce script ne sert qu'en
-- cas d'incident, lancé à la main par un administrateur, APRÈS avoir redéployé une version du backend antérieure à
-- IA-241. Le script retire aussi la ligne version '38' de flyway_schema_history.
--
-- ATTENTION : le contenu des justificatifs déposés depuis IA-241 est perdu (il n'existe qu'en base). Faire une
-- sauvegarde de la table justificatif_contenu avant de lancer ce script.
BEGIN;

DROP TABLE IF EXISTS justificatif_contenu;
ALTER TABLE justificatif DROP CONSTRAINT IF EXISTS ck_justificatif_statut;
ALTER TABLE justificatif DROP COLUMN IF EXISTS statut;
ALTER TABLE justificatif DROP COLUMN IF EXISTS empreinte;

DELETE FROM flyway_schema_history WHERE version = '38';

COMMIT;
