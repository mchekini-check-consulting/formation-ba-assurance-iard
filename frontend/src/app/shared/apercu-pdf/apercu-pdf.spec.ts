import { TestBed } from '@angular/core/testing';
import { ApercuPdf } from './apercu-pdf';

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
