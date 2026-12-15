-- Enrichissement du référentiel véhicules pour l'étape 1.1 du parcours auto.
-- Ajoute uniquement des lignes, ne modifie ni ne supprime les lignes existantes de V30.
-- Respecte la contrainte CHECK ck_ref_vehicule_energie : ESSENCE, DIESEL, HYBRIDE, ELECTRIQUE, GPL.
-- « Hybride rechargeable » (PHEV) est enregistré sous HYBRIDE avec « PHEV » dans le libellé de version.
-- Valeur neuve : prix marché approximatif 2022-2024, utilisée par le tarificateur (seul champ qui compte).
-- Aucun doublon avec V30 sur (marque, modèle, énergie, version, année).

INSERT INTO ref_vehicule (marque, modele, energie, version, annee, valeur_neuve) VALUES
-- ═══════════ RENAULT ═══════════
-- Clio (déjà V30 : ESSENCE 1.0 TCe 90/2022, HYBRIDE E-Tech 140/2023)
('Renault', 'Clio', 'ESSENCE', '1.0 SCe 65', 2021, 13500.00),
('Renault', 'Clio', 'ESSENCE', '1.0 TCe 90', 2023, 15200.00),
('Renault', 'Clio', 'ESSENCE', '1.3 TCe 130', 2022, 17800.00),
('Renault', 'Clio', 'DIESEL', '1.5 Blue dCi 100', 2021, 17200.00),
('Renault', 'Clio', 'HYBRIDE', 'E-Tech 145', 2024, 19500.00),
('Renault', 'Clio', 'GPL', '1.0 ECO-G 100', 2023, 15800.00),
-- Captur (déjà V30 : ESSENCE 1.0 TCe 90/2022, HYBRIDE E-Tech 145/2022)
('Renault', 'Captur', 'ESSENCE', '1.0 TCe 90', 2023, 21500.00),
('Renault', 'Captur', 'ESSENCE', '1.3 TCe 140 EDC', 2022, 24900.00),
('Renault', 'Captur', 'ESSENCE', '1.3 TCe 160 EDC', 2023, 26500.00),
('Renault', 'Captur', 'DIESEL', '1.5 Blue dCi 115', 2022, 25900.00),
('Renault', 'Captur', 'HYBRIDE', 'E-Tech 145', 2023, 25500.00),
('Renault', 'Captur', 'HYBRIDE', 'PHEV 160', 2022, 32900.00),
-- Mégane (déjà V30 : ESSENCE 1.3 TCe 140/2021, ELECTRIQUE EV60 220 ch/2023)
('Renault', 'Mégane', 'ESSENCE', '1.3 TCe 140', 2022, 22500.00),
('Renault', 'Mégane', 'ESSENCE', '1.3 TCe 160 EDC', 2022, 25900.00),
('Renault', 'Mégane', 'DIESEL', '1.5 Blue dCi 115', 2022, 24900.00),
('Renault', 'Mégane', 'HYBRIDE', 'E-Tech 145', 2022, 26900.00),
('Renault', 'Mégane', 'ELECTRIQUE', 'EV40 130 ch', 2023, 31990.00),
('Renault', 'Mégane', 'ELECTRIQUE', 'EV60 220 ch', 2024, 37990.00),
-- Zoé (déjà V30 : ELECTRIQUE R110/2021)
('Renault', 'Zoé', 'ELECTRIQUE', 'R135', 2022, 26500.00),
('Renault', 'Zoé', 'ELECTRIQUE', 'Intens R135', 2023, 28500.00),
-- Twingo
('Renault', 'Twingo', 'ESSENCE', '1.0 SCe 65', 2022, 12990.00),
('Renault', 'Twingo', 'ESSENCE', '1.0 SCe 75', 2023, 13990.00),
('Renault', 'Twingo', 'ELECTRIQUE', 'Zen 82 ch', 2022, 23890.00),
('Renault', 'Twingo', 'ELECTRIQUE', 'Intens 82 ch', 2023, 24890.00),
-- Arkana
('Renault', 'Arkana', 'ESSENCE', '1.3 TCe 140 EDC', 2022, 29900.00),
('Renault', 'Arkana', 'ESSENCE', '1.3 TCe 160 EDC', 2023, 32900.00),
('Renault', 'Arkana', 'HYBRIDE', 'E-Tech 145', 2022, 32500.00),
('Renault', 'Arkana', 'HYBRIDE', 'E-Tech 145', 2023, 33500.00),
-- Austral
('Renault', 'Austral', 'ESSENCE', '1.3 TCe mild hybrid 140', 2023, 32500.00),
('Renault', 'Austral', 'ESSENCE', '1.3 TCe mild hybrid 160 EDC', 2023, 36500.00),
('Renault', 'Austral', 'HYBRIDE', 'E-Tech 200', 2023, 42900.00),
('Renault', 'Austral', 'HYBRIDE', 'E-Tech 200', 2024, 44900.00),
-- Scénic E-Tech
('Renault', 'Scénic', 'ELECTRIQUE', 'EV60 170 ch', 2024, 41900.00),
('Renault', 'Scénic', 'ELECTRIQUE', 'EV87 220 ch', 2024, 46900.00),

