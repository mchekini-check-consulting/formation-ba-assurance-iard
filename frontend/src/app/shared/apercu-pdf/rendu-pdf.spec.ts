import { TestBed } from '@angular/core/testing';
import { RenduPdf } from './rendu-pdf';

/** Fausse page pdf.js : 600 × 800 à l'échelle 1. */
const faussePage = () => ({
  getViewport: vi.fn(({ scale }: { scale: number }) => ({ width: 600 * scale, height: 800 * scale })),
  render: vi.fn(() => ({ promise: Promise.resolve(), cancel: vi.fn() })),
});

describe('RenduPdf', () => {
  let service: RenduPdf;
  let page: ReturnType<typeof faussePage>;
  let destroy: ReturnType<typeof vi.fn>;
  let bibliotheque: {
    GlobalWorkerOptions: { workerSrc: string };
    getDocument: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    page = faussePage();
    destroy = vi.fn(() => Promise.resolve());
    bibliotheque = {
      GlobalWorkerOptions: { workerSrc: '' },
      getDocument: vi.fn(() => ({
        promise: Promise.resolve({ numPages: 3, getPage: vi.fn(() => Promise.resolve(page)) }),
        destroy,
      })),
    };
    service = TestBed.inject(RenduPdf);
    vi.spyOn(service as unknown as { importer: () => Promise<unknown> }, 'importer').mockResolvedValue(bibliotheque);
  });

  it('ouvre le PDF avec pdf.js et indique le worker copié dans pdfjs/', async () => {
    const pdf = await service.ouvrir('blob:local/1');

    expect(bibliotheque.getDocument).toHaveBeenCalledWith({ url: 'blob:local/1' });
    expect(bibliotheque.GlobalWorkerOptions.workerSrc).toMatch(/\/pdfjs\/pdf\.worker\.min\.mjs$/);
    expect(pdf.nombrePages).toBe(3);
  });

  it('ne charge pdf.js qu’une seule fois', async () => {
    await service.ouvrir('blob:local/1');
    await service.ouvrir('blob:local/2');

    expect((service as unknown as { importer: ReturnType<typeof vi.fn> }).importer).toHaveBeenCalledTimes(1);
  });

  it('dessine la page à la largeur demandée, avec plus de pixels pour un écran haute densité', async () => {
    const pdf = await service.ouvrir('blob:local/1');
    const canvas = document.createElement('canvas');

    await pdf.dessiner(1, canvas, 300, 2);

    // Échelle = 300 / 600 = 0,5, puis × 2 pour la densité de l'écran.
    expect(page.getViewport).toHaveBeenLastCalledWith({ scale: 1 });
    expect(canvas.width).toBe(600);
    expect(canvas.height).toBe(800);
    expect(canvas.style.width).toBe('300px');
    expect(canvas.style.height).toBe('400px');
    expect(page.render).toHaveBeenCalledWith({ canvas, viewport: { width: 600, height: 800 } });
  });

  it('annule le rendu précédent d’un même canvas quand on redessine', async () => {
    let terminer!: () => void;
    const premiere = { promise: new Promise<void>((fin) => (terminer = fin)), cancel: vi.fn() };
    page.render.mockReturnValueOnce(premiere);
    const pdf = await service.ouvrir('blob:local/1');
    const canvas = document.createElement('canvas');

    const enCours = pdf.dessiner(1, canvas, 300, 1);
    await new Promise((fin) => setTimeout(fin));
    await pdf.dessiner(1, canvas, 400, 1);
    terminer();
    await enCours;

    expect(premiere.cancel).toHaveBeenCalled();
  });

  it('un rendu annulé n’est pas une erreur, une autre erreur remonte', async () => {
    const pdf = await service.ouvrir('blob:local/1');
    const annulation = Object.assign(new Error('annulé'), { name: 'RenderingCancelledException' });
    page.render.mockReturnValueOnce({ promise: Promise.reject(annulation), cancel: vi.fn() });
    await expect(pdf.dessiner(1, document.createElement('canvas'), 300, 1)).resolves.toBeUndefined();

    page.render.mockReturnValueOnce({ promise: Promise.reject(new Error('cassé')), cancel: vi.fn() });
    await expect(pdf.dessiner(1, document.createElement('canvas'), 300, 1)).rejects.toThrow('cassé');
  });

  it('fermer annule les rendus en cours et libère le document', async () => {
    const enCours = { promise: new Promise<void>(() => undefined), cancel: vi.fn() };
    page.render.mockReturnValueOnce(enCours);
    const pdf = await service.ouvrir('blob:local/1');
    void pdf.dessiner(1, document.createElement('canvas'), 300, 1);
    await new Promise((fin) => setTimeout(fin));

    pdf.fermer();

    expect(enCours.cancel).toHaveBeenCalled();
    expect(destroy).toHaveBeenCalled();
  });
});
