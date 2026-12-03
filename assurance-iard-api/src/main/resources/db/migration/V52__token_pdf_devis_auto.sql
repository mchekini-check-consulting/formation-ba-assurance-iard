-- US-30 AC10 : token non devinable pour sécuriser le téléchargement du PDF devis auto (parcours anonyme).
-- Existants : gen_random_uuid() génère une valeur pour chaque ligne déjà en base.
ALTER TABLE devis_auto ADD COLUMN token_pdf UUID DEFAULT gen_random_uuid() NOT NULL;