-- ═══════════ PEUGEOT ═══════════
-- 208 (déjà V30 : ESSENCE 1.2 PureTech 100/2022, ELECTRIQUE e-208 136 ch/2022)
('Peugeot', '208', 'ESSENCE', '1.2 PureTech 75', 2022, 15500.00),
('Peugeot', '208', 'ESSENCE', '1.2 PureTech 100', 2023, 17900.00),
('Peugeot', '208', 'DIESEL', '1.5 BlueHDi 100', 2021, 18500.00),
('Peugeot', '208', 'ELECTRIQUE', 'e-208 136 ch', 2023, 27500.00),
('Peugeot', '208', 'ELECTRIQUE', 'e-208 156 ch', 2024, 29900.00),
-- 2008
('Peugeot', '2008', 'ESSENCE', '1.2 PureTech 100', 2022, 21500.00),
('Peugeot', '2008', 'ESSENCE', '1.2 PureTech 130 EAT8', 2023, 25500.00),
('Peugeot', '2008', 'DIESEL', '1.5 BlueHDi 110', 2022, 23500.00),
('Peugeot', '2008', 'ELECTRIQUE', 'e-2008 136 ch', 2023, 33900.00),
-- 308 (déjà V30 : ESSENCE 1.2 PureTech 130/2021, DIESEL 1.5 BlueHDi 130/2021)
('Peugeot', '308', 'ESSENCE', '1.2 PureTech 110', 2022, 24500.00),
('Peugeot', '308', 'ESSENCE', '1.2 PureTech 130 EAT8', 2023, 27900.00),
('Peugeot', '308', 'DIESEL', '1.5 BlueHDi 130', 2022, 26500.00),
('Peugeot', '308', 'HYBRIDE', 'PHEV 180', 2022, 37900.00),
('Peugeot', '308', 'HYBRIDE', 'PHEV 225', 2023, 41900.00),
-- 3008 (déjà V30 : ESSENCE 1.2 PureTech 130/2022, HYBRIDE PHEV 300/2022)
('Peugeot', '3008', 'ESSENCE', '1.2 PureTech 130', 2023, 30500.00),
('Peugeot', '3008', 'DIESEL', '1.5 BlueHDi 130 EAT8', 2022, 32900.00),
('Peugeot', '3008', 'HYBRIDE', 'PHEV 225', 2023, 44900.00),
-- 408
('Peugeot', '408', 'ESSENCE', '1.2 PureTech 130 EAT8', 2023, 31900.00),
('Peugeot', '408', 'HYBRIDE', 'PHEV 180', 2023, 42900.00),
('Peugeot', '408', 'HYBRIDE', 'PHEV 225', 2024, 46900.00),
-- 5008
('Peugeot', '5008', 'ESSENCE', '1.2 PureTech 130 EAT8', 2022, 36500.00),
('Peugeot', '5008', 'DIESEL', '1.5 BlueHDi 130 EAT8', 2022, 38900.00),
('Peugeot', '5008', 'HYBRIDE', 'PHEV 225', 2023, 48900.00),
-- 508
('Peugeot', '508', 'ESSENCE', '1.6 PureTech 180', 2022, 39900.00),
('Peugeot', '508', 'DIESEL', '1.5 BlueHDi 130', 2022, 38500.00),
('Peugeot', '508', 'HYBRIDE', 'PHEV 225', 2023, 47900.00),
-- Rifter
('Peugeot', 'Rifter', 'ESSENCE', '1.2 PureTech 110', 2022, 24900.00),
('Peugeot', 'Rifter', 'DIESEL', '1.5 BlueHDi 100', 2022, 26500.00),

