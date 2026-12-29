import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ApercuPdf } from './apercu-pdf';
import { RenduPdf } from './rendu-pdf';

interface FauxPdf {
  nombrePages: number;
  dessiner: ReturnType<typeof vi.fn>;
  fermer: ReturnType<typeof vi.fn>;
}

const fauxPdf = (nombrePages: number): FauxPdf => ({
  nombrePages,
  dessiner: vi.fn(() => Promise.resolve()),
  fermer: vi.fn(),
});

/** Remplace ResizeObserver : le test décide quand le cadre « change de taille ». */
class FauxObservateur {
  static instances: FauxObservateur[] = [];
  cibles: Element[] = [];
  constructor(private readonly rappel: () => void) {
    FauxObservateur.instances.push(this);
  }
  observe(cible: Element): void {
    this.cibles.push(cible);
  }
  disconnect(): void {
    this.cibles = [];
  }
  declencher(): void {
    this.rappel();
  }
}

const declencher = (cible: Element): void =>
  FauxObservateur.instances.filter((o) => o.cibles.includes(cible)).forEach((o) => o.declencher());

const largeur = (element: HTMLElement, valeur: number): void => {
  Object.defineProperty(element, 'clientWidth', { configurable: true, value: valeur });
};

const racineApercu = (fixture: ComponentFixture<ApercuPdf>): HTMLElement =>
  (fixture.nativeElement as HTMLElement).querySelector('.apercu-pdf')!;

