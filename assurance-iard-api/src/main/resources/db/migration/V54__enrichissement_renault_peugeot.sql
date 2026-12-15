-- Enrichissement supplémentaire pour déclencher l'affichage en liste déroulante avec recherche.
-- Ajoute 4 modèles à Renault et à Peugeot : chacune passe à 12 modèles distincts (> 8).
-- Aucune ligne existante modifiée. Pas de doublon avec V30 et V53. Contrainte CHECK respectée.

INSERT INTO ref_vehicule (marque, modele, energie, version, annee, valeur_neuve) VALUES
-- ═══════════ RENAULT (+4 modèles) ═══════════
-- Kadjar
('Renault', 'Kadjar', 'ESSENCE', '1.3 TCe 140', 2021, 26900.00),
('Renault', 'Kadjar', 'ESSENCE', '1.3 TCe 160 EDC', 2021, 29900.00),
('Renault', 'Kadjar', 'DIESEL', '1.5 Blue dCi 115', 2021, 28900.00),
-- Koleos
('Renault', 'Koleos', 'ESSENCE', '1.3 TCe 160 EDC', 2022, 34900.00),
('Renault', 'Koleos', 'DIESEL', '2.0 Blue dCi 190 X-Tronic', 2022, 38900.00),
-- Kangoo
('Renault', 'Kangoo', 'ESSENCE', '1.3 TCe 100', 2022, 23900.00),
('Renault', 'Kangoo', 'DIESEL', '1.5 Blue dCi 95', 2022, 25900.00),
('Renault', 'Kangoo', 'ELECTRIQUE', 'E-Tech 120 ch', 2023, 33900.00),
-- Espace
('Renault', 'Espace', 'ESSENCE', '1.2 E-Tech full hybrid 200', 2023, 48900.00),
('Renault', 'Espace', 'ESSENCE', '1.2 E-Tech full hybrid 200 7 places', 2024, 51900.00),

-- ═══════════ PEUGEOT (+4 modèles) ═══════════
-- 207 (ancien, pour varier)
('Peugeot', '207', 'ESSENCE', '1.4 VTi 95', 2012, 8500.00),
('Peugeot', '207', 'DIESEL', '1.6 HDi 92', 2012, 9200.00),
-- Partner (utilitaire léger)
('Peugeot', 'Partner', 'ESSENCE', '1.2 PureTech 110', 2022, 24500.00),
('Peugeot', 'Partner', 'DIESEL', '1.5 BlueHDi 100', 2022, 26500.00),
('Peugeot', 'Partner', 'ELECTRIQUE', 'e-Partner 136 ch', 2023, 34900.00),
-- Expert (fourgon)
('Peugeot', 'Expert', 'DIESEL', '1.5 BlueHDi 120', 2022, 32900.00),
('Peugeot', 'Expert', 'DIESEL', '2.0 BlueHDi 180 EAT8', 2022, 38900.00),
-- Traveller
('Peugeot', 'Traveller', 'DIESEL', '1.5 BlueHDi 120', 2022, 38900.00),
('Peugeot', 'Traveller', 'DIESEL', '2.0 BlueHDi 180 EAT8', 2022, 44900.00),
('Peugeot', 'Traveller', 'ELECTRIQUE', 'e-Traveller 136 ch', 2023, 52900.00);