-- ═══════════ CITROËN ═══════════
-- C3 (déjà V30 : ESSENCE 1.2 PureTech 83/2022, DIESEL 1.5 BlueHDi 100/2020)
('Citroën', 'C3', 'ESSENCE', '1.2 PureTech 100', 2022, 15900.00),
('Citroën', 'C3', 'DIESEL', '1.5 BlueHDi 100', 2022, 17500.00),
('Citroën', 'C3', 'HYBRIDE', 'Hybrid 100', 2024, 17900.00),
-- C3 Aircross
('Citroën', 'C3 Aircross', 'ESSENCE', '1.2 PureTech 110', 2022, 20900.00),
('Citroën', 'C3 Aircross', 'ESSENCE', '1.2 PureTech 130 EAT8', 2023, 24900.00),
('Citroën', 'C3 Aircross', 'DIESEL', '1.5 BlueHDi 110', 2022, 23500.00),
-- C4 (déjà V30 : ESSENCE 1.2 PureTech 130/2022, ELECTRIQUE ë-C4 136 ch/2022)
('Citroën', 'C4', 'ESSENCE', '1.2 PureTech 110', 2022, 22500.00),
('Citroën', 'C4', 'ESSENCE', '1.2 PureTech 155 EAT8', 2023, 27900.00),
('Citroën', 'C4', 'DIESEL', '1.5 BlueHDi 130', 2022, 26500.00),
('Citroën', 'C4', 'ELECTRIQUE', 'ë-C4 136 ch', 2023, 34800.00),
('Citroën', 'C4', 'ELECTRIQUE', 'ë-C4 156 ch', 2024, 37800.00),
-- C4 X
('Citroën', 'C4 X', 'ESSENCE', '1.2 PureTech 130 EAT8', 2023, 28900.00),
('Citroën', 'C4 X', 'ELECTRIQUE', 'ë-C4 X 136 ch', 2023, 35500.00),
-- C5 Aircross
('Citroën', 'C5 Aircross', 'ESSENCE', '1.2 PureTech 130', 2022, 29900.00),
('Citroën', 'C5 Aircross', 'ESSENCE', '1.6 PureTech 180 EAT8', 2023, 35900.00),
('Citroën', 'C5 Aircross', 'HYBRIDE', 'PHEV 180', 2022, 39900.00),
('Citroën', 'C5 Aircross', 'HYBRIDE', 'PHEV 225', 2022, 41900.00),
-- C5 X
('Citroën', 'C5 X', 'ESSENCE', '1.2 PureTech 130 EAT8', 2023, 33500.00),
('Citroën', 'C5 X', 'HYBRIDE', 'PHEV 225', 2023, 44500.00),
-- Berlingo
('Citroën', 'Berlingo', 'ESSENCE', '1.2 PureTech 110', 2022, 23900.00),
('Citroën', 'Berlingo', 'DIESEL', '1.5 BlueHDi 100', 2022, 25500.00),
('Citroën', 'Berlingo', 'ELECTRIQUE', 'ë-Berlingo 136 ch', 2023, 33900.00),
-- Jumpy
('Citroën', 'Jumpy', 'DIESEL', '1.5 BlueHDi 120', 2022, 30900.00),
('Citroën', 'Jumpy', 'DIESEL', '2.0 BlueHDi 180', 2022, 38500.00),

-- ═══════════ TOYOTA ═══════════
-- Aygo X
('Toyota', 'Aygo X', 'ESSENCE', '1.0 VVT-i 72 ch', 2022, 15900.00),
('Toyota', 'Aygo X', 'ESSENCE', '1.0 VVT-i 72 ch', 2023, 16500.00),
-- Yaris (déjà V30 : ESSENCE 1.0 VVT-i 72 ch/2021, HYBRIDE 1.5 Hybride 116 ch/2022)
('Toyota', 'Yaris', 'ESSENCE', '1.5 VVT-i 125 ch', 2022, 17900.00),
('Toyota', 'Yaris', 'HYBRIDE', '1.5 Hybride 116 ch', 2023, 21900.00),
-- Yaris Cross
('Toyota', 'Yaris Cross', 'ESSENCE', '1.5 VVT-i 125 ch', 2022, 20500.00),
('Toyota', 'Yaris Cross', 'HYBRIDE', '1.5 Hybride 116 ch', 2022, 25500.00),
('Toyota', 'Yaris Cross', 'HYBRIDE', '1.5 Hybride 130 ch AWD', 2023, 28900.00),
-- Corolla (déjà V30 : HYBRIDE 1.8 Hybride 122 ch/2022)
('Toyota', 'Corolla', 'ESSENCE', '1.2 Turbo 116 ch', 2021, 22500.00),
('Toyota', 'Corolla', 'HYBRIDE', '1.8 Hybride 140 ch', 2023, 29500.00),
('Toyota', 'Corolla', 'HYBRIDE', '2.0 Hybride 196 ch', 2022, 32500.00),
('Toyota', 'Corolla', 'HYBRIDE', '2.0 Hybride 196 ch', 2023, 33500.00),
-- Corolla Cross
('Toyota', 'Corolla Cross', 'HYBRIDE', '1.8 Hybride 140 ch', 2023, 30900.00),
('Toyota', 'Corolla Cross', 'HYBRIDE', '2.0 Hybride 197 ch', 2023, 35900.00),
-- C-HR
('Toyota', 'C-HR', 'HYBRIDE', '1.8 Hybride 140 ch', 2023, 32900.00),
('Toyota', 'C-HR', 'HYBRIDE', '2.0 Hybride 196 ch', 2023, 37500.00),
('Toyota', 'C-HR', 'HYBRIDE', '2.0 PHEV 223 ch', 2024, 42900.00),
-- RAV4 (déjà V30 : HYBRIDE 2.5 Hybride 218 ch/2022)
('Toyota', 'RAV4', 'HYBRIDE', '2.5 Hybride 218 ch', 2023, 40500.00),
('Toyota', 'RAV4', 'HYBRIDE', '2.5 Hybride 222 ch AWD', 2023, 43900.00),
('Toyota', 'RAV4', 'HYBRIDE', '2.5 PHEV 306 ch AWD', 2023, 54900.00),
-- Highlander
('Toyota', 'Highlander', 'HYBRIDE', '2.5 Hybride 248 ch', 2022, 52900.00),
('Toyota', 'Highlander', 'HYBRIDE', '2.5 Hybride 248 ch', 2023, 54500.00),

