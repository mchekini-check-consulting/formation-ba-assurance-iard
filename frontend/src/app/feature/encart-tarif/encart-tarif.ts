import { Component, computed, input } from '@angular/core';
import { FORMULES, formaterPrix } from '../../core/model/recommandation';
import { PrixFormule } from '../../core/model/tarif';
import { ColonneCollante } from '../../shared/colonne-collante/colonne-collante';

/**
 * Encart « Votre tarif » du parcours habitation (étapes 1 et 2), même bloc que l'étape 1.4 auto :
 * icône étiquette + « Votre tarif », la formule, « dès » + prix mensuel, « Estimation mise à jour
 * en temps réel ». Colonne d'environ 380px, collée au défilement.
 * Affichage seul : l'écran qui l'utilise fournit le prix « dès » (ou null) et l'état du calcul.
 * Un contenu projeté (message complémentaire) s'affiche sous le prix.
 */
@Component({
  selector: 'iard-encart-tarif',
  imports: [ColonneCollante],
  styleUrl: './encart-tarif.scss',
  templateUrl: './encart-tarif.html',
})
export class EncartTarif {
  readonly prix = input.required<PrixFormule | null>();
  readonly calculEnCours = input(false);

  protected readonly formaterPrix = formaterPrix;
  protected readonly formule = computed(() => FORMULES[this.prix()?.formule ?? 'essentielle'].nom);
}
