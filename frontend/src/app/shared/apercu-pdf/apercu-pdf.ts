import { DOCUMENT } from '@angular/common';
import {
  Component,
  ElementRef,
  HostListener,
  Renderer2,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';

/**
 * Aperçu PDF réutilisable : masque la barre native du lecteur PDF (#toolbar=0&navpanes=0)
 * et ajoute notre propre barre sombre avec 2 actions (agrandir, télécharger).
 * La modale « En grand » est déplacée dans <body> à l'ouverture pour passer au-dessus
 * de tout (en-tête sticky, bandeau sticky) et occuper 90vw × 90vh.
 */
@Component({
  selector: 'iard-apercu-pdf',
  standalone: true,
  exportAs: 'apercuPdf',
  templateUrl: './apercu-pdf.html',
  styleUrl: './apercu-pdf.scss',
})
export class ApercuPdf {
  private readonly sanitizer = inject(DomSanitizer);
  private readonly renderer = inject(Renderer2);
  private readonly document = inject(DOCUMENT);

  /** URL brute du PDF (http:, /api/..., ou blob:). null → affiche messageVide. */
  readonly urlPdf = input<string | null>(null);
  /** Titre utilisé pour l'iframe, les aria-label et la barre de la modale. */
  readonly titre = input<string>('document');
  /** Texte affiché à la place du PDF quand urlPdf est null. */
  readonly messageVide = input<string>('');

  /** Émis quand l'utilisateur clique sur l'icône téléchargement : au parent de décider l'action. */
  readonly telecharger = output<void>();

  protected readonly modaleOuverte = signal(false);
  private readonly boutonLoupe = viewChild<ElementRef<HTMLButtonElement>>('boutonLoupe');
  private readonly boutonFermer = viewChild<ElementRef<HTMLButtonElement>>('boutonFermer');
  private readonly portailModale = viewChild<ElementRef<HTMLElement>>('portailModale');

  /**
   * URL sanitisée pour l'iframe, avec la barre native masquée.
   * Sécurité : le `bypassSecurityTrustResourceUrl` est appliqué uniquement sur une URL
   * produite par notre propre backend (endpoint PDF) ou par `URL.createObjectURL` sur un
   * blob téléchargé en authentifié via `HttpClient`. Aucune entrée utilisateur n'est injectée.
   */
  protected readonly urlAffichage = computed<SafeResourceUrl | null>(() => {
    const url = this.urlPdf();
    if (!url) return null;
    const fragment = url.includes('#') ? '&toolbar=0&navpanes=0' : '#toolbar=0&navpanes=0';
    return this.sanitizer.bypassSecurityTrustResourceUrl(url + fragment); // NOSONAR : voir commentaire ci-dessus.
  });

  constructor() {
    // Au moment où la modale apparaît, on la déplace dans <body> pour qu'elle passe
    // au-dessus de tout (indépendante des stacking contexts : en-tête, bandeau sticky, aside).
    effect(() => {
      if (this.modaleOuverte()) {
        queueMicrotask(() => {
          const portail = this.portailModale()?.nativeElement;
          if (portail && portail.parentNode !== this.document.body) {
            this.renderer.appendChild(this.document.body, portail);
          }
          this.renderer.setStyle(this.document.body, 'overflow', 'hidden');
          this.boutonFermer()?.nativeElement.focus();
        });
      } else {
        this.renderer.setStyle(this.document.body, 'overflow', '');
      }
    });
  }

  /** Ouvre la modale « En grand » — appelée par la loupe interne ou depuis l'extérieur via #ref="apercuPdf". */
  ouvrirModale(): void {
    if (!this.urlPdf()) return;
    this.modaleOuverte.set(true);
  }

  protected fermerModale(): void {
    this.modaleOuverte.set(false);
    // Le focus revient sur la loupe après fermeture.
    queueMicrotask(() => this.boutonLoupe()?.nativeElement.focus());
  }

  protected demanderTelechargement(): void {
    this.telecharger.emit();
  }

  @HostListener('document:keydown.escape')
  protected echap(): void {
    if (this.modaleOuverte()) this.fermerModale();
  }
}