-- ═══════════ VOLKSWAGEN ═══════════
-- Polo (déjà V30 : ESSENCE 1.0 TSI 95/2022)
('Volkswagen', 'Polo', 'ESSENCE', '1.0 MPI 80', 2022, 16900.00),
('Volkswagen', 'Polo', 'ESSENCE', '1.0 TSI 110 DSG', 2023, 21900.00),
('Volkswagen', 'Polo', 'DIESEL', '1.6 TDI 95', 2021, 19500.00),
-- Golf (déjà V30 : ESSENCE 1.0 TSI 110/2022, DIESEL 2.0 TDI 150/2022)
('Volkswagen', 'Golf', 'ESSENCE', '1.0 eTSI 110 DSG', 2022, 25900.00),
('Volkswagen', 'Golf', 'ESSENCE', '1.5 eTSI 150 DSG', 2023, 29900.00),
('Volkswagen', 'Golf', 'DIESEL', '2.0 TDI 115', 2022, 25900.00),
('Volkswagen', 'Golf', 'HYBRIDE', 'eHybrid 204', 2022, 36500.00),
('Volkswagen', 'Golf', 'HYBRIDE', 'GTE 245', 2023, 43500.00),
-- T-Cross
('Volkswagen', 'T-Cross', 'ESSENCE', '1.0 TSI 95', 2022, 22900.00),
('Volkswagen', 'T-Cross', 'ESSENCE', '1.0 TSI 115', 2023, 24500.00),
('Volkswagen', 'T-Cross', 'DIESEL', '1.6 TDI 95', 2022, 26500.00),
-- T-Roc
('Volkswagen', 'T-Roc', 'ESSENCE', '1.0 TSI 110', 2022, 27900.00),
('Volkswagen', 'T-Roc', 'ESSENCE', '1.5 TSI 150 DSG', 2023, 31900.00),
('Volkswagen', 'T-Roc', 'DIESEL', '2.0 TDI 150 DSG', 2022, 32900.00),
-- Tiguan (déjà V30 : ESSENCE 1.5 TSI 150/2022)
('Volkswagen', 'Tiguan', 'ESSENCE', '2.0 TSI 190 DSG', 2022, 42500.00),
('Volkswagen', 'Tiguan', 'DIESEL', '2.0 TDI 150', 2022, 36900.00),
('Volkswagen', 'Tiguan', 'HYBRIDE', 'eHybrid 245', 2023, 48900.00),
-- Passat
('Volkswagen', 'Passat', 'ESSENCE', '1.5 eTSI 150 DSG', 2022, 36900.00),
('Volkswagen', 'Passat', 'DIESEL', '2.0 TDI 150 DSG', 2022, 37900.00),
('Volkswagen', 'Passat', 'HYBRIDE', 'GTE 218', 2022, 45500.00),
-- ID.3
('Volkswagen', 'ID.3', 'ELECTRIQUE', 'Pure 150 ch', 2022, 37900.00),
('Volkswagen', 'ID.3', 'ELECTRIQUE', 'Pro 204 ch', 2023, 41900.00),
-- ID.4
('Volkswagen', 'ID.4', 'ELECTRIQUE', 'Pure 170 ch', 2023, 43900.00),
('Volkswagen', 'ID.4', 'ELECTRIQUE', 'Pro 204 ch', 2023, 46900.00),

-- ═══════════ DACIA ═══════════
-- Sandero (déjà V30 : ESSENCE 1.0 TCe 90/2022, GPL 1.0 TCe 100 ECO-G/2022)
('Dacia', 'Sandero', 'ESSENCE', '1.0 SCe 65', 2021, 10990.00),
('Dacia', 'Sandero', 'ESSENCE', '1.0 TCe 90', 2023, 12190.00),
('Dacia', 'Sandero', 'GPL', '1.0 ECO-G 100', 2023, 14590.00),
-- Sandero Stepway
('Dacia', 'Sandero Stepway', 'ESSENCE', '1.0 TCe 90', 2022, 13490.00),
('Dacia', 'Sandero Stepway', 'GPL', '1.0 ECO-G 100', 2022, 15290.00),
-- Duster (déjà V30 : ESSENCE 1.3 TCe 150/2022, GPL 1.0 TCe 100 ECO-G/2022)
('Dacia', 'Duster', 'ESSENCE', '1.0 TCe 100', 2022, 17490.00),
('Dacia', 'Duster', 'ESSENCE', '1.3 TCe 150 4x4', 2023, 23990.00),
('Dacia', 'Duster', 'DIESEL', '1.5 Blue dCi 115 4x4', 2022, 22990.00),
('Dacia', 'Duster', 'HYBRIDE', 'Hybrid 140', 2024, 24990.00),
-- Logan (déjà V30 : ESSENCE 1.0 SCe 65/2022)
('Dacia', 'Logan', 'ESSENCE', '1.0 TCe 90', 2022, 12490.00),
('Dacia', 'Logan', 'GPL', '1.0 ECO-G 100', 2022, 13890.00),
-- Jogger
('Dacia', 'Jogger', 'ESSENCE', '1.0 TCe 110', 2022, 17490.00),
('Dacia', 'Jogger', 'ESSENCE', '1.0 TCe 110 7 places', 2023, 18990.00),
('Dacia', 'Jogger', 'GPL', '1.0 ECO-G 100 7 places', 2022, 18790.00),
('Dacia', 'Jogger', 'HYBRIDE', 'Hybrid 140', 2023, 22490.00),
-- Spring
('Dacia', 'Spring', 'ELECTRIQUE', '45 ch', 2022, 16990.00),
('Dacia', 'Spring', 'ELECTRIQUE', '65 ch', 2023, 18990.00),
-- Lodgy
('Dacia', 'Lodgy', 'ESSENCE', '1.3 TCe 130 7 places', 2021, 16490.00),

