-- US-33 correctif : valide la contrainte sur toutes les lignes existantes.
-- Prérequis : scripts/reparer-contrats-auto.sql doit avoir tourné sur l'environnement cible.
ALTER TABLE contrat VALIDATE CONSTRAINT chk_contrat_auto_complet;
