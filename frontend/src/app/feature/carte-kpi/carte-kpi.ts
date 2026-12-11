import { Component, input } from '@angular/core';

/** Refonte : tuile d'indicateur du tableau de bord. `plein` : tuile rouge (l'indicateur principal), sinon blanche. */
@Component({
  selector: 'iard-carte-kpi',
  template: `
    <div class="kpi" [class.kpi--plein]="plein()">
      <span class="kpi__libelle">{{ libelle() }}</span>
      <span class="kpi__valeur serif">{{ valeur() }}</span>
      @if (detail()) {
        <span class="kpi__detail">{{ detail() }}</span>
      }
    </div>
  `,
  styles: `
    :host {
      display: block;
    }

    .kpi {
      box-sizing: border-box;
      height: 100%;
      padding: 12px 18px;
      border-radius: var(--rayon-carte);
      background: #fff;
      color: var(--texte);
      box-shadow: 0 2px 12px rgb(35 24 22 / 8%);
      display: flex;
      flex-direction: column;
      gap: 2px;
      min-width: 0;

      &--plein {
        background: var(--rouge);
        color: #fff;
        box-shadow: none;
      }

      // Libellé, valeur et détail : une ligne chacun (tronqués si trop longs).
      &__libelle,
      &__detail {
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
      }

      &__libelle {
        font-size: 14px;
        font-weight: 600;
      }

      &__valeur {
        font-size: 28px;
        line-height: 1.1;
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
        font-weight: 600;
      }

      &__detail {
        font-size: 13px;
        color: var(--texte-doux);
      }

      &--plein &__detail {
        color: #fff;
      }

      // Petit écran (cartes sur 2 colonnes) : valeur plus petite, libellé et détail peuvent passer à la ligne.
      @media (width < 700px) {
        padding: 12px 14px;

        &__valeur {
          font-size: 22px;
        }

        &__libelle,
        &__detail {
          white-space: normal;
        }
      }
    }
  `,
})
export class CarteKpi {
  readonly libelle = input.required<string>();
  readonly valeur = input.required<string>();
  readonly detail = input<string>('');
  readonly plein = input(false);
}