-- ═══════════ FORD ═══════════
-- Fiesta
('Ford', 'Fiesta', 'ESSENCE', '1.0 EcoBoost 100', 2022, 18900.00),
('Ford', 'Fiesta', 'ESSENCE', '1.0 EcoBoost mHEV 125', 2022, 21900.00),
-- Puma (déjà V30 : ESSENCE 1.0 EcoBoost 125/2022, HYBRIDE 1.0 EcoBoost mHEV 155/2022)
('Ford', 'Puma', 'ESSENCE', '1.0 EcoBoost 125', 2023, 25900.00),
('Ford', 'Puma', 'ESSENCE', '1.0 EcoBoost mHEV 125', 2022, 26900.00),
('Ford', 'Puma', 'HYBRIDE', '1.0 EcoBoost mHEV 155', 2023, 29100.00),
-- Focus (déjà V30 : ESSENCE 1.0 EcoBoost 125/2022)
('Ford', 'Focus', 'ESSENCE', '1.0 EcoBoost mHEV 125', 2023, 25500.00),
('Ford', 'Focus', 'ESSENCE', '1.0 EcoBoost mHEV 155', 2023, 27900.00),
('Ford', 'Focus', 'DIESEL', '1.5 EcoBlue 120', 2022, 26900.00),
-- Kuga (déjà V30 : HYBRIDE PHEV 225/2022)
('Ford', 'Kuga', 'ESSENCE', '1.5 EcoBoost 150', 2022, 32900.00),
('Ford', 'Kuga', 'DIESEL', '2.0 EcoBlue 150', 2022, 34900.00),
('Ford', 'Kuga', 'HYBRIDE', '2.5 Duratec 190', 2023, 36900.00),
('Ford', 'Kuga', 'HYBRIDE', 'PHEV 225', 2023, 41900.00),
-- Mustang Mach-E
('Ford', 'Mustang Mach-E', 'ELECTRIQUE', 'Standard Range 269 ch', 2022, 48900.00),
('Ford', 'Mustang Mach-E', 'ELECTRIQUE', 'Extended Range 294 ch', 2023, 55900.00),
-- Transit Custom
('Ford', 'Transit Custom', 'DIESEL', '2.0 EcoBlue 136', 2022, 36900.00),
-- Tourneo Connect
('Ford', 'Tourneo Connect', 'ESSENCE', '1.5 EcoBoost 114', 2023, 29900.00),
('Ford', 'Tourneo Connect', 'DIESEL', '2.0 EcoBlue 122', 2023, 31900.00),
-- EcoSport
('Ford', 'EcoSport', 'ESSENCE', '1.0 EcoBoost 125', 2021, 22900.00),

-- ═══════════ AUDI (autre marque) ═══════════
('Audi', 'A1', 'ESSENCE', '25 TFSI 95', 2022, 25900.00),
('Audi', 'A1', 'ESSENCE', '30 TFSI 110', 2023, 28900.00),
('Audi', 'A3', 'ESSENCE', '30 TFSI 110', 2022, 29900.00),
('Audi', 'A3', 'ESSENCE', '35 TFSI 150 DSG', 2023, 34900.00),
('Audi', 'A3', 'DIESEL', '35 TDI 150 DSG', 2022, 36900.00),
('Audi', 'A3', 'HYBRIDE', '40 TFSIe 204', 2022, 41900.00),
('Audi', 'A4', 'ESSENCE', '35 TFSI 150', 2022, 41900.00),
('Audi', 'A4', 'DIESEL', '35 TDI 150', 2022, 42900.00),
('Audi', 'A4', 'DIESEL', '40 TDI 204 quattro', 2023, 48900.00),
('Audi', 'Q3', 'ESSENCE', '35 TFSI 150', 2022, 38900.00),
('Audi', 'Q3', 'ESSENCE', '40 TFSI 190 quattro', 2023, 44900.00),
('Audi', 'Q3', 'DIESEL', '35 TDI 150', 2022, 41900.00),
('Audi', 'Q3', 'HYBRIDE', '45 TFSIe 245', 2023, 49900.00),
('Audi', 'Q5', 'ESSENCE', '40 TFSI 204 quattro', 2022, 52900.00),
('Audi', 'Q5', 'DIESEL', '40 TDI 204 quattro', 2022, 54900.00),
('Audi', 'Q5', 'HYBRIDE', '55 TFSIe 367', 2023, 68900.00),

