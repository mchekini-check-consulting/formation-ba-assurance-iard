import { Component, DestroyRef, ElementRef, computed, effect, inject, signal, untracked, viewChild } from '@angular/core';
import { Router } from '@angular/router';
import {
  Antecedent,
  DevisLogement as ReponsesLogement,
  Etage,
  StatutLogement,
  TypeDependances,
  TypeLogement,
  TypeResidence,
  codePostalValide,
  colocatairesValides,
  surfaceValide,
} from '../../core/model/devis';

import { PrixFormule, Tarif } from '../../core/model/tarif';
import { DevisService } from '../../core/service/devis.service';
import { TarifService } from '../../core/service/tarif.service';
import { DevisEntete } from '../devis-entete/devis-entete';
import { EncartTarif } from '../encart-tarif/encart-tarif';

/** Réponse d'un choix unique affiché en boutons segmentés. */
interface Choix {
  valeur: string;
  libelle: string;
  /** Nom lu par les lecteurs d'écran quand le libellé visible est abrégé. */
  ariaLabel?: string;
}

@Component({
  selector: 'iard-devis-logement',
  imports: [DevisEntete, EncartTarif],
  styleUrl: './devis-logement.scss',
  templateUrl: './devis-logement.html',
})
export class DevisLogement {
  private readonly devisService = inject(DevisService);
  private readonly tarifService = inject(TarifService);
  private readonly router = inject(Router);

  private readonly premierBoutonStatut = viewChild<ElementRef<HTMLButtonElement>>('premierBoutonStatut');
  private readonly premierBoutonColocation = viewChild<ElementRef<HTMLButtonElement>>('premierBoutonColocation');
  private readonly champDependances = viewChild<ElementRef<HTMLSelectElement>>('champDependances');
  private readonly champResidence = viewChild<ElementRef<HTMLButtonElement>>('champResidence');
  private readonly champType = viewChild<ElementRef<HTMLButtonElement>>('champType');
  private readonly champNombrePiecesSelect = viewChild<ElementRef<HTMLButtonElement>>('champNombrePiecesSelect');
  private readonly champSurface = viewChild<ElementRef<HTMLInputElement>>('champSurface');
  private readonly champAdresse = viewChild<ElementRef<HTMLInputElement>>('champAdresse');
  private readonly champCodePostal = viewChild<ElementRef<HTMLInputElement>>('champCodePostal');
  private readonly champVille = viewChild<ElementRef<HTMLInputElement>>('champVille');
  private readonly champEtage = viewChild<ElementRef<HTMLSelectElement>>('champEtage');
  private readonly champColocataires = viewChild<ElementRef<HTMLInputElement>>('champColocataires');
  private readonly champSinistresSelect = viewChild<ElementRef<HTMLButtonElement>>('champSinistresSelect');
  private readonly champResilientContrat = viewChild<ElementRef<HTMLButtonElement>>('champResilientContrat');
  private readonly champAssuranceAntecedent = viewChild<ElementRef<HTMLButtonElement>>('champAssuranceAntecedent');
  private readonly champAssureurActuel = viewChild<ElementRef<HTMLInputElement>>('champAssureurActuel');

  // Réponses des choix uniques. Pièces : « 5+ » envoie '5' ; le tarif est le même au-delà
  // (le backend plafonne déjà le nombre de pièces à 5 avant d'appeler le moteur tarifaire).
  protected readonly pieces: Choix[] = [
    ...['1', '2', '3', '4'].map((n) => ({ valeur: n, libelle: n })),
    { valeur: '5', libelle: '5+', ariaLabel: '5 pièces ou plus' },
  ];
  protected readonly sinistres: Choix[] = [
    { valeur: '0', libelle: 'Aucun' },
    { valeur: '1', libelle: '1' },
    { valeur: '2', libelle: '2' },
    { valeur: '3+', libelle: '3 ou plus' },
  ];
  protected readonly resiliations: Choix[] = [
    { valeur: 'non', libelle: 'Non' },
    { valeur: 'non-paiement', libelle: 'Oui, pour non-paiement' },
    { valeur: 'autre', libelle: 'Oui, pour une autre raison' },
  ];
  protected readonly situationsAssure: Choix[] = [
    { valeur: 'non-assure', libelle: 'Non, je ne suis pas assuré(e)' },
    { valeur: 'assure-moins-un-an', libelle: "Oui, depuis moins d'un an" },
    { valeur: 'assure-plus-un-an', libelle: "Oui, depuis plus d'un an" },
  ];

  private readonly tentative = signal(false);
  private readonly groupeLocataire = signal(false);

  // Retour depuis l'étape 2 : les réponses déjà données sont reprises
  private readonly saisie = this.devisService.logement();

