import {
  Component,
  ElementRef,
  HostListener,
  computed,
  inject,
  input,
  output,
  signal,
} from '@angular/core';

/** Format d'échange avec le parent. */
export type FormatDate = 'jjmmaaaa' | 'iso';

const MOIS_FR = [
  'Janvier',
  'Février',
  'Mars',
  'Avril',
  'Mai',
  'Juin',
  'Juillet',
  'Août',
  'Septembre',
  'Octobre',
  'Novembre',
  'Décembre',
] as const;

const JOURS_FR = ['Lun', 'Mar', 'Mer', 'Jeu', 'Ven', 'Sam', 'Dim'] as const;

function paddy(n: number): string {
  return String(n).padStart(2, '0');
}

function parseJjmmaaaa(s: string): Date | null {
  const m = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(s);
  if (!m) return null;
  const jour = +m[1],
    mois = +m[2],
    annee = +m[3];
  const d = new Date(annee, mois - 1, jour);
  if (
    d.getFullYear() !== annee ||
    d.getMonth() + 1 !== mois ||
    d.getDate() !== jour
  ) {
    return null;
  }
  return d;
}

function parseIso(s: string): Date | null {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(s);
  if (!m) return null;
  const annee = +m[1],
    mois = +m[2],
    jour = +m[3];
  const d = new Date(annee, mois - 1, jour);
  if (
    d.getFullYear() !== annee ||
    d.getMonth() + 1 !== mois ||
    d.getDate() !== jour
  ) {
    return null;
  }
  return d;
}

function dateVersJjmmaaaa(d: Date): string {
  return `${paddy(d.getDate())}/${paddy(d.getMonth() + 1)}/${d.getFullYear()}`;
}

function dateVersIso(d: Date): string {
  return `${d.getFullYear()}-${paddy(d.getMonth() + 1)}-${paddy(d.getDate())}`;
}

function appliquerMasque(texte: string): string {
  const chiffres = texte.replace(/\D/g, '').slice(0, 8);
  const j = chiffres.slice(0, 2);
  const mo = chiffres.slice(2, 4);
  const a = chiffres.slice(4, 8);
  return [j, mo, a].filter(Boolean).join('/');
}

function memeJour(a: Date, b: Date): boolean {
  return (
    a.getFullYear() === b.getFullYear() &&
    a.getMonth() === b.getMonth() &&
    a.getDate() === b.getDate()
  );
}

interface CelluleJour {
  readonly date: Date;
  readonly label: number;
  readonly moisCourant: boolean;
  readonly aujourdhui: boolean;
  readonly selectionne: boolean;
  readonly desactive: boolean;
}

@Component({
  selector: 'iard-date-field',
  standalone: true,
  templateUrl: './date-field.html',
  styleUrl: './date-field.scss',
  host: {
    '[attr.id]': 'null',
  },
})
export class DateField {
  private readonly hote = inject<ElementRef<HTMLElement>>(ElementRef);

  readonly id = input<string>('');
  readonly value = input<string>('');
  readonly format = input<FormatDate>('jjmmaaaa');
  readonly min = input<string | null>(null);
  readonly max = input<string | null>(null);
  readonly placeholder = input<string>('JJ/MM/AAAA');
  readonly erreur = input<boolean>(false);
  readonly disabled = input<boolean>(false);
  readonly ariaDescribedBy = input<string | null>(null);
  readonly ariaInvalid = input<boolean | null>(null);
  readonly autocomplete = input<string>('off');

  readonly valueChange = output<string>();
  readonly touched = output<void>();

  protected readonly MOIS_FR = MOIS_FR;
  protected readonly JOURS_FR = JOURS_FR;

  protected readonly panneauOuvert = signal(false);
  private readonly texteUtilisateur = signal<string | null>(null);
  private readonly aujourdhuiRef = new Date();
  private readonly anneeManuel = signal<number | null>(null);
  private readonly moisManuel = signal<number | null>(null);

  protected readonly texteAffiche = computed<string>(() => {
    const utilisateur = this.texteUtilisateur();
    if (utilisateur !== null) return utilisateur;
    const v = this.value();
    if (!v) return '';
    const d = this.format() === 'iso' ? parseIso(v) : parseJjmmaaaa(v);
    return d !== null ? dateVersJjmmaaaa(d) : v;
  });

  protected readonly anneeAff = computed<number>(() => {
    const manuel = this.anneeManuel();
    if (manuel !== null) return manuel;
    const d = parseJjmmaaaa(this.texteAffiche());
    return d !== null ? d.getFullYear() : this.aujourdhuiRef.getFullYear();
  });

  protected readonly moisAff = computed<number>(() => {
    const manuel = this.moisManuel();
    if (manuel !== null) return manuel;
    const d = parseJjmmaaaa(this.texteAffiche());
    return d !== null ? d.getMonth() : this.aujourdhuiRef.getMonth();
  });

  protected readonly dateMin = computed(() => this.parseBorne(this.min()));
  protected readonly dateMax = computed(() => this.parseBorne(this.max()));

  protected readonly moisLabel = computed(
    () => `${this.MOIS_FR[this.moisAff()]} ${this.anneeAff()}`,
  );