-- ═══════════ BMW (autre marque) ═══════════
('BMW', 'Série 1', 'ESSENCE', '118i 136', 2022, 32900.00),
('BMW', 'Série 1', 'ESSENCE', '120i 178', 2023, 37900.00),
('BMW', 'Série 1', 'DIESEL', '118d 150', 2022, 35900.00),
('BMW', 'Série 2', 'ESSENCE', '218i Active Tourer 136', 2022, 35900.00),
('BMW', 'Série 2', 'ESSENCE', '220i Active Tourer 170', 2023, 39900.00),
('BMW', 'Série 2', 'HYBRIDE', '225e xDrive Active Tourer 245', 2023, 46900.00),
('BMW', 'Série 3', 'ESSENCE', '320i 184', 2022, 44900.00),
('BMW', 'Série 3', 'DIESEL', '320d 190', 2023, 48900.00),
('BMW', 'Série 3', 'HYBRIDE', '330e 292', 2022, 52900.00),
('BMW', 'X1', 'ESSENCE', 'sDrive18i 136', 2022, 37900.00),
('BMW', 'X1', 'ESSENCE', 'sDrive20i 170', 2023, 42900.00),
('BMW', 'X1', 'HYBRIDE', 'xDrive25e 245', 2023, 51900.00),
('BMW', 'X3', 'ESSENCE', 'xDrive20i 184', 2022, 55900.00),
('BMW', 'X3', 'DIESEL', 'xDrive20d 190', 2022, 57900.00),
('BMW', 'X3', 'HYBRIDE', 'xDrive30e 292', 2023, 64900.00),

-- ═══════════ FIAT (autre marque) ═══════════
('Fiat', '500', 'ESSENCE', '1.0 Hybrid 70', 2022, 15900.00),
('Fiat', '500', 'ESSENCE', '1.0 Hybrid 70', 2023, 16900.00),
('Fiat', '500e', 'ELECTRIQUE', '95 ch', 2022, 25900.00),
('Fiat', '500e', 'ELECTRIQUE', '118 ch', 2023, 29900.00),
('Fiat', 'Panda', 'ESSENCE', '1.0 Hybrid 70', 2022, 13990.00),
('Fiat', 'Panda', 'ESSENCE', '1.2 Firefly 69 ch', 2021, 12990.00),
('Fiat', 'Tipo', 'ESSENCE', '1.0 Firefly 100', 2022, 19900.00),
('Fiat', 'Tipo', 'ESSENCE', '1.5 Hybrid 130 DCT', 2023, 23900.00),
('Fiat', '500X', 'ESSENCE', '1.5 Hybrid 130 DCT', 2022, 23500.00),
('Fiat', '500X', 'ESSENCE', '1.5 Hybrid 130 DCT', 2023, 24900.00),

-- ═══════════ HYUNDAI (autre marque) ═══════════
('Hyundai', 'i10', 'ESSENCE', '1.0 67 ch', 2022, 14900.00),
('Hyundai', 'i10', 'ESSENCE', '1.0 67 ch', 2023, 15500.00),
('Hyundai', 'i20', 'ESSENCE', '1.0 T-GDi 100', 2022, 17900.00),
('Hyundai', 'i20', 'ESSENCE', '1.0 T-GDi 120 DCT', 2023, 20900.00),
('Hyundai', 'i30', 'ESSENCE', '1.5 T-GDi 48V 160 DCT', 2022, 25900.00),
('Hyundai', 'i30', 'DIESEL', '1.6 CRDi 48V 136 DCT', 2022, 26900.00),
('Hyundai', 'i30', 'HYBRIDE', '1.6 GDi 141 DCT', 2023, 29900.00),
('Hyundai', 'Tucson', 'ESSENCE', '1.6 T-GDi 150', 2022, 30900.00),
('Hyundai', 'Tucson', 'HYBRIDE', '1.6 T-GDi 230', 2023, 35900.00),
('Hyundai', 'Tucson', 'HYBRIDE', 'PHEV 265', 2023, 42900.00),
('Hyundai', 'Kona', 'ESSENCE', '1.0 T-GDi 120', 2022, 25900.00),
('Hyundai', 'Kona', 'HYBRIDE', '1.6 GDi 141 DCT', 2023, 29900.00),
('Hyundai', 'Kona', 'ELECTRIQUE', 'Kona Electric 136 ch', 2023, 37900.00),
('Hyundai', 'Kona', 'ELECTRIQUE', 'Kona Electric 204 ch', 2023, 42900.00),