  protected readonly statut = signal<StatutLogement | null>(this.saisie.statut);
  protected readonly residence = signal<TypeResidence | null>(this.saisie.residence);
  protected readonly typeLogement = signal<TypeLogement | null>(this.saisie.typeLogement);
  protected readonly adresse = signal(this.saisie.adresse);
  protected readonly codePostal = signal(this.saisie.codePostal);
  protected readonly ville = signal(this.saisie.ville);
  protected readonly surface = signal(this.saisie.surface);
  protected readonly nombrePieces = signal(this.saisie.nombrePieces);
  protected readonly etage = signal(this.saisie.etage);
  protected readonly dependances = signal<TypeDependances | null>(this.saisie.dependances);
  protected readonly envoi = signal(false);
  protected readonly erreurCalcul = signal(false);
  protected readonly motifRefus = signal<string | null>(null);
  protected readonly nombreColocataires = signal(this.saisie.nombreColocataires);
  protected readonly nombreSinistres = signal(this.saisie.nombreSinistres);
  protected readonly resilieContrat = signal(this.saisie.resilieContrat);
  protected readonly assuranceAntecedent = signal(this.saisie.assuranceAntecedent);
  protected readonly assureurActuel = signal(this.saisie.assureurActuel);

  // antecedent dérivé des deux questions de la carte antécédents
  protected readonly antecedent = computed<Antecedent | null>(() => {
    const r = this.resilieContrat();
    if (r === 'non-paiement') return 'resiliation-non-paiement';
    if (r === 'autre') return 'resiliation-autre';
    if (r === 'non') {
      const a = this.assuranceAntecedent();
      if (a === 'non-assure') return 'non-assure';
      if (a === 'assure-moins-un-an') return 'assure-moins-un-an';
      if (a === 'assure-plus-un-an') return 'assure-plus-un-an';
    }
    return null;
  });

  // AC3
  protected readonly estNonOccupant = computed(() => this.statut() === 'proprietaire-non-occupant');
  // AC2
  protected readonly estAppartement = computed(() => this.typeLogement() === 'appartement');
  protected readonly estMaison = computed(() => this.typeLogement() === 'maison');
  protected readonly estColocation = computed(() => this.statut() === 'colocation');
  protected readonly estLocataireOuColocation = computed(
    () => this.groupeLocataire() || this.statut() === 'locataire' || this.statut() === 'colocation',
  );
  protected readonly estAssurePlusUnAn = computed(() => this.antecedent() === 'assure-plus-un-an');
  // AC4
  protected readonly estBloque = computed(() => this.antecedent() === 'resiliation-non-paiement');
  // AC5 — erreurs de validation
  protected readonly erreurStatut = computed(() => this.tentative() && !this.statut() && !this.groupeLocataire());
  protected readonly erreurSousStatut = computed(() => this.tentative() && this.groupeLocataire() && !this.statut());
  protected readonly erreurResidence = computed(
    () => this.tentative() && !this.estNonOccupant() && !this.residence(),
  );
  protected readonly erreurTypeLogement = computed(
    () => this.tentative() && !this.estNonOccupant() && !this.typeLogement(),
  );
  protected readonly erreurNombrePieces = computed(
    () => this.tentative() && !this.estNonOccupant() && !this.nombrePieces().trim(),
  );
  protected readonly erreurSurface = computed(
    () => this.tentative() && !this.estNonOccupant() && !surfaceValide(this.surface()),
  );
  protected readonly erreurAdresse = computed(
    () => this.tentative() && !this.estNonOccupant() && !this.adresse().trim(),
  );
  protected readonly erreurCodePostal = computed(
    () => this.tentative() && !this.estNonOccupant() && !codePostalValide(this.codePostal()),
  );
  protected readonly erreurVille = computed(
    () => this.tentative() && !this.estNonOccupant() && !this.ville().trim(),
  );
  protected readonly erreurEtage = computed(
    () => this.tentative() && this.estAppartement() && !this.etage().trim(),
  );
  protected readonly erreurDependances = computed(
    () => this.tentative() && this.estMaison() && this.dependances() === null,
  );
  protected readonly erreurNombreColocataires = computed(
    () => this.tentative() && this.estColocation() && !colocatairesValides(this.nombreColocataires()),
  );
  protected readonly erreurNombreSinistres = computed(
    () => this.tentative() && !this.estNonOccupant() && !this.nombreSinistres(),
  );
  protected readonly erreurResilientContrat = computed(
    () => this.tentative() && !this.estNonOccupant() && !this.resilieContrat(),
  );
  protected readonly erreurAssuranceAntecedent = computed(
    () => this.tentative() && !this.estNonOccupant() && !this.assuranceAntecedent(),
  );
  protected readonly erreurAntecedent = computed(
    () => this.erreurResilientContrat() || this.erreurAssuranceAntecedent(),
  );
  protected readonly erreurAssureurActuel = computed(
    () => this.tentative() && this.estAssurePlusUnAn() && !this.assureurActuel().trim(),
  );

