# IA-250 / US-69 — Justificatifs auto (permis, carte grise, relevé d'information)

## Décisions prises

### Pièces attendues
- **Permis de conduire**, **carte grise**, **relevé d'information** (3 catégories).
- **Pas de RIB** : l'IBAN est déjà recueilli en US-31 (mandat SEPA). Question PO ouverte
  (voir section Questions PO) pour confirmer si la décision est définitive.
- Catalogue configurable dans `application.yaml` sous `assurance.pieces.auto` : ajouter ou
  retirer une pièce sans toucher au code.

### RG5 — Relevé d'information conditionnel
- Le relevé d'information (`releve_info`) n'est demandé que si
  `conducteur.annees_assurance > 0` (null ou 0 → 2 pièces seulement).
- Cette règle est appliquée de façon cohérente dans les 3 endroits qui produisent la liste :
  - `SignatureAutoService.justificatifsAuto()` → `ContratAutoResponse.justificatifsAttendus`
  - `SignatureAutoService.postSignature()` → email de confirmation
  - `PiecesManquantes.pourAuto()` → batch de relances

### Backfill `date_depart_relances`
- Au déploiement (migration V51), `date_depart_relances` est remplie à **NOW()** (date de
  mise en ligne d'US-69) et **uniquement** pour les contrats `ACTIF_JUSTIFICATIFS_ATTENDUS`.
- Raison : utiliser la date de signature (`signe_le`) aurait déclenché J+3/J+10/J+20/J+30
  en rafale pour des contrats signés plusieurs semaines avant le déploiement.
- Les contrats `EN_ATTENTE_EFFET` **ne sont pas touchés** par ce backfill (question PO
  ouverte).
- Pour les nouveaux contrats : `date_depart_relances = horloge.instant()` est positionné à
  la signature dans `SignatureAutoService.signer()`.

### Pas d'email de bienvenue au passage ACTIF
- La transition `ACTIF_JUSTIFICATIFS_ATTENDUS → ACTIF` (AC4, déclenchée par le dépôt de la
  dernière pièce) n'envoie pas d'email de bienvenue. Décision confirmée par le BA : pas dans
  le périmètre US-69.

### FK `contrat_id` : ON DELETE CASCADE
- La FK `contrat_id` de la table `justificatif` est définie `ON DELETE CASCADE`.
- Aligné avec le comportement existant de la FK `dossier_id` (V5, déjà ON DELETE CASCADE).
- Conséquence : supprimer un contrat efface aussi ses justificatifs (pièces de preuve).
  Question PO ouverte pour confirmer le comportement souhaité.

---

## Fichiers modifiés

### Backend — schema / entité
| Fichier | Changement |
|---|---|
| `src/main/resources/db/migration/V51__justificatifs_auto.sql` | CRÉÉ — `categorie` VARCHAR(20), `dossier_id` nullable, `contrat_id` FK CASCADE, contrainte CHECK XOR, 2 index partiels uniques, backfill |
| `model/Justificatif.java` | `dossier` optional=true, `contrat` @ManyToOne optional=true, `categorie` length=20 |
| `repository/JustificatifRepository.java` | `findByContrat`, `findByContratAndCategorie`, `findByContratCompteOrderByIdDesc`, `proprietaires()` COALESCE habitation+auto |

### Backend — données contrat
| Fichier | Changement |
|---|---|
| `dto/DonneesContrat.java` | `Conducteur` record : 3e champ `anneesAssurance` (Integer) |
| `repository/DonneesContratRepository.java` | SELECT `cd.annees_assurance`, passage au constructeur Conducteur |

### Backend — catalogue pièces
| Fichier | Changement |
|---|---|
| `config/PiecesProperties.java` | CRÉÉ — `@ConfigurationProperties("assurance.pieces")`, constante `RELEVE_INFO` |
| `config/SecuriteConfig.java` | Ajout de `PiecesProperties.class` dans `@EnableConfigurationProperties` |
| `src/main/resources/application.yaml` | Section `assurance.pieces.auto` (3 pièces) |

### Backend — signature
| Fichier | Changement |
|---|---|
| `service/SignatureAutoService.java` | `setDateDepartRelances(horloge.instant())` à la signature ; injection `PiecesProperties` ; méthode `justificatifsAuto(Conducteur)` avec RG5 ; calcul de la liste avant le callback ; passage au `postSignature()` |
| `service/EnvoiEmailContrat.java` | Paramètre `List<String> justificatifs` sur `envoyerConfirmationSignature` |
| `service/SmtpEnvoiEmailContrat.java` | Corps de l'email liste les pièces à fournir (vide si aucune) |

### Backend — documents / relances
| Fichier | Changement |
|---|---|
| `dto/DocumentResponse.java` | Champ `String numeroContrat` (nullable, 9e) |
| `service/DocumentService.java` | `lister()` concat habitation + auto ; `versReponse()` null-safe pour dossier et contrat |
| `repository/ContratRepository.java` | `aRelancer()` : suppression de `c.dossier IS NOT NULL` |
| `service/PiecesManquantes.java` | Injection `PiecesProperties` + `DonneesContratRepository` ; méthode `pourAuto()` avec RG5 |
| `service/RelancesPiecesService.java` | `traiter()` : compte via `dossier.getCompte()` ou `contrat.getCompte()` selon le produit |
| `service/PiecesAFournirService.java` | `deposerAuto()` : dépôt avec contrôle d'accès, validation catégorie, vérification doublons, transition AC4 ACTIF_JUSTIFICATIFS_ATTENDUS→ACTIF |
| `resource/DocumentResource.java` | Endpoint `POST /documents/auto/{numero}/{categorie}` |

### Tests mis à jour
- `SignatureAutoServiceTest.java` — constructeur, `PiecesProperties` réelle, `any()` ×8
- `SmtpEnvoiEmailContratTest.java` — 3 appels + import `List`
- `ContratAutoIT.java` — 2 `verify` + `any()`
- `DocumentResourceTest.java` — 3 `DocumentResponse` + champ `null`
- `DocumentServiceTest.java` — 1 `DocumentResponse` + champ `null`
- `PiecesManquantesTest.java` — constructeur 3 args
- `PiecesAFournirServiceTest.java` — constructeur `PiecesManquantes` (3) + `PiecesAFournirService` (9)
- Tous les `new DonneesContrat.Conducteur(x, y)` → `(x, y, null)` dans 8 fichiers

---

## Ce qui reste à faire

### Tests d'intégration auto
Créer `src/test/java/net/checkconsulting/assuranceiard/api/JustificatifsAutoIT.java`
(voir liste complète ci-dessous).

### Frontend — « Mes documents » (AC1/AC2/AC3)
- AC1 : liste des pièces attendues avec bouton « Déposer » (appel `POST /documents/auto/{numero}/{categorie}`)
- AC2 : statut « Déposée » + bouton « Ouvrir » quand le justificatif est DISPONIBLE
- AC3 : message d'erreur clair (format non accepté, fichier trop grand)
- Lire `ContratAutoResponse.justificatifsAttendus` pour construire la liste des pièces attendues
- Afficher les pièces déjà déposées depuis `GET /documents` (filtrer `numeroContrat != null`)

---

## Liste complète des tests à écrire (JustificatifsAutoIT)

### Dépôt d'un justificatif
- [ ] **Permis 5 Mo pile** : fichier de 5 × 1024 × 1024 octets → HTTP 200, statut DISPONIBLE
- [ ] **Permis 5 Mo + 1 octet** : → HTTP 400, message contient « 5 Mo »
- [ ] **Format refusé** : `.txt` → HTTP 400, message contient « PDF, JPG ou PNG »
- [ ] **Fichier vide** (0 octet) : → HTTP 400
- [ ] **403 accès refusé** : un autre client essaie de déposer sur le contrat d'autrui → HTTP 403, corps contient `acces_refuse`
- [ ] **Catégorie inconnue** (`rib`) : → HTTP 400
- [ ] **Pièce déjà déposée** (non perdue) : → HTTP 409
- [ ] **Contrat EN_ATTENTE_EFFET** : dépôt → HTTP 200, le contrat reste EN_ATTENTE_EFFET (pas de transition)
- [ ] **RG5 sans ancienneté** : conducteur annees_assurance=0 → justificatifsAttendus ne contient pas le relevé d'information ; dépôt de `releve_info` → HTTP 400 (catégorie non attendue dans la config filtrée — NOTE : vérifier si l'API doit rejeter ou accepter, la config contient la clé mais RG5 filtre côté affichage)
- [ ] **RG5 avec ancienneté** : conducteur annees_assurance=2 → justificatifsAttendus contient le relevé d'information

