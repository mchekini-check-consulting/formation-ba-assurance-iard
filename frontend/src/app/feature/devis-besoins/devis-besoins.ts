import { Component, computed, inject, signal } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import {
  Recommandation,
  ReponsesBesoins,
  depassePlafondSerenite,
  reponsesCompletes,
} from '../../core/model/recommandation';
import { DevisService } from '../../core/service/devis.service';
import { RecommandationService } from '../../core/service/recommandation.service';
import { PrixFormule, recommandationDe } from '../../core/model/tarif';
import { TarifService } from '../../core/service/tarif.service';
import { DevisEntete } from '../devis-entete/devis-entete';
import { EncartTarif } from '../encart-tarif/encart-tarif';

type CleChoix = Exclude<keyof ReponsesBesoins, 'valeurContenu'>;

interface QuestionChoix {
  cle: CleChoix;
  libelle: string;
  aide: string;
  choix: { valeur: boolean | string; libelle: string }[];
}

const OUI_NON = [
  { valeur: true, libelle: 'Oui' },
  { valeur: false, libelle: 'Non' },
];

@Component({
  selector: 'iard-devis-besoins',
  imports: [DevisEntete, EncartTarif, NgTemplateOutlet, RouterLink],
  styleUrls: ['../devis-logement/devis-logement.scss', './devis-besoins.scss'],
  templateUrl: './devis-besoins.html',
})
export class DevisBesoins {
  private readonly devis = inject(DevisService);
  private readonly recommandationService = inject(RecommandationService);
  private readonly tarifService = inject(TarifService);
  private readonly router = inject(Router);

  protected readonly questions: QuestionChoix[] = [
    {
      cle: 'objetsValeur',
      libelle: 'Possédez-vous des objets de valeur ?',
      aide: "Bijoux, œuvres d'art, collections…",
      choix: OUI_NON,
    },
    {
      cle: 'appareilsCouteux',
      libelle: 'Possédez-vous des appareils coûteux ?',
      aide: 'Ordinateur, télévision, matériel photo…',
      choix: OUI_NON,
    },
    {
      cle: 'remboursement',
      libelle: 'Comment souhaitez-vous être remboursé ?',
      aide: "Vétusté déduite : le remboursement tient compte de l'usure du bien.",
      choix: [
        { valeur: 'neuf', libelle: 'À neuf' },
        { valeur: 'vetuste', libelle: 'Vétusté déduite' },
      ],
    },
    {
      cle: 'assistance',
      libelle: 'Souhaitez-vous une assistance dépannage ?',
      aide: 'Serrurier, plombier ou électricien en cas d’urgence.',
      choix: OUI_NON,
    },
    {
      cle: 'litiges',
      libelle: 'Souhaitez-vous être accompagné en cas de litige ?',
      aide: 'Avec un voisin, un propriétaire ou un artisan, par exemple.',
      choix: OUI_NON,
    },
    {
      cle: 'priorite',
      libelle: 'Quelle est votre priorité ?',
      aide: 'Votre réponse oriente notre conseil.',
      choix: [
        { valeur: 'prix', libelle: 'Le prix' },
        { valeur: 'equilibre', libelle: "L'équilibre" },
        { valeur: 'protection', libelle: 'La protection la plus large' },
      ],
    },
  ];

  // Deux cartes : « Vos biens » (2 premières questions) et « Vos préférences » (les suivantes)
  protected readonly questionsBiens = this.questions.slice(0, 2);
  protected readonly questionsPreferences = this.questions.slice(2);
  /** Montants repères proposés à côté du champ « valeur du contenu » : un clic remplit le champ. */
  protected readonly reperes = [10_000, 20_000, 35_000];

  protected readonly reponses = this.devis.besoins;
  protected readonly envoi = signal(false);
  protected readonly erreur = signal(false);
  protected readonly motifRefus = signal<string | null>(null);

  protected readonly valeurContenu = computed(() => this.reponses().valeurContenu?.toString() ?? '');
  protected readonly complet = computed(() => reponsesCompletes(this.reponses()));
  protected readonly depassePlafond = computed(() => depassePlafondSerenite(this.reponses()));

  // Encart « Votre tarif » : même composant et même source que l'étape 1 (tarif calculé à l'étape 1)
  protected readonly prixDes = computed<PrixFormule | null>(() => {
    const tarif = this.devis.tarif();
    return tarif?.tarifable && tarif.prix?.length ? tarif.prix[0] : null;
  });

  protected formaterMontant(montant: number): string {
    return montant.toLocaleString('fr-FR').replace(/\s/g, ' ');
  }

  protected estChoisi(cle: CleChoix, valeur: boolean | string): boolean {
    return this.reponses()[cle] === valeur;
  }

  protected choisirRepere(montant: number): void {
    this.repondre({ valeurContenu: montant });
  }

  protected saisirContenu(e: Event): void {
    const champ = e.target as HTMLInputElement;
    const valeur = champ.value.replace(/\D/g, '').slice(0, 7);
    champ.value = valeur;
    this.repondre({ valeurContenu: valeur === '' ? null : Number(valeur) });
  }

  protected choisir(cle: CleChoix, valeur: boolean | string): void {
    this.repondre({ [cle]: valeur });
  }

  protected voirRecommandation(e: Event): void {
    e.preventDefault();
    if (!this.complet() || this.envoi()) return;
    if (this.devis.reference()) {
      void this.router.navigate(['/devis/formule']);
      return;
    }

    this.envoi.set(true);
    this.erreur.set(false);
    this.motifRefus.set(null);
    this.tarifService.estimer({ logement: this.devis.logement(), besoins: this.reponses() }).subscribe((tarif) => {
      const recommandation = tarif && recommandationDe(tarif);
      if (tarif && !tarif.tarifable) {
        this.envoi.set(false);
        this.motifRefus.set(tarif.motif ?? '');
      } else if (!tarif || !recommandation) {
        this.echec();
      } else {
        this.devis.tarif.set(tarif);
        this.enregistrerRecommandation(recommandation);
      }
    });
  }

  private enregistrerRecommandation(recommandation: Recommandation): void {
    this.recommandationService.enregistrer(this.reponses(), recommandation).subscribe((reference) => {
      if (reference === null) {
        this.echec();
        return;
      }
      this.envoi.set(false);
      this.devis.validerRecommandation(reference, recommandation);
      void this.router.navigate(['/devis/formule']);
    });
  }

  private echec(): void {
    this.envoi.set(false);
    this.erreur.set(true);
  }

  private repondre(reponse: Partial<ReponsesBesoins>): void {
    this.erreur.set(false);
    this.motifRefus.set(null);
    this.devis.mettreAJourBesoins(reponse);
  }
}
