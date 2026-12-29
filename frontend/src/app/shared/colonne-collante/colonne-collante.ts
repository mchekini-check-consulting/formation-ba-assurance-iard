import { DestroyRef, Directive, ElementRef, HostListener, afterNextRender, inject, signal } from '@angular/core';

/**
 * Colonne de droite des étapes habitation : elle reste collée (position: sticky dans son scss)
 * seulement si elle tient dans la hauteur de l'écran sous son décalage `top`. Sinon, la classe
 * `colonne-libre` est ajoutée : le scss la remet en position normale et elle défile avec la page,
 * sans barre de défilement à elle et sans que son haut soit coupé.
 */
@Directive({
  selector: '[iardColonneCollante]',
  host: { '[class.colonne-libre]': 'libre()' },
})
export class ColonneCollante {
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  /** Marge laissée sous la colonne quand elle est collée. */
  private static readonly MARGE_BAS = 16;

  protected readonly libre = signal(false);

  constructor() {
    const destroyRef = inject(DestroyRef);
    afterNextRender(() => {
      this.mesurer();
      if (typeof ResizeObserver === 'undefined') return;
      const observateur = new ResizeObserver(() => this.mesurer());
      observateur.observe(this.element);
      destroyRef.onDestroy(() => observateur.disconnect());
    });
  }

  @HostListener('window:resize')
  mesurer(): void {
    const decalage = Number.parseFloat(getComputedStyle(this.element).top) || 0;
    const hauteurDisponible = window.innerHeight - decalage - ColonneCollante.MARGE_BAS;
    this.libre.set(this.element.offsetHeight > hauteurDisponible);
  }
}
