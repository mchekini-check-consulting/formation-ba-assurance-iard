import { Component, computed, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import {
  ADRESSE_NOUVEAU_DEVIS_AUTO,
  ADRESSE_NOUVEAU_DEVIS_HABITATION,
  DevisAutoResume,
  MENTION_DEVIS_AUTO_EXPIRE,
  mentionSouscrit,
} from '../../core/model/devis-auto-client';
import { DevisEnregistre, MENTION_CONSERVATION, formaterDate, messageReprise } from '../../core/model/devis-enregistre';
import { FORMULES, formaterPrix } from '../../core/model/recommandation';
import { normaliser } from '../../core/model/recherche';
import { DevisAutoClientService } from '../../core/service/devis-auto-client.service';
import { enregistrerFichier } from '../../core/service/documents-contrat.service';
import { DevisEnregistreService } from '../../core/service/devis-enregistre.service';
import { DevisService } from '../../core/service/devis.service';

/** Une ligne de la liste : un devis habitation ou un devis auto (US-68). */
export type LigneDevis =
  | { produit: 'HABITATION'; devis: DevisEnregistre; creation: string }
  | { produit: 'AUTO'; devis: DevisAutoResume; creation: string };

/** Statut d'un devis pour les onglets : souscrit (devenu contrat), expiré ou valide. */
export type StatutDevis = 'valides' | 'expires' | 'souscrits';
type OngletDevis = 'tous' | StatutDevis;
type TypeDevis = 'tous' | 'HABITATION' | 'AUTO';

export function statutDevis(ligne: LigneDevis): StatutDevis {
  if (ligne.produit === 'AUTO' && ligne.devis.devenuContrat) return 'souscrits';
  return ligne.devis.expire ? 'expires' : 'valides';
}

const MESSAGE_CHARGEMENT = "Vos devis n'ont pas pu être chargés. Réessayez dans quelques instants.";
const NOM_PDF_AUTO = 'devis-auto-assureasy.pdf';

/**
 * US-12 : les devis du client connecté. US-68 : les devis auto sont mélangés aux devis habitation, du plus récent au
 * plus ancien ; un devis auto expiré passe après les autres.
 */
@Component({
  selector: 'iard-mes-devis',
  imports: [RouterLink],
  styleUrls: ['./mes-devis.scss'],
  templateUrl: './mes-devis.html',
})
export class MesDevis {
  private readonly service = inject(DevisEnregistreService);
  private readonly serviceAuto = inject(DevisAutoClientService);
  private readonly devis = inject(DevisService);
  private readonly router = inject(Router);

  protected readonly habitations = signal<DevisEnregistre[]>([]);
  protected readonly autos = signal<DevisAutoResume[]>([]);
  protected readonly lignes = computed<LigneDevis[]>(() => {
    const toutes: LigneDevis[] = [
      ...this.habitations().map((devis): LigneDevis => ({ produit: 'HABITATION', devis, creation: devis.dateCreation ?? '' })),
      ...this.autos().map((devis): LigneDevis => ({ produit: 'AUTO', devis, creation: devis.dateCreation })),
    ];
    return toutes.sort((a, b) => rang(a) - rang(b) || b.creation.localeCompare(a.creation));
  });
  protected readonly recherche = signal('');
  protected readonly type = signal<TypeDevis>('tous');
  protected readonly onglet = signal<OngletDevis>('tous');
  protected readonly types: { id: TypeDevis; libelle: string }[] = [
    { id: 'tous', libelle: 'Tous les types' },
    { id: 'HABITATION', libelle: 'Habitation' },
    { id: 'AUTO', libelle: 'Auto' },
  ];

  /** Compteurs des onglets, sur tous les devis (ni la recherche ni le type ne les changent). */
  protected readonly onglets = computed(() => {
    const toutes = this.lignes();
    const compte = (statut: StatutDevis): number => toutes.filter((l) => statutDevis(l) === statut).length;
    return [
      { id: 'tous' as OngletDevis, libelle: 'Tous', nombre: toutes.length },
      { id: 'valides' as OngletDevis, libelle: 'Valides', nombre: compte('valides') },
      { id: 'expires' as OngletDevis, libelle: 'Expirés', nombre: compte('expires') },
      { id: 'souscrits' as OngletDevis, libelle: 'Souscrits', nombre: compte('souscrits') },
    ];
  });

  protected readonly sousTitre = computed(() => {
    const n = this.lignes().length;
    return n === 0 ? '' : `${n} devis`;
  });

  /** Lignes après onglet, type et recherche (sans accent ni majuscule). */
  protected readonly lignesAffichees = computed(() => {
    const requete = normaliser(this.recherche().trim());
    return this.lignes().filter((ligne) => {
      if (this.onglet() !== 'tous' && statutDevis(ligne) !== this.onglet()) return false;
      if (this.type() !== 'tous' && ligne.produit !== this.type()) return false;
      if (!requete) return true;
      return normaliser(this.texteRecherche(ligne)).includes(requete);
    });
  });
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);
  /** Devis habitation dont la suppression attend une confirmation. */
  protected readonly aConfirmer = signal<string | null>(null);

  protected readonly MENTION_CONSERVATION = MENTION_CONSERVATION;
  protected readonly MENTION_EXPIRE = MENTION_DEVIS_AUTO_EXPIRE;
  protected readonly ADRESSE_AUTO = ADRESSE_NOUVEAU_DEVIS_AUTO;
  protected readonly ADRESSE_HABITATION = ADRESSE_NOUVEAU_DEVIS_HABITATION;
  protected readonly mentionSouscrit = mentionSouscrit;
  protected readonly formaterDate = formaterDate;
  protected readonly formaterPrix = formaterPrix;

  constructor() {
    forkJoin([this.service.lister(), this.serviceAuto.lister()]).subscribe(([habitations, autos]) => {
      this.chargement.set(false);
      this.habitations.set(habitations ?? []);
      this.autos.set(autos ?? []);
      if (habitations === null || autos === null) {
        this.erreur.set(MESSAGE_CHARGEMENT);
      }
    });
  }

  protected chercher(evenement: Event): void {
    this.recherche.set((evenement.target as HTMLInputElement).value);
  }

  private texteRecherche(ligne: LigneDevis): string {
    if (ligne.produit === 'AUTO') {
      const d = ligne.devis;
      return [d.marque, d.modele, d.formule, d.numero, d.numeroContrat ?? '', 'auto'].join(' ');
    }
    const d = ligne.devis;
    return [this.nomFormule(d), d.typeLogement, d.adresse, d.codePostal, d.ville, 'habitation'].join(' ');
  }

  protected telechargerAuto(devis: DevisAutoResume): void {
    this.erreur.set(null);
    this.serviceAuto.telechargerPdf(devis.id).subscribe((fichier) => {
      if (fichier === null) {
        this.erreur.set("Le PDF n'a pas pu être téléchargé. Réessayez dans quelques instants.");
        return;
      }
      enregistrerFichier(fichier, NOM_PDF_AUTO);
    });
  }

  protected nomFormule(ligne: DevisEnregistre): string {
    return FORMULES[ligne.formule].nom;
  }

  protected pictoFormule(ligne: DevisEnregistre): string {
    return FORMULES[ligne.formule].picto;
  }

  protected reprendre(reference: string): void {
    this.erreur.set(null);
    this.service.reprendre(reference).subscribe((reprise) => {
      if (reprise === null) {
        this.erreur.set("Ce devis n'a pas pu être repris. Réessayez dans quelques instants.");
        return;
      }
      this.devis.restaurer(reprise);
      this.devis.messageReprise.set(messageReprise(reprise));
      void this.router.navigate(['/devis/formule']);
    });
  }

  protected demanderSuppression(reference: string): void {
    this.aConfirmer.set(reference);
  }

  protected annulerSuppression(): void {
    this.aConfirmer.set(null);
  }

  protected supprimer(reference: string): void {
    this.erreur.set(null);
    this.service.supprimer(reference).subscribe((supprime) => {
      this.aConfirmer.set(null);
      if (!supprime) {
        this.erreur.set("Ce devis n'a pas pu être supprimé. Réessayez dans quelques instants.");
        return;
      }
      this.habitations.update((liste) => liste.filter((ligne) => ligne.reference !== reference));
    });
  }
}

/** Un devis auto expiré passe après tous les autres devis ; les autres gardent leur ordre (le plus récent d'abord). */
function rang(ligne: LigneDevis): number {
  return ligne.produit === 'AUTO' && ligne.devis.expire && !ligne.devis.devenuContrat ? 1 : 0;
}