describe('ApercuPdf', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [ApercuPdf] });
    document.body.style.overflow = '';
    document.body.querySelectorAll('.apercu-pdf__portail').forEach((el) => el.remove());
  });

  afterEach(() => {
    document.body.style.overflow = '';
    document.body.querySelectorAll('.apercu-pdf__portail').forEach((el) => el.remove());
  });

  it("affiche le message quand l'URL est absente", () => {
    const fixture = TestBed.createComponent(ApercuPdf);
    fixture.componentRef.setInput('messageVide', 'PDF indisponible');
    fixture.detectChanges();
    const racine = fixture.nativeElement as HTMLElement;

    expect(racine.querySelector('.apercu-pdf__message')?.textContent).toBe('PDF indisponible');
    expect(racine.querySelector('iframe')).toBeNull();
    expect(racine.querySelector('.apercu-pdf__toolbar')).toBeNull();
  });

  it("affiche l'iframe et la toolbar quand l'URL est fournie", () => {
    const fixture = TestBed.createComponent(ApercuPdf);
    fixture.componentRef.setInput('urlPdf', 'blob:https://local/abc');
    fixture.componentRef.setInput('titre', 'votre devis');
    fixture.detectChanges();
    const racine = fixture.nativeElement as HTMLElement;

    expect(racine.querySelector('iframe')).not.toBeNull();
    expect(racine.querySelector('.apercu-pdf__toolbar')).not.toBeNull();
    expect(racine.querySelectorAll('.apercu-pdf__toolbar-bouton').length).toBe(2);
  });

  it("ajoute #toolbar=0&navpanes=0 à l'URL passée à l'iframe", () => {
    const fixture = TestBed.createComponent(ApercuPdf);
    fixture.componentRef.setInput('urlPdf', 'blob:https://local/abc');
    fixture.detectChanges();
    const iframe = (fixture.nativeElement as HTMLElement).querySelector('iframe')!;

    expect(iframe.getAttribute('src') ?? '').toContain('toolbar=0');
    expect(iframe.getAttribute('src') ?? '').toContain('navpanes=0');
    expect(iframe.getAttribute('src') ?? '').not.toContain('view=FitH');
    expect(racineApercu(fixture).classList.contains('apercu-pdf--largeur')).toBe(false);
  });

  describe('ajusterLargeur (habitation) : pages dessinées par pdf.js', () => {
    let pdfs: Record<string, FauxPdf>;
    let ouvrir: ReturnType<typeof vi.fn>;

    const creer = (url = 'blob:https://local/abc'): ComponentFixture<ApercuPdf> => {
      const fixture = TestBed.createComponent(ApercuPdf);
      fixture.componentRef.setInput('urlPdf', url);
      fixture.componentRef.setInput('ajusterLargeur', true);
      fixture.componentRef.setInput('titre', 'Votre devis');
      fixture.detectChanges();
      return fixture;
    };

    /** Laisse pdf.js « répondre », puis met l'écran à jour. */
    const attendre = async (fixture: ComponentFixture<ApercuPdf>): Promise<void> => {
      await new Promise((fin) => setTimeout(fin));
      fixture.detectChanges();
    };

    beforeEach(() => {
      FauxObservateur.instances = [];
      vi.stubGlobal('ResizeObserver', FauxObservateur);
      pdfs = { 'blob:https://local/abc': fauxPdf(2), 'blob:https://local/def': fauxPdf(1) };
      ouvrir = vi.fn((url: string) => (pdfs[url] ? Promise.resolve(pdfs[url]) : Promise.reject(new Error('illisible'))));
      TestBed.overrideProvider(RenduPdf, { useValue: { ouvrir } });
    });

    afterEach(() => vi.unstubAllGlobals());

    it('dessine chaque page sur toute la largeur du cadre moins 2 × 12px, sans iframe', async () => {
      const fixture = creer();
      await attendre(fixture);
      const pages = (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>('.apercu-pdf__pages')!;

      expect(ouvrir).toHaveBeenCalledWith('blob:https://local/abc');
      expect((fixture.nativeElement as HTMLElement).querySelector('iframe')).toBeNull();
      expect(pages.querySelectorAll('canvas').length).toBe(2);
      expect(racineApercu(fixture).classList.contains('apercu-pdf--largeur')).toBe(true);

      largeur(pages, 324);
      declencher(pages);

      const pdf = pdfs['blob:https://local/abc'];
      expect(pdf.dessiner).toHaveBeenCalledTimes(2);
      expect(pdf.dessiner).toHaveBeenCalledWith(1, pages.querySelectorAll('canvas')[0], 300, window.devicePixelRatio || 1);
      expect(pdf.dessiner).toHaveBeenCalledWith(2, pages.querySelectorAll('canvas')[1], 300, window.devicePixelRatio || 1);
    });

    it('redessine quand la largeur change (fenêtre redimensionnée), pas quand elle reste la même', async () => {
      const fixture = creer();
      await attendre(fixture);
      const pages = (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>('.apercu-pdf__pages')!;
      const pdf = pdfs['blob:https://local/abc'];

      largeur(pages, 0);
      declencher(pages);
      expect(pdf.dessiner).not.toHaveBeenCalled();

      largeur(pages, 324);
      declencher(pages);
      declencher(pages);
      largeur(pages, 524);
      declencher(pages);

      expect(pdf.dessiner).toHaveBeenCalledTimes(4);
      expect(pdf.dessiner).toHaveBeenLastCalledWith(2, expect.anything(), 500, expect.any(Number));
    });

    it('dans la modale, dessine les pages à la largeur de la colonne (900px au plus) une fois ouverte', async () => {
      const fixture = creer();
      await attendre(fixture);
      fixture.componentInstance.ouvrirModale();
      fixture.detectChanges();
      await attendre(fixture);
      const colonne = document.body.querySelector<HTMLElement>('.apercu-pdf__modale-colonne')!;

      expect(colonne.parentElement?.classList.contains('apercu-pdf__modale-defilement')).toBe(true);
      expect(colonne.querySelectorAll('canvas').length).toBe(2);
      expect(document.body.querySelector('.apercu-pdf__modale-pdf')).toBeNull();

      largeur(colonne, 900);
      declencher(colonne);

      expect(pdfs['blob:https://local/abc'].dessiner).toHaveBeenCalledWith(1, colonne.querySelector('canvas'), 876, expect.any(Number));
    });

    it('garde l’ancien PDF affiché jusqu’à ce que le nouveau soit prêt, puis le ferme', async () => {
      const fixture = creer();
      await attendre(fixture);
      fixture.componentRef.setInput('urlPdf', 'blob:https://local/def');
      fixture.detectChanges();

      expect((fixture.nativeElement as HTMLElement).querySelectorAll('canvas').length).toBe(2);
      expect(pdfs['blob:https://local/abc'].fermer).not.toHaveBeenCalled();

      await attendre(fixture);

      expect((fixture.nativeElement as HTMLElement).querySelectorAll('canvas').length).toBe(1);
      expect(pdfs['blob:https://local/abc'].fermer).toHaveBeenCalled();
    });

    it('ferme un PDF arrivé trop tard (l’URL a changé entre-temps)', async () => {
      const fixture = creer();
      fixture.componentRef.setInput('urlPdf', 'blob:https://local/def');
      fixture.detectChanges();
      await attendre(fixture);

      expect(pdfs['blob:https://local/abc'].fermer).toHaveBeenCalled();
      expect((fixture.nativeElement as HTMLElement).querySelectorAll('canvas').length).toBe(1);
    });

    it('ferme le PDF quand l’URL disparaît ou que la visionneuse est détruite', async () => {
      const fixture = creer();
      await attendre(fixture);
      fixture.componentRef.setInput('urlPdf', null);
      fixture.detectChanges();
      expect(pdfs['blob:https://local/abc'].fermer).toHaveBeenCalledTimes(1);

      fixture.componentRef.setInput('urlPdf', 'blob:https://local/def');
      fixture.detectChanges();
      await attendre(fixture);
      fixture.destroy();
      expect(pdfs['blob:https://local/def'].fermer).toHaveBeenCalledTimes(1);
    });

    it('si pdf.js ne peut pas lire le PDF, repli sur le lecteur du navigateur ajusté à la largeur (view=FitH)', async () => {
      const fixture = creer('blob:https://local/illisible#page=1');
      await attendre(fixture);
      const iframe = (fixture.nativeElement as HTMLElement).querySelector('iframe')!;

      expect(iframe.getAttribute('src')).toBe('blob:https://local/illisible#page=1&toolbar=0&navpanes=0&view=FitH');
      expect((fixture.nativeElement as HTMLElement).querySelector('.apercu-pdf__pages')).toBeNull();
    });

    it('si le dessin d’une page échoue, repli sur le lecteur du navigateur', async () => {
      pdfs['blob:https://local/abc'].dessiner.mockRejectedValue(new Error('rendu'));
      const fixture = creer();
      await attendre(fixture);
      const pages = (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>('.apercu-pdf__pages')!;
      largeur(pages, 324);
      declencher(pages);
      await attendre(fixture);

      expect((fixture.nativeElement as HTMLElement).querySelector('iframe')).not.toBeNull();
    });

    it('sans ResizeObserver (ancien navigateur), dessine quand même les pages', async () => {
      vi.stubGlobal('ResizeObserver', undefined);
      const proto = Object.getOwnPropertyDescriptor(Element.prototype, 'clientWidth')!;
      Object.defineProperty(Element.prototype, 'clientWidth', { configurable: true, get: () => 324 });
      try {
        const fixture = creer();
        await attendre(fixture);
        await attendre(fixture);

        expect(pdfs['blob:https://local/abc'].dessiner).toHaveBeenCalledWith(1, expect.anything(), 300, expect.any(Number));
      } finally {
        Object.defineProperty(Element.prototype, 'clientWidth', proto);
      }
    });
  });

  it("émet l'événement « telecharger » quand on clique sur l'icône de téléchargement", () => {
    const fixture = TestBed.createComponent(ApercuPdf);
    fixture.componentRef.setInput('urlPdf', 'blob:https://local/abc');
    fixture.detectChanges();
    let emis = 0;
    fixture.componentInstance.telecharger.subscribe(() => emis++);

    const boutonTelecharger = (fixture.nativeElement as HTMLElement)
      .querySelectorAll<HTMLButtonElement>('.apercu-pdf__toolbar-bouton')[1];
    boutonTelecharger.click();

    expect(emis).toBe(1);
  });

  it("ouvre la modale au clic sur la loupe et la ferme via Échap", async () => {
    const fixture = TestBed.createComponent(ApercuPdf);
    fixture.componentRef.setInput('urlPdf', 'blob:https://local/abc');
    fixture.componentRef.setInput('titre', 'votre contrat');
    fixture.detectChanges();

    const loupe = (fixture.nativeElement as HTMLElement)
      .querySelector<HTMLButtonElement>('.apercu-pdf__toolbar-bouton')!;
    loupe.click();
    fixture.detectChanges();
    await Promise.resolve();

    expect(document.querySelector('.apercu-pdf__modale')).not.toBeNull();

    // Échap ferme la modale.
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    fixture.detectChanges();

    expect(document.querySelector('.apercu-pdf__modale')).toBeNull();
  });

  it("n'ouvre pas la modale quand urlPdf est null", () => {
    const fixture = TestBed.createComponent(ApercuPdf);
    fixture.detectChanges();

    fixture.componentInstance.ouvrirModale();
    fixture.detectChanges();

    expect(document.querySelector('.apercu-pdf__modale')).toBeNull();
  });
});