  /** Seulement les années entre le min et le max du champ (sans borne : 120 ans avant, 10 ans après). */
  protected readonly listeAnnees = computed(() => {
    const annee = this.aujourdhuiRef.getFullYear();
    const premiere = Math.min(this.dateMin()?.getFullYear() ?? annee - 120, this.anneeAff());
    const derniere = Math.max(this.dateMax()?.getFullYear() ?? annee + 10, this.anneeAff());
    const result: number[] = [];
    for (let a = premiere; a <= derniere; a++) result.push(a);
    return result;
  });

  /**
   * Mois affiché à l'ouverture : celui de la date saisie ; sinon, pour une date à venir (date de début, d'effet),
   * celui de la première date autorisée ; pour une date passée dont le max est avant aujourd'hui (naissance avec
   * âge minimum), le mois en cours de l'année du max ; sinon le mois en cours.
   */
  private positionOuverture(): { annee: number; mois: number } {
    const saisie = parseJjmmaaaa(this.texteAffiche());
    if (saisie) return { annee: saisie.getFullYear(), mois: saisie.getMonth() };
    const aujourdhui = new Date(this.aujourdhuiRef);
    aujourdhui.setHours(0, 0, 0, 0);
    const min = this.dateMin();
    if (min && min.getTime() > aujourdhui.getTime()) return { annee: min.getFullYear(), mois: min.getMonth() };
    const max = this.dateMax();
    if (max && max.getTime() < aujourdhui.getTime()) return { annee: max.getFullYear(), mois: aujourdhui.getMonth() };
    return { annee: aujourdhui.getFullYear(), mois: aujourdhui.getMonth() };
  }

  protected readonly grille = computed<CelluleJour[]>(() => {
    const annee = this.anneeAff();
    const mois = this.moisAff();
    const premier = new Date(annee, mois, 1);
    const decalage = (premier.getDay() + 6) % 7;
    const aujourdhui = new Date();
    aujourdhui.setHours(0, 0, 0, 0);
    const selection = parseJjmmaaaa(this.texteAffiche());
    const min = this.dateMin();
    const max = this.dateMax();
    const cellules: CelluleJour[] = [];
    for (let i = 0; i < 42; i++) {
      const d = new Date(annee, mois, 1 - decalage + i);
      d.setHours(0, 0, 0, 0);
      const horsBornes =
        (min !== null && d.getTime() < min.getTime()) ||
        (max !== null && d.getTime() > max.getTime());
      cellules.push({
        date: d,
        label: d.getDate(),
        moisCourant: d.getMonth() === mois,
        aujourdhui: memeJour(d, aujourdhui),
        selectionne: selection !== null && memeJour(d, selection),
        desactive: horsBornes,
      });
    }
    return cellules;
  });

  protected basculerPanneau(): void {
    if (this.disabled()) return;
    if (this.panneauOuvert()) {
      this.panneauOuvert.set(false);
      return;
    }
    const { annee, mois } = this.positionOuverture();
    this.anneeManuel.set(annee);
    this.moisManuel.set(mois);
    this.panneauOuvert.set(true);
  }

  protected surSaisie(e: Event): void {
    const el = e.target as HTMLInputElement;
    const formate = appliquerMasque(el.value);
    el.value = formate;
    this.texteUtilisateur.set(formate);
    this.emettre(formate);
  }

  protected choisirJour(cellule: CelluleJour): void {
    if (cellule.desactive) return;
    const texte = dateVersJjmmaaaa(cellule.date);
    this.texteUtilisateur.set(texte);
    this.anneeManuel.set(cellule.date.getFullYear());
    this.moisManuel.set(cellule.date.getMonth());
    this.emettre(texte);
    this.touched.emit();
    this.panneauOuvert.set(false);
  }

  protected surFlou(): void {
    this.touched.emit();
  }

  protected moisPrecedent(): void {
    const mois = this.moisAff();
    const annee = this.anneeAff();
    if (mois === 0) {
      this.moisManuel.set(11);
      this.anneeManuel.set(annee - 1);
    } else {
      this.moisManuel.set(mois - 1);
      this.anneeManuel.set(annee);
    }
  }

  protected moisSuivant(): void {
    const mois = this.moisAff();
    const annee = this.anneeAff();
    if (mois === 11) {
      this.moisManuel.set(0);
      this.anneeManuel.set(annee + 1);
    } else {
      this.moisManuel.set(mois + 1);
      this.anneeManuel.set(annee);
    }
  }

  protected changerMois(e: Event): void {
    this.moisManuel.set(+(e.target as HTMLSelectElement).value);
    this.anneeManuel.set(this.anneeAff());
  }

  protected changerAnnee(e: Event): void {
    this.anneeManuel.set(+(e.target as HTMLSelectElement).value);
    this.moisManuel.set(this.moisAff());
  }

  @HostListener('document:mousedown', ['$event'])
  protected clicExterieur(e: MouseEvent): void {
    if (!this.panneauOuvert()) return;
    if (!this.hote.nativeElement.contains(e.target as Node)) {
      this.panneauOuvert.set(false);
    }
  }

  @HostListener('document:keydown.escape')
  protected echap(): void {
    if (this.panneauOuvert()) this.panneauOuvert.set(false);
  }

  private parseBorne(s: string | null): Date | null {
    if (!s) return null;
    const d = this.format() === 'iso' ? parseIso(s) : parseJjmmaaaa(s);
    return d;
  }

  private emettre(texte: string): void {
    if (this.format() === 'iso') {
      const d = parseJjmmaaaa(texte);
      this.valueChange.emit(d ? dateVersIso(d) : '');
    } else {
      this.valueChange.emit(texte);
    }
  }
}
