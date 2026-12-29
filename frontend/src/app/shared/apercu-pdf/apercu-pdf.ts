import { DOCUMENT } from '@angular/common';
import {
  Component,
  DestroyRef,
  ElementRef,
  HostListener,
  Renderer2,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { PdfOuvert, RenduPdf } from './rendu-pdf';

/** Marge entre la page et le bord du cadre, de chaque côté (pixels). */
const MARGE_PAGE = 12;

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
  /**
   * Habitation : les pages sont dessinées par pdf.js sur toute la largeur du cadre, centrées, avec une
   * marge de 12px ; on fait défiler verticalement pour lire la suite (modale : 900px au plus).
   * Si pdf.js échoue, repli sur le lecteur du navigateur (#view=FitH). Désactivé par défaut (auto inchangé).
   */
  readonly ajusterLargeur = input(false);

  /** Émis quand l'utilisateur clique sur l'icône téléchargement : au parent de décider l'action. */
  readonly telecharger = output<void>();

  protected readonly modaleOuverte = signal(false);
  private readonly boutonLoupe = viewChild<ElementRef<HTMLButtonElement>>('boutonLoupe');
  private readonly boutonFermer = viewChild<ElementRef<HTMLButtonElement>>('boutonFermer');
  private readonly portailModale = viewChild<ElementRef<HTMLElement>>('portailModale');

  // ─── Habitation (ajusterLargeur) : pages dessinées par pdf.js à la largeur exacte du cadre ───
  private readonly rendu = inject(RenduPdf);
  /** PDF ouvert par pdf.js ; null pendant le chargement. */
  protected readonly pdf = signal<PdfOuvert | null>(null);
  /** pdf.js n'a pas pu lire le PDF : on se replie sur le lecteur du navigateur (iframe). */
  protected readonly echecRendu = signal(false);
  protected readonly pages = computed(() => Array.from({ length: this.pdf()?.nombrePages ?? 0 }, (_, i) => i + 1));
  protected readonly dessinPages = computed(() => this.ajusterLargeur() && !this.echecRendu());
  private readonly pagesApercu = viewChild<ElementRef<HTMLElement>>('pagesApercu');
  private readonly pagesModale = viewChild<ElementRef<HTMLElement>>('pagesModale');

  /**
   * URL sanitisée pour l'iframe, avec la barre native masquée.
   * Sécurité : le `bypassSecurityTrustResourceUrl` est appliqué uniquement sur une URL
   * produite par notre propre backend (endpoint PDF) ou par `URL.createObjectURL` sur un
   * blob téléchargé en authentifié via `HttpClient`. Aucune entrée utilisateur n'est injectée.
   */
  protected readonly urlAffichage = computed<SafeResourceUrl | null>(() => {
    const url = this.urlPdf();
    if (!url) return null;
    const parametres = this.ajusterLargeur() ? 'toolbar=0&navpanes=0&view=FitH' : 'toolbar=0&navpanes=0';
    const fragment = (url.includes('#') ? '&' : '#') + parametres;
    return this.sanitizer.bypassSecurityTrustResourceUrl(url + fragment); // NOSONAR : voir commentaire ci-dessus.
  });

  constructor() {
    // Habitation : ouvre le PDF avec pdf.js à chaque nouvelle URL (changement de formule, d'options…).
    // L'ancien PDF reste affiché jusqu'à ce que le nouveau soit prêt (pas de clignotement).
    effect((onCleanup) => {
      const url = this.urlPdf();
      if (!url || !this.ajusterLargeur()) {
        untracked(() => this.remplacerPdf(null));
        return;
      }
      let annule = false;
      untracked(() => this.echecRendu.set(false));
      this.rendu.ouvrir(url).then(
        (pdf) => (annule ? pdf.fermer() : this.remplacerPdf(pdf)),
        () => {
          if (!annule) this.echecRendu.set(true);
        },
      );
      onCleanup(() => (annule = true));
    });
    inject(DestroyRef).onDestroy(() => this.remplacerPdf(null));

    // Redessine les pages quand le cadre prend sa vraie largeur (ouverture de la modale) ou en change (fenêtre).
    effect((onCleanup) => this.suivreLargeur(this.pagesApercu()?.nativeElement, onCleanup));
    effect((onCleanup) => this.suivreLargeur(this.pagesModale()?.nativeElement, onCleanup));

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

  private remplacerPdf(pdf: PdfOuvert | null): void {
    const ancien = this.pdf();
    if (ancien === pdf) return;
    this.pdf.set(pdf);
    ancien?.fermer();
  }

  /**
   * Dessine chaque page à la largeur réelle du cadre moins 2 × 12px, et recommence quand cette largeur change.
   * Le ResizeObserver se déclenche une première fois dès que le cadre est mis en page (donc, pour la modale,
   * après son déplacement dans <body>) : l'échelle n'est jamais calculée sur une largeur provisoire.
   */
  private suivreLargeur(conteneur: HTMLElement | undefined, onCleanup: (nettoyer: () => void) => void): void {
    const pdf = this.pdf();
    if (!conteneur || !pdf) return;
    let largeurDessinee = -1;
    const dessiner = (): void => {
      const largeur = conteneur.clientWidth - 2 * MARGE_PAGE;
      if (largeur <= 0 || largeur === largeurDessinee) return;
      largeurDessinee = largeur;
      const ratio = this.document.defaultView?.devicePixelRatio || 1;
      conteneur.querySelectorAll('canvas').forEach((canvas, i) => {
        pdf.dessiner(i + 1, canvas, largeur, ratio).catch(() => this.echecRendu.set(true));
      });
    };
    if (typeof ResizeObserver === 'undefined') {
      queueMicrotask(dessiner);
      return;
    }
    const observateur = new ResizeObserver(() => dessiner());
    observateur.observe(conteneur);
    onCleanup(() => observateur.disconnect());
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