  // ─── Encart « Votre tarif » (même bloc que l'auto) : prix mis à jour pendant la saisie ───
  // Comme en auto : dès que toutes les réponses obligatoires sont données, le tarif est demandé
  // au backend 300 ms après la dernière modification. Ce tarif sert seulement à l'affichage :
  // celui gardé pour la suite du devis reste celui calculé au clic sur « Continuer » (AC6).
  protected readonly calculEnCours = signal(false);
  private readonly tarifEnDirect = signal<Tarif | null>(this.devisService.tarif());
  private calculTimer: ReturnType<typeof setTimeout> | null = null;

  /** Toutes les réponses obligatoires sont données et valides (mêmes règles que l'AC5). */
  private readonly reponsesCompletes = computed(
    () =>
      !!this.statut() &&
      !this.estNonOccupant() &&
      !this.estBloque() &&
      !!this.residence() &&
      !!this.typeLogement() &&
      !!this.nombrePieces().trim() &&
      surfaceValide(this.surface()) &&
      !!this.adresse().trim() &&
      codePostalValide(this.codePostal()) &&
      !!this.ville().trim() &&
      (!this.estAppartement() || !!this.etage().trim()) &&
      (!this.estMaison() || this.dependances() !== null) &&
      (!this.estColocation() || colocatairesValides(this.nombreColocataires())) &&
      !!this.nombreSinistres() &&
      !!this.resilieContrat() &&
      !!this.assuranceAntecedent() &&
      (!this.estAssurePlusUnAn() || !!this.assureurActuel().trim()),
  );

  /** Réponses de l'écran, dans la forme enregistrée dans le devis. */
  private readonly reponses = computed<Partial<ReponsesLogement>>(() => ({
    statut: this.statut(),
    residence: this.residence(),
    typeLogement: this.typeLogement(),
    adresse: this.adresse(),
    codePostal: this.codePostal(),
    ville: this.ville(),
    surface: this.surface(),
    nombrePieces: this.nombrePieces(),
    antecedent: this.antecedent(),
    resilieContrat: this.resilieContrat(),
    assuranceAntecedent: this.assuranceAntecedent(),
    etage: this.etage(),
    dependances: this.dependances(),
    nombreColocataires: this.nombreColocataires(),
    assureurActuel: this.assureurActuel(),
    nombreSinistres: this.nombreSinistres(),
  }));

  protected readonly prixDes = computed<PrixFormule | null>(() => {
    const tarif = this.tarifEnDirect();
    return tarif?.tarifable && tarif.prix?.length ? tarif.prix[0] : null;
  });

  /**
   * Bouton de pièces à montrer sélectionné : un devis existant de 6 à 10 pièces s'affiche « 5+ »,
   * sans que la valeur enregistrée soit modifiée tant que la personne ne clique pas.
   */
  protected readonly piecesAffichees = computed(() => {
    const valeur = this.nombrePieces();
    return Number(valeur) >= 5 ? '5' : valeur;
  });

  private readonly formulaireValide = computed(
    () =>
      !this.erreurStatut() &&
      !this.erreurSousStatut() &&
      !this.erreurResidence() &&
      !this.erreurTypeLogement() &&
      !this.erreurNombrePieces() &&
      !this.erreurSurface() &&
      !this.erreurAdresse() &&
      !this.erreurCodePostal() &&
      !this.erreurVille() &&
      !this.erreurEtage() &&
      !this.erreurDependances() &&
      !this.erreurNombreColocataires() &&
      !this.erreurNombreSinistres() &&
      !this.erreurAntecedent() &&
      !this.erreurAssureurActuel(),
  );

  constructor() {
    // Comme en auto (étape 1.4) : recalcul 300 ms après la dernière réponse ; si le calcul échoue,
    // le dernier prix connu reste affiché.
    effect(() => {
      const logement = this.reponsesCompletes() ? { ...this.devisService.logement(), ...this.reponses() } : null;
      untracked(() => {
        if (this.calculTimer) clearTimeout(this.calculTimer);
        if (!logement) {
          this.calculEnCours.set(false);
          return;
        }
        this.calculEnCours.set(true);
        this.calculTimer = setTimeout(() => {
          this.tarifService.estimer({ logement }).subscribe((tarif) => {
            this.calculEnCours.set(false);
            if (tarif !== null) this.tarifEnDirect.set(tarif);
          });
        }, 300);
      });
    });
    inject(DestroyRef).onDestroy(() => {
      if (this.calculTimer) clearTimeout(this.calculTimer);
    });
  }

