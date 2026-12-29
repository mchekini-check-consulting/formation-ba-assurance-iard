import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { DevisEntete } from './devis-entete';

describe('DevisEntete', () => {
  let fixture: ComponentFixture<DevisEntete>;
  let page: HTMLElement;

  const creer = (etape: number, titre?: string): void => {
    fixture = TestBed.createComponent(DevisEntete);
    fixture.componentRef.setInput('etape', etape);
    if (titre) fixture.componentRef.setInput('titre', titre);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
  };

  const defiler = (y: number, hauteurPage = 2000): void => {
    Object.defineProperty(window, 'scrollY', { value: y, configurable: true });
    Object.defineProperty(document.documentElement, 'scrollHeight', { value: hauteurPage, configurable: true });
    window.dispatchEvent(new Event('scroll'));
    fixture.detectChanges();
  };

  const bandeau = (): Element => page.querySelector('.bandeau')!;

  beforeEach(async () => {
    await TestBed.configureTestingModule({ providers: [provideRouter([])] }).compileComponents();
    vi.spyOn(window, 'requestAnimationFrame').mockImplementation((rappel: FrameRequestCallback) => {
      rappel(0);
      return 0;
    });
  });

  afterEach(() => {
    Object.defineProperty(window, 'scrollY', { value: 0, configurable: true });
    vi.restoreAllMocks();
  });

  it('affiche les 6 étapes, marque l’étape courante et les étapes faites', () => {
    creer(3);
    const etapes = page.querySelectorAll('.progression__etape');
    expect(etapes).toHaveLength(6);
    expect(page.querySelector('[aria-current="step"]')?.textContent).toContain('Ma formule');
    expect(etapes[0].classList).toContain('progression__etape--faite');
    expect(etapes[1].classList).toContain('progression__etape--faite');
    expect(etapes[3].classList).not.toContain('progression__etape--faite');
  });

  it('n’affiche ni titre ni fil d’Ariane sans titre', () => {
    creer(2);
    expect(page.querySelector('h1')).toBeNull();
    expect(page.querySelector('.bandeau__ariane')).toBeNull();
  });

  it('affiche le titre et le fil d’Ariane de l’étape courante', () => {
    creer(1, 'Mon logement et ma situation');
    expect(page.querySelector('h1#titre-etape')?.textContent).toContain('Mon logement et ma situation');
    expect(page.querySelector('.bandeau__ariane-courant')?.textContent).toContain('Mon logement');
  });

  it('passe en mode compact au défilement et revient en haut de page', () => {
    creer(1, 'Mon logement et ma situation');
    expect(bandeau().classList).not.toContain('bandeau--compact');

    defiler(10);
    expect(bandeau().classList).not.toContain('bandeau--compact');

    defiler(100);
    expect(bandeau().classList).toContain('bandeau--compact');

    defiler(20);
    expect(bandeau().classList).toContain('bandeau--compact');

    defiler(2);
    expect(bandeau().classList).not.toContain('bandeau--compact');
  });

  it('reste normal si la page est trop courte pour défiler', () => {
    creer(1, 'Mon logement et ma situation');
    defiler(100, window.innerHeight + 100);
    expect(bandeau().classList).not.toContain('bandeau--compact');
  });

  it('n’écoute plus le défilement une fois l’écran quitté', () => {
    creer(1, 'Mon logement et ma situation');
    const retrait = vi.spyOn(window, 'removeEventListener');
    fixture.destroy();
    expect(retrait).toHaveBeenCalledWith('scroll', expect.any(Function));
  });
});