-- ═══════════ KIA (autre marque) ═══════════
('Kia', 'Picanto', 'ESSENCE', '1.0 67 ch', 2022, 13900.00),
('Kia', 'Picanto', 'ESSENCE', '1.2 84 ch', 2023, 15500.00),
('Kia', 'Rio', 'ESSENCE', '1.0 T-GDi 100', 2022, 17900.00),
('Kia', 'Ceed', 'ESSENCE', '1.5 T-GDi 160', 2022, 23900.00),
('Kia', 'Ceed', 'DIESEL', '1.6 CRDi 115', 2022, 25900.00),
('Kia', 'Sportage', 'ESSENCE', '1.6 T-GDi 150', 2022, 30900.00),
('Kia', 'Sportage', 'HYBRIDE', '1.6 T-GDi 230', 2023, 36900.00),
('Kia', 'Sportage', 'HYBRIDE', 'PHEV 265', 2023, 42900.00),
('Kia', 'Niro', 'HYBRIDE', '1.6 GDi HEV 141', 2022, 29900.00),
('Kia', 'Niro', 'HYBRIDE', 'PHEV 183', 2023, 37900.00),
('Kia', 'Niro', 'ELECTRIQUE', '204 ch', 2023, 42900.00),

-- ═══════════ MERCEDES-BENZ (autre marque) ═══════════
('Mercedes-Benz', 'Classe A', 'ESSENCE', 'A180 136', 2022, 36900.00),
('Mercedes-Benz', 'Classe A', 'ESSENCE', 'A200 163', 2023, 39900.00),
('Mercedes-Benz', 'Classe A', 'DIESEL', 'A180d 116', 2022, 38900.00),
('Mercedes-Benz', 'Classe A', 'HYBRIDE', 'A250e 218', 2023, 45900.00),
('Mercedes-Benz', 'Classe B', 'ESSENCE', 'B200 163', 2022, 39900.00),
('Mercedes-Benz', 'Classe B', 'HYBRIDE', 'B250e 218', 2023, 47900.00),
('Mercedes-Benz', 'Classe C', 'ESSENCE', 'C200 204', 2022, 52900.00),
('Mercedes-Benz', 'Classe C', 'DIESEL', 'C220d 200', 2022, 54900.00),
('Mercedes-Benz', 'Classe C', 'HYBRIDE', 'C300e 313', 2023, 62900.00),
('Mercedes-Benz', 'GLA', 'ESSENCE', 'GLA 200 163', 2022, 42900.00),
('Mercedes-Benz', 'GLA', 'DIESEL', 'GLA 220d 190', 2022, 45900.00),
('Mercedes-Benz', 'GLA', 'HYBRIDE', 'GLA 250e 218', 2023, 49900.00),
('Mercedes-Benz', 'GLC', 'ESSENCE', 'GLC 300 258', 2022, 68900.00),
('Mercedes-Benz', 'GLC', 'DIESEL', 'GLC 220d 197', 2022, 66900.00),
('Mercedes-Benz', 'GLC', 'HYBRIDE', 'GLC 300e 313', 2023, 76900.00),

-- ═══════════ NISSAN (autre marque) ═══════════
('Nissan', 'Micra', 'ESSENCE', '1.0 IG-T 100', 2022, 17900.00),
('Nissan', 'Juke', 'ESSENCE', '1.0 DIG-T 114', 2022, 23900.00),
('Nissan', 'Juke', 'ESSENCE', '1.0 DIG-T 114 DCT', 2023, 26500.00),
('Nissan', 'Juke', 'HYBRIDE', '143 ch', 2023, 29900.00),
('Nissan', 'Qashqai', 'ESSENCE', '1.3 DIG-T 158 Xtronic', 2022, 30900.00),
('Nissan', 'Qashqai', 'ESSENCE', '1.3 DIG-T 158 Mild Hybrid', 2023, 32900.00),
('Nissan', 'Qashqai', 'HYBRIDE', 'e-Power 190', 2023, 38900.00),
('Nissan', 'X-Trail', 'ESSENCE', '1.5 VC-T 163 Mild Hybrid', 2023, 38900.00),
('Nissan', 'X-Trail', 'HYBRIDE', 'e-Power 204', 2023, 44900.00),
('Nissan', 'X-Trail', 'HYBRIDE', 'e-4ORCE 213 AWD', 2023, 49900.00),
('Nissan', 'Leaf', 'ELECTRIQUE', '40 kWh 150 ch', 2022, 32900.00),
('Nissan', 'Leaf', 'ELECTRIQUE', '62 kWh 217 ch', 2023, 38900.00),

