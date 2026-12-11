import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ContratResume, LIBELLES_PRODUIT, libelleFormule } from '../../core/model/contrat';
import { formaterDate } from '../../core/model/devis-enregistre';
import { formaterNomPropre } from '../../core/model/identite';
import { formaterPrix } from '../../core/model/recommandation';
import { BadgeStatut } from '../badge-statut/badge-statut';
import { TextePlaque } from '../texte-plaque/texte-plaque';

const ICONE_HABITATION = 'M3 11l9-8 9 8 M5 10v10h14V10 M10 20v-6h4v6';
const ICONE_AUTO = 'M5 16l1.5-5.5A2 2 0 018.4 9h7.2a2 2 0 011.9 1.5L19 16 M3 16h18v3H3z M7 19v1.5 M17 19v1.5';

/**
 * Refonte : un contrat sur une ligne (icône du type, bien assuré, formule et numéro, statut, prix mensuel).
 * Sert de choix dans la liste « Mes contrats » : un bouton, `aria-pressed` et une coche indiquent la ligne ouverte
 * (jamais la couleur seule). Aucune action ici : les actions sont dans l'aperçu à droite.
 */
@Component({
  selector: 'iard-ligne-contrat',
  imports: [BadgeStatut, TextePlaque, NgTemplateOutlet, RouterLink],
  templateUrl: './ligne-contrat.html',
  styleUrl: './ligne-contrat.scss',
})
export class LigneContrat {
  readonly contrat = input.required<ContratResume>();
  readonly selectionne = input(false);
  /** Si renseignée, la ligne est un lien vers cette adresse (tableau de bord) au lieu d'un bouton de choix. */
  readonly adresse = input<string | null>(null);
  readonly choisir = output<ContratResume>();

  protected readonly titre = computed(() => {
    const c = this.contrat();
    if (c.produit === 'HABITATION' && (c.typeLogement || c.ville)) {
      return [formaterNomPropre(c.typeLogement), c.ville].filter(Boolean).join(' · ');
    }
    return c.bienAssure ?? `Contrat ${c.numero}`;
  });
  protected readonly icone = computed(() => (this.contrat().produit === 'AUTO' ? ICONE_AUTO : ICONE_HABITATION));
  protected readonly LIBELLES_PRODUIT = LIBELLES_PRODUIT;
  protected readonly libelleFormule = libelleFormule;
  protected readonly formaterPrix = formaterPrix;
  protected readonly formaterDate = formaterDate;
}