  protected choisirGroupeLocataire(): void {
    this.groupeLocataire.set(true);
    this.statut.set(null);
  }

  protected choisirStatut(s: StatutLogement): void {
    if (s !== 'locataire' && s !== 'colocation') this.groupeLocataire.set(false);
    this.statut.set(s);
  }

  protected saisirSurface(e: Event): void {
    const input = e.target as HTMLInputElement;
    const val = input.value.replace(/\D/g, '').slice(0, 4);
    input.value = val;
    this.surface.set(val);
  }

  protected saisirAdresse(e: Event): void {
    this.adresse.set((e.target as HTMLInputElement).value);
  }

  protected saisirCodePostal(e: Event): void {
    const input = e.target as HTMLInputElement;
    const val = input.value.replace(/\D/g, '').slice(0, 5);
    input.value = val;
    this.codePostal.set(val);
  }

  protected saisirVille(e: Event): void {
    this.ville.set((e.target as HTMLInputElement).value);
  }

  protected choisirEtageDepuisSelect(e: Event): void {
    this.etage.set((e.target as HTMLSelectElement).value as Etage | '');
  }

  protected choisirDependancesDepuisSelect(e: Event): void {
    this.dependances.set(((e.target as HTMLSelectElement).value as TypeDependances | '') || null);
  }

  protected saisirNombreColocataires(e: Event): void {
    const input = e.target as HTMLInputElement;
    const val = input.value.replace(/\D/g, '').slice(0, 2);
    input.value = val;
    this.nombreColocataires.set(val);
  }

  protected saisirAssureurActuel(e: Event): void {
    this.assureurActuel.set((e.target as HTMLInputElement).value);
  }

  protected continuer(e: Event): void {
    e.preventDefault();
    this.tentative.set(true);
    if (this.estNonOccupant() || this.envoi()) return;
    if (!this.formulaireValide()) {
      this.focusPremierChampErreur();
      return;
    }
    this.devisService.mettreAJour(this.reponses());
    this.envoi.set(true);
    this.erreurCalcul.set(false);
    this.motifRefus.set(null);
    this.tarifService.estimer({ logement: this.devisService.logement() }).subscribe((tarif) => {
      this.envoi.set(false);
      if (tarif === null) {
        this.erreurCalcul.set(true);
      } else if (tarif.tarifable) {
        this.devisService.tarif.set(tarif);
        void this.router.navigate(['/devis/besoins']);
      } else {
        this.motifRefus.set(tarif.motif ?? '');
      }
    });
  }

  // PROVISOIRE : redirige vers /contact en attendant un formulaire de rappel CRM
  protected rappelerConseiller(): void {
    void this.router.navigate(['/contact']);
  }

  private focusPremierChampErreur(): void {
    if (this.erreurStatut()) { this.premierBoutonStatut()?.nativeElement.focus(); return; }
    if (this.erreurSousStatut()) { this.premierBoutonColocation()?.nativeElement.focus(); return; }
    if (this.erreurResidence()) { this.champResidence()?.nativeElement.focus(); return; }
    if (this.erreurTypeLogement()) { this.champType()?.nativeElement.focus(); return; }
    if (this.erreurNombrePieces()) { this.champNombrePiecesSelect()?.nativeElement.focus(); return; }
    if (this.erreurSurface()) { this.champSurface()?.nativeElement.focus(); return; }
    if (this.erreurAdresse()) { this.champAdresse()?.nativeElement.focus(); return; }
    if (this.erreurCodePostal()) { this.champCodePostal()?.nativeElement.focus(); return; }
    if (this.erreurVille()) { this.champVille()?.nativeElement.focus(); return; }
    if (this.erreurEtage()) { this.champEtage()?.nativeElement.focus(); return; }
    if (this.erreurDependances()) { this.champDependances()?.nativeElement.focus(); return; }
    if (this.erreurNombreColocataires()) { this.champColocataires()?.nativeElement.focus(); return; }
    if (this.erreurNombreSinistres()) { this.champSinistresSelect()?.nativeElement.focus(); return; }
    if (this.erreurResilientContrat()) { this.champResilientContrat()?.nativeElement.focus(); return; }
    this.focusAntecedents();
  }

  private focusAntecedents(): void {
    if (this.erreurAssuranceAntecedent()) { this.champAssuranceAntecedent()?.nativeElement.focus(); return; }
    if (this.erreurAssureurActuel()) { this.champAssureurActuel()?.nativeElement.focus(); }
  }
}