-- ═══════════ OPEL (autre marque) ═══════════
('Opel', 'Corsa', 'ESSENCE', '1.2 75 ch', 2022, 16900.00),
('Opel', 'Corsa', 'ESSENCE', '1.2 Turbo 100', 2023, 19900.00),
('Opel', 'Corsa', 'ELECTRIQUE', 'Corsa-e 136 ch', 2022, 27900.00),
('Opel', 'Astra', 'ESSENCE', '1.2 Turbo 130', 2022, 25900.00),
('Opel', 'Astra', 'ESSENCE', '1.2 Turbo 130 AT8', 2023, 28900.00),
('Opel', 'Astra', 'HYBRIDE', 'PHEV 180', 2022, 35900.00),
('Opel', 'Mokka', 'ESSENCE', '1.2 Turbo 100', 2022, 23900.00),
('Opel', 'Mokka', 'ESSENCE', '1.2 Turbo 130 AT8', 2023, 26900.00),
('Opel', 'Mokka', 'ELECTRIQUE', 'Mokka-e 136 ch', 2022, 33900.00),
('Opel', 'Crossland', 'ESSENCE', '1.2 Turbo 110', 2022, 22900.00),
('Opel', 'Crossland', 'DIESEL', '1.5 Diesel 110', 2022, 24900.00),
('Opel', 'Grandland', 'ESSENCE', '1.2 Turbo 130 AT8', 2022, 28900.00),
('Opel', 'Grandland', 'HYBRIDE', 'PHEV 225', 2023, 42900.00),

-- ═══════════ SEAT (autre marque) ═══════════
('Seat', 'Ibiza', 'ESSENCE', '1.0 MPI 80', 2022, 17900.00),
('Seat', 'Ibiza', 'ESSENCE', '1.0 TSI 110 DSG', 2023, 20900.00),
('Seat', 'Arona', 'ESSENCE', '1.0 TSI 95', 2022, 20900.00),
('Seat', 'Arona', 'ESSENCE', '1.0 TSI 110 DSG', 2023, 23900.00),
('Seat', 'Leon', 'ESSENCE', '1.0 eTSI 110 DSG', 2022, 25900.00),
('Seat', 'Leon', 'ESSENCE', '1.5 eTSI 150 DSG', 2023, 29900.00),
('Seat', 'Leon', 'HYBRIDE', 'eHybrid 204', 2023, 36900.00),
('Seat', 'Ateca', 'ESSENCE', '1.5 TSI 150 DSG', 2022, 29900.00),
('Seat', 'Ateca', 'DIESEL', '2.0 TDI 150 DSG', 2022, 32900.00),
('Seat', 'Tarraco', 'ESSENCE', '1.5 TSI 150 DSG', 2022, 34900.00),
('Seat', 'Tarraco', 'HYBRIDE', 'eHybrid 245', 2023, 44900.00),

-- ═══════════ ŠKODA (autre marque) ═══════════
('Škoda', 'Fabia', 'ESSENCE', '1.0 MPI 80', 2022, 17500.00),
('Škoda', 'Fabia', 'ESSENCE', '1.0 TSI 110 DSG', 2023, 20900.00),
('Škoda', 'Scala', 'ESSENCE', '1.0 TSI 110', 2022, 22500.00),
('Škoda', 'Scala', 'ESSENCE', '1.5 TSI 150 DSG', 2023, 27900.00),
('Škoda', 'Octavia', 'ESSENCE', '1.5 TSI 150 DSG', 2022, 27900.00),
('Škoda', 'Octavia', 'DIESEL', '2.0 TDI 150 DSG', 2022, 29900.00),
('Škoda', 'Octavia', 'HYBRIDE', 'iV 204', 2023, 36900.00),
('Škoda', 'Kamiq', 'ESSENCE', '1.0 TSI 110', 2022, 23900.00),
('Škoda', 'Kamiq', 'ESSENCE', '1.5 TSI 150 DSG', 2023, 27900.00),
('Škoda', 'Karoq', 'ESSENCE', '1.5 TSI 150 DSG', 2022, 29900.00),
('Škoda', 'Karoq', 'DIESEL', '2.0 TDI 150 DSG', 2022, 32900.00),

-- ═══════════ TESLA (autre marque) ═══════════
('Tesla', 'Model 3', 'ELECTRIQUE', 'Standard Range 283 ch', 2022, 43990.00),
('Tesla', 'Model 3', 'ELECTRIQUE', 'Long Range 498 ch', 2023, 50990.00),
('Tesla', 'Model 3', 'ELECTRIQUE', 'Performance 513 ch', 2023, 59990.00),
('Tesla', 'Model Y', 'ELECTRIQUE', 'Standard Range 300 ch', 2022, 46990.00),
('Tesla', 'Model Y', 'ELECTRIQUE', 'Long Range 514 ch', 2023, 53990.00),
('Tesla', 'Model Y', 'ELECTRIQUE', 'Performance 534 ch', 2023, 62990.00),
('Tesla', 'Model S', 'ELECTRIQUE', 'Dual Motor 670 ch', 2022, 104990.00),
('Tesla', 'Model S', 'ELECTRIQUE', 'Plaid 1020 ch', 2023, 134990.00),
('Tesla', 'Model X', 'ELECTRIQUE', 'Dual Motor 670 ch', 2022, 114990.00),
('Tesla', 'Model X', 'ELECTRIQUE', 'Plaid 1020 ch', 2023, 144990.00);
