-- Annulation de V46 (US-64), à exécuter à la main : jamais appliquée par l'application.
-- Les échéances enregistrées dans la table echeance et leurs statuts sont conservés (elle existait avant V46).
DROP TABLE IF EXISTS prelevement;
DROP TABLE IF EXISTS echeancier_annuel;
DELETE FROM flyway_schema_history WHERE version = '46';
