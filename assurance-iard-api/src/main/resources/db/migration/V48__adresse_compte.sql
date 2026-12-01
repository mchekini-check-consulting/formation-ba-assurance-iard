-- IA-243 (US-66) « Mon compte » : adresse personnelle du client sur son compte.
-- Colonnes facultatives, sans contrainte : les comptes existants restent valables, et l'ancienne version de
-- l'application continue de fonctionner sur la même base.
ALTER TABLE compte
    ADD COLUMN adresse     VARCHAR(255),
    ADD COLUMN code_postal VARCHAR(5),
    ADD COLUMN ville       VARCHAR(100);
