import { isPlatformBrowser } from '@angular/common';
import { Component, DestroyRef, PLATFORM_ID, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'iard-devis-entete',
  imports: [RouterLink],
  styleUrl: './devis-entete.scss',
  templateUrl: './devis-entete.html',
})
export class DevisEntete {
  readonly etape = input.required<number>();
  /** Titre de l'écran affiché dans le bandeau (avec le fil d'Ariane) ; sans titre, le bandeau ne montre que les étapes. */
  readonly titre = input<string>();

  protected readonly etapes = ['Mon logement', 'Mes besoins', 'Ma formule', 'Mes informations', 'Paiement', 'Mon contrat'];

  /** Bandeau compact au défilement : mêmes seuils que le parcours auto. */
  protected readonly compact = signal(false);

  constructor() {
    if (!isPlatformBrowser(inject(PLATFORM_ID))) return;

    let planifie = false;
    const majCompact = (): void => {
      planifie = false;
      const y = window.scrollY;
      const peutDefiler = document.documentElement.scrollHeight - window.innerHeight > 180;
      if (this.compact()) {
        if (y <= 4) this.compact.set(false);
      } else if (y > 24 && peutDefiler) {
        this.compact.set(true);
      }
    };
    const surDefilement = (): void => {
      if (!planifie) {
        planifie = true;
        requestAnimationFrame(majCompact);
      }
    };
    window.addEventListener('scroll', surDefilement, { passive: true });
    inject(DestroyRef).onDestroy(() => window.removeEventListener('scroll', surDefilement));
  }
}
