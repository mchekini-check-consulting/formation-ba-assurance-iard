-- US-17 (IA-72) : annulation de V39__relances_pieces_manquantes.sql.
--
-- NE JAMAIS EXÉCUTER AUTOMATIQUEMENT. Ce dossier (db/annulation) n'est pas lu par Flyway : ce script ne sert qu'en
-- cas d'incident, lancé à la main par un administrateur, APRÈS avoir redéployé une version du backend antérieure à
-- US-17. Le script retire aussi la ligne version '39' de flyway_schema_history.
--
-- ATTENTION : l'historique des relances envoyées est perdu ; si V39 est réappliquée ensuite, les relances repartent
-- de la date de réapplication.
BEGIN;

DROP TABLE IF EXISTS relance_piece;
ALTER TABLE justificatif DROP COLUMN IF EXISTS date_perte;
ALTER TABLE contrat DROP COLUMN IF EXISTS date_depart_relances;

DELETE FROM flyway_schema_history WHERE version = '39';

COMMIT;
