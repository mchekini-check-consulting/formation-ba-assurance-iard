import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ContratResume, LIBELLES_PRODUIT, Produit, libelleFormule } from '../../core/model/contrat';
import { formaterNomPropre } from '../../core/model/identite';
import { GroupeStatut, decrireStatut, groupeStatut } from '../../core/model/statut-contrat';
import { ContratService } from '../../core/service/contrat.service';
import { ApercuContrat } from '../apercu-contrat/apercu-contrat';
import { LigneContrat } from '../ligne-contrat/ligne-contrat';

type OngletStatut = 'tous' | GroupeStatut;
type FiltreType = 'tous' | Produit;

/** Sans accent ni majuscule : « Sérénité » se trouve avec « serenite ». */
function normaliser(texte: string): string {
  return texte
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLowerCase();
}

/**
 * US-04, AC1 / US-18 : les contrats habitation et auto du client connecté, et seulement les siens. Refonte : liste en
 * lignes avec recherche, filtre de type et onglets de statut (les compteurs ne dépendent ni de la recherche ni du type),
 * aperçu du contrat choisi à droite (sous la liste sur petit écran).
 */
@Component({
  selector: 'iard-mes-contrats',
  imports: [RouterLink, LigneContrat, ApercuContrat],
  styleUrl: './mes-contrats.scss',
  templateUrl: './mes-contrats.html',
})
export class MesContrats {
  protected readonly liste = signal<ContratResume[] | null>(null);
  protected readonly chargement = signal(true);

  protected readonly recherche = signal('');
  protected readonly type = signal<FiltreType>('tous');
  protected readonly onglet = signal<OngletStatut>('tous');
  private readonly numeroChoisi = signal<string | null>(null);

  protected readonly types: { id: FiltreType; libelle: string }[] = [
    { id: 'tous', libelle: 'Tous les types' },
    { id: 'HABITATION', libelle: 'Habitation' },
    { id: 'AUTO', libelle: 'Auto' },
  ];

  /** Compteurs des onglets, sur tous les contrats. */
  protected readonly onglets = computed(() => {
    const contrats = this.liste() ?? [];
    const compter = (groupe: GroupeStatut): number => contrats.filter((c) => groupeStatut(c.statut) === groupe).length;
    return [
      { id: 'tous' as OngletStatut, libelle: 'Tous', nombre: contrats.length },
      { id: 'cours' as OngletStatut, libelle: 'En cours', nombre: compter('cours') },
      { id: 'atraiter' as OngletStatut, libelle: 'À traiter', nombre: compter('atraiter') },
      { id: 'termines' as OngletStatut, libelle: 'Terminés', nombre: compter('termines') },
    ];
  });

  /** Contrats affichés : onglet, type et recherche (numéro, bien assuré, formule, statut). */
  protected readonly contratsAffiches = computed(() => {
    const requete = normaliser(this.recherche().trim());
    return (this.liste() ?? []).filter((c) => {
      if (this.onglet() !== 'tous' && groupeStatut(c.statut) !== this.onglet()) return false;
      if (this.type() !== 'tous' && c.produit !== this.type()) return false;
      if (!requete) return true;
      const texte = [
        c.numero,
        c.bienAssure,
        formaterNomPropre(c.typeLogement),
        c.ville,
        c.formule ? libelleFormule(c.formule) : '',
        decrireStatut(c.statut).libelle,
        LIBELLES_PRODUIT[c.produit],
      ].join(' ');
      return normaliser(texte).includes(requete);
    });
  });

  /** Contrat ouvert à droite : celui choisi s'il est encore affiché, sinon le premier de la liste. */
  protected readonly contratChoisi = computed(() => {
    const affiches = this.contratsAffiches();
    return affiches.find((c) => c.numero === this.numeroChoisi()) ?? affiches[0] ?? null;
  });

  protected readonly sousTitre = computed(() => {
    const n = this.liste()?.length ?? 0;
    return n === 0 ? '' : n === 1 ? '1 contrat' : `${n} contrats`;
  });

  constructor() {
    inject(ContratService)
      .lister()
      .subscribe((liste) => {
        this.chargement.set(false);
        this.liste.set(liste);
      });
  }

  protected chercher(evenement: Event): void {
    this.recherche.set((evenement.target as HTMLInputElement).value);
  }

  protected choisir(contrat: ContratResume): void {
    this.numeroChoisi.set(contrat.numero);
  }
}