### Transition AC4 ACTIF_JUSTIFICATIFS_ATTENDUS → ACTIF
- [ ] **Toutes les pièces déposées** (permis + carte_grise, conducteur sans ancienneté) → statut devient ACTIF, historique enregistré
- [ ] **Pièce manquante encore** : un seul des deux déposés → statut reste ACTIF_JUSTIFICATIFS_ATTENDUS

### Relances (bornes des paliers)
- [ ] **J+2** (avant J+3) : aucune relance envoyée
- [ ] **J+3** : relance envoyée, enregistrée en base (idempotent : 2e passage = rien)
- [ ] **J+9** (avant J+10) : toujours seule la J+3
- [ ] **J+10** : relance J+10 envoyée
- [ ] **J+19** : toujours J+3 et J+10
- [ ] **J+20** : relance J+20 envoyée
- [ ] **J+29** : pas encore d'alerte
- [ ] **J+30** : alerte gestionnaire enregistrée (pas d'email client)
- [ ] **Contrat signé il y a 40 jours** (backfill `date_depart_relances = NOW()`) : premier passage → uniquement J+3, pas J+3+J+10+J+20+J+30 en rafale

### Non-régression habitation
- [ ] Les contrats habitation existants (avec dossier) continuent à être traités par `aRelancer()` après suppression du filtre `c.dossier IS NOT NULL`
- [ ] `PiecesManquantes.pour()` habitation : comportement inchangé sur contrat avec dossier

### Frontend
- [ ] AC1 : liste des pièces attendues s'affiche dans « Mes documents »
- [ ] AC2 : pièce DISPONIBLE → statut « Déposée » + bouton « Ouvrir »
- [ ] AC3 : erreur format → message lisible
- [ ] AC3 : erreur taille → message lisible

---

## Questions PO

1. **Pas de RIB** : la suppression du RIB de la liste auto est-elle définitive, ou correspond-elle à un report lié à la loi Hamon ?

2. **RG5 — Relevé d'information** : confirmer que le relevé n'est attendu que si `conducteur.annees_assurance > 0` (null ou 0 → non demandé). Faut-il aussi l'exclure du dépôt (HTTP 400) ou seulement de l'affichage ?

3. **Email de bienvenue au passage ACTIF** : faut-il envoyer un email au client quand son contrat passe de `ACTIF_JUSTIFICATIFS_ATTENDUS` à `ACTIF` suite au dépôt de toutes ses pièces ?

4. **EN_ATTENTE_EFFET — backfill `date_depart_relances`** : les contrats déjà signés en `EN_ATTENTE_EFFET` avant le déploiement d'US-69 doivent-ils recevoir un backfill de `date_depart_relances` ? Si oui, avec quelle date (NOW() ou `signe_le`) ?

5. **CASCADE DELETE sur les justificatifs auto** : si un contrat auto est supprimé, ses justificatifs (pièces de preuve) sont automatiquement supprimés (ON DELETE CASCADE, aligné sur l'habitation). Est-ce le comportement souhaité, ou faut-il bloquer la suppression du contrat (ON DELETE RESTRICT) ?
