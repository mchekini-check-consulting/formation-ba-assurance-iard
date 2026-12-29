import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';

/** Un PDF ouvert par pdf.js : on peut dessiner chacune de ses pages dans un canvas. */
export interface PdfOuvert {
  readonly nombrePages: number;
  /**
   * Dessine la page `numero` (à partir de 1) dans `canvas`, à la largeur `largeurCss` (pixels CSS).
   * `ratio` = devicePixelRatio : le canvas a plus de pixels que sa taille affichée, pour un texte net.
   */
  dessiner(numero: number, canvas: HTMLCanvasElement, largeurCss: number, ratio: number): Promise<void>;
  fermer(): void;
}

type BibliothequePdf = typeof import('pdfjs-dist');

/** Fichier copié par angular.json (assets) depuis node_modules/pdfjs-dist/build. */
const FICHIER_WORKER = 'pdfjs/pdf.worker.min.mjs';

/**
 * Enveloppe de pdf.js (pdfjs-dist), chargé à la demande pour ne pas alourdir le premier chargement de l'app.
 * Isolée dans un service pour que les tests des écrans puissent la remplacer.
 */
@Injectable({ providedIn: 'root' })
export class RenduPdf {
  private readonly document = inject(DOCUMENT);
  private bibliotheque: Promise<BibliothequePdf> | null = null;

  async ouvrir(url: string): Promise<PdfOuvert> {
    const pdfjs = await this.charger();
    const chargement = pdfjs.getDocument({ url });
    const document = await chargement.promise;
    const rendus = new Map<HTMLCanvasElement, { cancel(): void }>();

    return {
      nombrePages: document.numPages,
      dessiner: async (numero, canvas, largeurCss, ratio) => {
        rendus.get(canvas)?.cancel();
        const page = await document.getPage(numero);
        const echelle = largeurCss / page.getViewport({ scale: 1 }).width;
        const vue = page.getViewport({ scale: echelle * ratio });
        canvas.width = Math.floor(vue.width);
        canvas.height = Math.floor(vue.height);
        canvas.style.width = `${Math.floor(largeurCss)}px`;
        canvas.style.height = `${Math.floor(vue.height / ratio)}px`;
        const tache = page.render({ canvas, viewport: vue });
        rendus.set(canvas, tache);
        try {
          await tache.promise;
        } catch (erreur) {
          // Un rendu remplacé par un plus récent (redimensionnement) est annulé : ce n'est pas une erreur.
          if ((erreur as { name?: string })?.name !== 'RenderingCancelledException') throw erreur;
        } finally {
          if (rendus.get(canvas) === tache) rendus.delete(canvas);
        }
      },
      fermer: () => {
        rendus.forEach((tache) => tache.cancel());
        rendus.clear();
        void chargement.destroy();
      },
    };
  }

  private charger(): Promise<BibliothequePdf> {
    this.bibliotheque ??= this.importer().then((pdfjs) => {
      pdfjs.GlobalWorkerOptions.workerSrc = new URL(FICHIER_WORKER, this.document.baseURI).href;
      return pdfjs;
    });
    return this.bibliotheque;
  }

  /** Chargement à la demande de pdf.js (remplacé dans les tests). */
  protected importer(): Promise<BibliothequePdf> {
    return import('pdfjs-dist');
  }
}
