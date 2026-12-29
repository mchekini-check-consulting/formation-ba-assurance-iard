import { Component, DestroyRef, ElementRef, computed, effect, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { formaterDate } from '../../core/model/devis-enregistre';
import { FORMULES, LIBELLES_OPTIONS, formaterPrix } from '../../core/model/recommandation';
import { DevisEnregistreService } from '../../core/service/devis-enregistre.service';
import { ApercuPdf } from '../../shared/apercu-pdf/apercu-pdf';
import {
  Civilite,
  CleZone,
  IdentiteCompte,
  SaisieInformations,
  TYPES_JUSTIFICATIF_DOMICILE,
  TYPES_PIECE_IDENTITE,
  ZoneDepot,
  dateDepuisIso,
  dateVersIso,
  erreurDateNaissance,
  erreurFichier,
  erreurTelephone,
  formaterSaisieDate,
  nombreAutresColocataires,
  normaliserTelephone,
} from '../../core/model/informations';
import { DevisService } from '../../core/service/devis.service';
import { InformationsService, ResultatInformations } from '../../core/service/informations.service';
import { DateField } from '../../shared/date-field/date-field';
import { DevisEntete } from '../devis-entete/devis-entete';
import { ColonneCollante } from '../../shared/colonne-collante/colonne-collante';

function aujourdhuiJjmmaaaa(): string {
  const d = new Date();
  const p = (n: number): string => String(n).padStart(2, '0');
  return `${p(d.getDate())}/${p(d.getMonth() + 1)}/${d.getFullYear()}`;
}

const ZONES = [
  {
    cle: 'pieceIdentite',
    id: 'identite',
    titre: "Pièce d'identité",
    sousTitre: 'Recto et verso dans le même fichier.',
    types: TYPES_PIECE_IDENTITE,
    manquant: "Déposez votre pièce d'identité.",
  },
  {
    cle: 'domicile',
    id: 'domicile',
    titre: 'Justificatif de domicile',
    sousTitre: 'De moins de 3 mois, à l’adresse assurée.',
    types: TYPES_JUSTIFICATIF_DOMICILE,
    manquant: 'Déposez votre justificatif de domicile.',
  },
] as const;

const NOM_PDF = 'devis-habitation-assureasy.pdf';

const RESIDENCES: Readonly<Record<string, string>> = {
  principale: 'Résidence principale',
  secondaire: 'Résidence secondaire',
};

const STATUTS: Readonly<Record<string, string>> = {
  locataire: 'locataire',
  colocation: 'colocataire',
  'proprietaire-occupant': 'propriétaire occupant',
  'proprietaire-non-occupant': 'propriétaire non occupant',
};

const ZONE_DU_CHAMP: Readonly<Record<string, (typeof ZONES)[number]>> = {
  pieceIdentite: ZONES[0],
  justificatifDomicile: ZONES[1],
};

@Component({
  selector: 'iard-devis-informations',
  imports: [DevisEntete, RouterLink, DateField, ApercuPdf, ColonneCollante],
  styleUrls: ['../devis-logement/devis-logement.scss', './devis-informations.scss'],
  templateUrl: './devis-informations.html',
})
export class DevisInformations {
  private readonly devis = inject(DevisService);
  private readonly informations = inject(InformationsService);
  private readonly router = inject(Router);
  private readonly page = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  protected readonly aujourdhuiJjmmaaaa = aujourdhuiJjmmaaaa();

  private readonly tentative = signal(false);

  protected readonly zones = ZONES;
  protected readonly saisie = this.devis.informations;
  protected readonly envoi = signal(false);
  protected readonly erreurEnvoi = signal(false);

  // AC4
  protected readonly nomsColocataires = computed(() => {
    const { statut, nombreColocataires } = this.devis.logement();
    const nombre = statut === 'colocation' ? nombreAutresColocataires(nombreColocataires) : 0;
    return Array.from({ length: nombre }, (_, i) => this.saisie().colocataires[i] ?? '');
  });

  /** Tous les contrôles, dans l'ordre de l'écran : la première erreur reçoit le curseur (AC5). */
  private readonly controles = computed(() => {
    const s = this.saisie();
    return new Map<string, string | null>([
      ['civilite', s.civilite ? null : 'Indiquez votre civilité.'],
      ['nom', s.nom.trim() ? null : 'Indiquez votre nom.'],
      ['prenom', s.prenom.trim() ? null : 'Indiquez votre prénom.'],
      ['date-naissance', erreurDateNaissance(s.dateNaissance, new Date())],
      ['telephone', erreurTelephone(s.telephone)],
      ...this.controlesZones(s),
      ...this.nomsColocataires().map((nom, i): [string, string | null] => [
        `colocataire-${i}`,
        nom.trim() ? null : 'Indiquez le nom et le prénom de ce colocataire.',
      ]),
    ]);
  });

  // ─── Colonne « Mon devis » et encadré « Votre cotisation » (affichage seulement) ───
  private readonly devisEnregistres = inject(DevisEnregistreService);
  protected readonly formaterPrix = formaterPrix;

  /** Logement, formule, options, franchise et total du tarif retenu à l'étape 3. */
  protected readonly encartDevis = computed(() => {
    const detail = this.devis.tarif()?.detail;
    if (!detail) return null;
    return {
      formule: `Formule ${FORMULES[detail.formule].nom}`,
      options: detail.options.map((o) => LIBELLES_OPTIONS[o.option]),
      franchise: this.devis.franchiseChoisie(),
      totalMensuel: detail.totalMensuel,
    };
  });

  /** Ex. « Appartement · 3 pièces · 65 m² » puis « Résidence principale, propriétaire occupant ». */
  protected readonly logementEncart = computed(() => {
    const l = this.devis.logement();
    const parties: string[] = [];
    if (l.typeLogement) parties.push(l.typeLogement === 'maison' ? 'Maison' : 'Appartement');
    if (Number(l.nombrePieces) >= 5) parties.push('5 pièces ou plus');
    else if (l.nombrePieces) parties.push(`${l.nombrePieces} pièce${Number(l.nombrePieces) > 1 ? 's' : ''}`);
    if (l.surface) parties.push(`${l.surface} m²`);
    const occupation = [RESIDENCES[l.residence ?? ''], STATUTS[l.statut ?? '']].filter(Boolean).join(', ');
    return { description: parties.join(' · '), occupation };
  });

  /** PDF du devis habitation (service existant) chargé en blob pour la visionneuse partagée. */
  private pdfDevis: Blob | null = null;
  protected readonly adresseApercuDevis = signal<string | null>(null);
  protected readonly envoiDevis = signal(false);
  protected readonly finValidite = signal<string | null>(null);
  protected readonly erreurDevis = signal<string | null>(null);

  constructor() {
    this.informations.lire().subscribe((identite) => {
      if (identite) this.preRemplir(identite);
    });

    effect((onCleanup) => {
      const demande = this.devis.demandeDevis();
      if (!demande) {
        this.libererApercuDevis();
        return;
      }
      const sub = this.devisEnregistres.telechargerPdf(demande).subscribe((fichier) => {
        this.libererApercuDevis();
        if (fichier) {
          this.pdfDevis = fichier;
          this.adresseApercuDevis.set(URL.createObjectURL(fichier));
        }
      });
      onCleanup(() => sub.unsubscribe());
    });

    inject(DestroyRef).onDestroy(() => this.libererApercuDevis());
  }

  protected telechargerDevis(): void {
    this.erreurDevis.set(null);
    if (this.pdfDevis) {
      this.enregistrerFichier(this.pdfDevis);
      return;
    }
    const demande = this.devis.demandeDevis();
    if (!demande) return;
    this.devisEnregistres.telechargerPdf(demande).subscribe((fichier) => {
      if (fichier) {
        this.enregistrerFichier(fichier);
      } else {
        this.erreurDevis.set("Le PDF n'a pas pu être généré. Réessayez dans quelques instants.");
      }
    });
  }

  protected enregistrerDevis(): void {
    const demande = this.devis.demandeDevis();
    if (!demande || this.envoiDevis()) return;
    this.envoiDevis.set(true);
    this.erreurDevis.set(null);
    this.devisEnregistres.enregistrer(demande).subscribe((resultat) => {
      this.envoiDevis.set(false);
      if (resultat.statut === 'enregistre') {
        this.finValidite.set(formaterDate(resultat.dateFinValidite));
      } else if (resultat.statut === 'session-expiree') {
        void this.router.navigate(['/connexion'], { queryParams: { retour: '/devis/informations' } });
      } else {
        this.erreurDevis.set("Votre devis n'a pas pu être enregistré. Réessayez dans quelques instants.");
      }
    });
  }

  private libererApercuDevis(): void {
    const url = this.adresseApercuDevis();
    if (url) URL.revokeObjectURL(url);
    this.adresseApercuDevis.set(null);
    this.pdfDevis = null;
  }

  private enregistrerFichier(fichier: Blob): void {
    const adresse = URL.createObjectURL(fichier);
    const lien = document.createElement('a');
    lien.href = adresse;
    lien.download = NOM_PDF;
    lien.click();
    URL.revokeObjectURL(adresse);
  }

  protected erreur(id: string): string | null {
    return this.tentative() ? (this.controles().get(id) ?? null) : null;
  }

  // AC3 : un fichier refusé est signalé dès le dépôt, sans attendre le bouton
  protected erreurDepot(zone: (typeof ZONES)[number]): string | null {
    return this.saisie()[zone.cle].erreur ?? this.erreur(`fichier-${zone.id}`);
  }

  protected choisirCivilite(civilite: Civilite): void {
    this.mettreAJour({ civilite });
  }

  protected saisirTexte(champ: 'nom' | 'prenom' | 'telephone', e: Event): void {
    this.mettreAJour({ [champ]: (e.target as HTMLInputElement).value });
  }

  protected saisirDate(e: Event): void {
    const champ = e.target as HTMLInputElement;
    champ.value = formaterSaisieDate(champ.value);
    this.mettreAJour({ dateNaissance: champ.value });
  }

  protected choisirType(cle: CleZone, e: Event): void {
    this.mettreAJourZone(cle, { type: (e.target as HTMLSelectElement).value });
  }

  protected saisirColocataire(indice: number, e: Event): void {
    const noms = [...this.nomsColocataires()];
    noms[indice] = (e.target as HTMLInputElement).value;
    this.mettreAJour({ colocataires: noms });
  }

  protected async choisirFichier(cle: CleZone, e: Event): Promise<void> {
    const champ = e.target as HTMLInputElement;
    const fichier = champ.files?.[0];
    if (fichier) await this.deposer(cle, fichier);
    champ.value = '';
  }

  protected async lacherFichier(cle: CleZone, e: DragEvent): Promise<void> {
    e.preventDefault();
    const fichier = e.dataTransfer?.files[0];
    if (fichier) await this.deposer(cle, fichier);
  }

  protected continuer(e: Event): void {
    e.preventDefault();
    if (this.envoi()) return;
    this.tentative.set(true);
    this.erreurEnvoi.set(false);
    const premiereErreur = [...this.controles()].find(([, message]) => message)?.[0];
    if (premiereErreur) {
      this.placerCurseur(premiereErreur);
      return;
    }
    this.envoyer();
  }

  private controlesZones(s: SaisieInformations): [string, string | null][] {
    return ZONES.flatMap(({ cle, id, manquant }): [string, string | null][] => [
      [`type-${id}`, s[cle].type ? null : 'Choisissez le type de document.'],
      [`fichier-${id}`, s[cle].erreur ?? (s[cle].fichier ? null : manquant)],
    ]);
  }

  // AC1 : seul ce que le client a déjà saisi est repris, sans écraser une saisie en cours
  private preRemplir(identite: IdentiteCompte): void {
    this.saisie.update((s) => ({
      ...s,
      civilite: s.civilite ?? identite.civilite,
      nom: s.nom || (identite.nom ?? ''),
      prenom: s.prenom || (identite.prenom ?? ''),
      dateNaissance: s.dateNaissance || (identite.dateNaissance ? dateDepuisIso(identite.dateNaissance) : ''),
      telephone: s.telephone || (identite.telephone ?? ''),
    }));
  }

  protected mettreAJour(partiel: Partial<SaisieInformations>): void {
    this.saisie.update((s) => ({ ...s, ...partiel }));
  }

  private mettreAJourZone(cle: CleZone, partiel: Partial<ZoneDepot>): void {
    this.saisie.update((s) => ({ ...s, [cle]: { ...s[cle], ...partiel } }));
  }

  private async deposer(cle: CleZone, fichier: File): Promise<void> {
    const erreur = await erreurFichier(fichier);
    this.mettreAJourZone(cle, { fichier: erreur ? null : fichier, erreur });
  }

  private placerCurseur(id: string): void {
    this.page.querySelector<HTMLElement>(`#${id}`)?.focus();
  }

  private envoyer(): void {
    const s = this.saisie();
    this.envoi.set(true);
    this.informations
      .enregistrer(
        {
          referenceDevis: this.devis.reference() as string,
          civilite: s.civilite as string,
          nom: s.nom,
          prenom: s.prenom,
          dateNaissance: dateVersIso(s.dateNaissance),
          telephone: normaliserTelephone(s.telephone),
          typePieceIdentite: s.pieceIdentite.type,
          typeJustificatifDomicile: s.domicile.type,
          colocataires: this.nomsColocataires(),
        },
        s.pieceIdentite.fichier as File,
        s.domicile.fichier as File,
      )
      .subscribe((resultat) => {
        this.envoi.set(false);
        this.traiterResultat(resultat);
      });
  }

  private traiterResultat(resultat: ResultatInformations): void {
    if (resultat.statut === 'enregistre') {
      this.devis.referenceDossier.set(this.devis.reference());
      void this.router.navigate(['/devis/paiement']);
    } else if (resultat.statut === 'session-expiree') {
      void this.router.navigate(['/connexion'], { queryParams: { retour: '/devis/informations' } });
    } else if (resultat.statut === 'refuse' && ZONE_DU_CHAMP[resultat.champ]) {
      const zone = ZONE_DU_CHAMP[resultat.champ];
      this.mettreAJourZone(zone.cle, { fichier: null, erreur: resultat.message });
      this.placerCurseur(`fichier-${zone.id}`);
    } else {
      this.erreurEnvoi.set(true);
    }
  }
}
