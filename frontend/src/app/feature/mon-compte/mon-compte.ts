import { Component, computed, inject, signal } from '@angular/core';
import { formaterDate } from '../../core/model/devis-enregistre';
import { formaterNomPropre, initiales } from '../../core/model/identite';
import { Civilite } from '../../core/model/informations';
import {
  ChampCompte,
  ErreursCompte,
  MESSAGE_ENREGISTRE,
  MESSAGE_NON_ENREGISTRE,
  MonCompte as Informations,
  SaisieCompte,
  aEnregistrer,
  erreursCompte,
  saisieDepuis,
} from '../../core/model/mon-compte';
import { ConnexionService } from '../../core/service/connexion.service';
import { EspaceClientService } from '../../core/service/espace-client.service';
import { MonCompteService } from '../../core/service/mon-compte.service';

/** Champ saisi au clavier (la civilité se choisit avec deux boutons). */
export type ChampTexte = Exclude<ChampCompte, 'civilite'>;

interface Champ {
  nom: ChampTexte;
  libelle: string;
  autocomplete: string;
  longueur: number;
  type?: 'tel';
  /** Occupe toute la largeur de la carte (sinon deux champs par ligne). */
  pleine?: boolean;
}

/**
 * US-66 : « Mon compte ». AC1 : informations modifiables, e-mail et date de naissance en texte simple ; AC2 :
 * enregistrement et confirmation, le nom de l'en-tête suit ; AC3 : erreurs sous chaque champ, rien n'est envoyé tant
 * qu'il en reste ; AC6 : « Annuler » réaffiche les valeurs enregistrées.
 */
@Component({
  selector: 'iard-mon-compte',
  styleUrls: ['../mes-devis/mes-devis.scss', './mon-compte.scss'],
  templateUrl: './mon-compte.html',
})
export class MonCompte {
  private readonly service = inject(MonCompteService);
  private readonly espaceClient = inject(EspaceClientService);
  private readonly connexion = inject(ConnexionService);

  protected readonly chargement = signal(true);
  protected readonly compte = signal<Informations | null>(null);
  protected readonly saisie = signal<SaisieCompte | null>(null);
  protected readonly erreurs = signal<ErreursCompte>({});
  protected readonly enCours = signal(false);
  protected readonly message = signal<{ succes: boolean; texte: string } | null>(null);
  protected readonly formaterDate = formaterDate;
  /** En-tête de profil : initiales et nom complet des informations enregistrées. */
  protected readonly initiales = computed(() => {
    const compte = this.compte();
    return compte ? initiales(compte.prenom, compte.nom) : '';
  });
  protected readonly nomComplet = computed(() => {
    const compte = this.compte();
    if (!compte) return '';
    return [compte.prenom, compte.nom].map((valeur) => formaterNomPropre(valeur)).filter(Boolean).join(' ');
  });

  protected readonly civilites: readonly { valeur: Civilite; libelle: string }[] = [
    { valeur: 'madame', libelle: 'Madame' },
    { valeur: 'monsieur', libelle: 'Monsieur' },
  ];
  protected readonly identite: readonly Champ[] = [
    { nom: 'prenom', libelle: 'Prénom', autocomplete: 'given-name', longueur: 100 },
    { nom: 'nom', libelle: 'Nom', autocomplete: 'family-name', longueur: 100 },
    { nom: 'telephone', libelle: 'Téléphone', autocomplete: 'tel', longueur: 20, type: 'tel' },
  ];
  protected readonly adresse: readonly Champ[] = [
    { nom: 'adresse', libelle: 'Adresse', autocomplete: 'street-address', longueur: 255 },
    { nom: 'codePostal', libelle: 'Code postal', autocomplete: 'postal-code', longueur: 5 },
    { nom: 'ville', libelle: 'Ville', autocomplete: 'address-level2', longueur: 100 },
  ];

  constructor() {
    this.service.lire().subscribe({
      next: (compte) => {
        this.afficher(compte);
        this.chargement.set(false);
      },
      error: () => this.chargement.set(false),
    });
  }

  protected choisirCivilite(civilite: Civilite): void {
    this.modifier('civilite', civilite);
  }

  protected saisir(champ: ChampTexte, evenement: Event): void {
    this.modifier(champ, (evenement.target as HTMLInputElement).value);
  }

  protected enregistrer(evenement: Event): void {
    evenement.preventDefault();
    const saisie = this.saisie();
    if (!saisie || this.enCours()) return;
    this.message.set(null);
    this.erreurs.set(erreursCompte(saisie));
    if (Object.keys(this.erreurs()).length > 0) return;

    this.enCours.set(true);
    this.service.enregistrer(aEnregistrer(saisie)).subscribe({
      next: (compte) => {
        this.afficher(compte);
        // AC2 : l'en-tête (et le tableau de bord, relu à son ouverture) montre le nouveau prénom.
        this.espaceClient.identite.set({
          email: this.connexion.emailClient(),
          prenom: compte.prenom,
          nom: compte.nom,
        });
        this.message.set({ succes: true, texte: MESSAGE_ENREGISTRE });
        this.enCours.set(false);
      },
      error: () => {
        this.message.set({ succes: false, texte: MESSAGE_NON_ENREGISTRE });
        this.enCours.set(false);
      },
    });
  }

  /** AC6 : les valeurs enregistrées reviennent, sans erreur ni message. */
  protected annuler(): void {
    const compte = this.compte();
    if (compte) this.afficher(compte);
    this.message.set(null);
  }

  private afficher(compte: Informations): void {
    this.compte.set(compte);
    this.saisie.set(saisieDepuis(compte));
    this.erreurs.set({});
  }

  /** L'erreur d'un champ disparaît dès qu'on le modifie ; le message précédent aussi. */
  private modifier<C extends ChampCompte>(champ: C, valeur: SaisieCompte[C]): void {
    this.saisie.update((saisie) => saisie && { ...saisie, [champ]: valeur });
    this.erreurs.update((erreurs) => {
      const restantes = { ...erreurs };
      delete restantes[champ];
      return restantes;
    });
    this.message.set(null);
  }
}
