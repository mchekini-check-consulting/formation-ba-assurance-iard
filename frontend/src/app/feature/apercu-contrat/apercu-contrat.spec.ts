import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ContratResume } from '../../core/model/contrat';
import { CONTRAT_AUTO, FICHE_AUTO } from '../../core/model/contrat.exemples';
import { ApercuContrat } from './apercu-contrat';

describe('ApercuContrat (refonte)', () => {
  let fixture: ComponentFixture<ApercuContrat>;
  let page: HTMLElement;
  let http: HttpTestingController;

  const URL_FICHE = '/api/assurance-iard-api/contrats/AE-RECETTE-A03';
  const afficher = (contrat: ContratResume): void => {
    fixture.componentRef.setInput('contrat', contrat);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
  };

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ApercuContrat);
  });

  afterEach(() => {
    http.verify();
    vi.unstubAllGlobals();
  });

  const avecPdf = (): void => {
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:contrat');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    afficher(CONTRAT_AUTO);
    http.expectOne(URL_FICHE).flush({
      ...FICHE_AUTO,
      versionsConditionsParticulieres: [
        { id: 12, version: 2, statut: 'EN_VIGUEUR', dateCreation: null, motif: null, disponible: true, emailEnvoye: false },
      ],
    });
    http.expectOne('/api/assurance-iard-api/documents-contrat/12').flush(new Blob(['%PDF'], { type: 'application/pdf' }));
    fixture.detectChanges();
  };

  /** Simule un écran de moins de 900 px (jsdom n'a pas de mise en page). */
  const petitEcran = (): void => {
    vi.stubGlobal('matchMedia', () => ({
      matches: true,
      addEventListener: () => undefined,
      removeEventListener: () => undefined,
    }));
    // Le composant lit l'écran à sa création : on le recrée après avoir simulé le petit écran.
    fixture.destroy();
    fixture = TestBed.createComponent(ApercuContrat);
  };

  it('petit écran : pas de lecteur PDF, un récapitulatif avec Télécharger, Imprimer et les actions', () => {
    petitEcran();
    avecPdf();

    expect(page.querySelector('iframe')).toBeNull();
    const lignes = Array.from(page.querySelectorAll('.apercu__recap div')).map((d) => d.querySelector('dt')?.textContent);
    expect(lignes).toEqual(expect.arrayContaining(['Formule', 'Cotisation', 'Prochaine échéance']));
    expect(Array.from(page.querySelectorAll('.apercu__boutons button')).map((b) => b.textContent?.trim())).toEqual([
      'Télécharger le PDF',
      'Imprimer',
    ]);
    expect(page.querySelectorAll('.apercu__action').length).toBeGreaterThan(0);
    // Le PDF est disponible : pas de message d'absence.
    expect(page.textContent).not.toContain("n'est pas disponible");
  });

  it('petit écran : « Imprimer » ouvre le PDF dans un nouvel onglet', () => {
    petitEcran();
    avecPdf();
    const ouvrir = vi.spyOn(window, 'open').mockReturnValue(null);

    Array.from(page.querySelectorAll<HTMLButtonElement>('.apercu__boutons button'))
      .find((b) => b.textContent?.includes('Imprimer'))!
      .click();

    expect(ouvrir).toHaveBeenCalledWith('blob:contrat', '_blank');
  });

  it('grand écran : le lecteur PDF intégré reste affiché', () => {
    avecPdf();

    expect(page.querySelector('iframe')).not.toBeNull();
    expect(page.querySelector('.apercu__recap')).toBeNull();
  });

  it('pendant le chargement, annonce « Chargement du contrat »', () => {
    afficher(CONTRAT_AUTO);
    expect(page.textContent).toContain('Chargement du contrat');
    http.expectOne(URL_FICHE).flush({}, { status: 404, statusText: 'x' });
  });

  it('sans PDF : récapitulatif du contrat et message, pas de boutons Télécharger / Imprimer', () => {
    afficher(CONTRAT_AUTO);
    http.expectOne(URL_FICHE).flush({}, { status: 404, statusText: 'x' });
    fixture.detectChanges();

    const lignes = Array.from(page.querySelectorAll('.apercu__recap div')).map((d) => [
      d.querySelector('dt')?.textContent,
      d.querySelector('dd')?.textContent?.replace(/\s+/g, ' ').trim(),
    ]);
    expect(lignes).toEqual(
      expect.arrayContaining([
        ['Contrat n°', 'AE-RECETTE-A03'],
        ['Véhicule assuré', 'Renault Clio · AB-003-CD'],
        ['Formule', 'Tous risques'],
        ['Cotisation', '45,00 € TTC par mois'],
      ]),
    );
    expect(page.textContent).toContain("Le PDF de ce contrat n'est pas disponible");
    expect(page.querySelector('.apercu__boutons')).toBeNull();
    expect(page.querySelector('iframe')).toBeNull();
  });

  it('avec un PDF : conditions particulières en vigueur affichées, Télécharger et Imprimer proposés', () => {
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:contrat');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    afficher(CONTRAT_AUTO);
    http.expectOne(URL_FICHE).flush({
      ...FICHE_AUTO,
      versionsConditionsParticulieres: [
        { id: 12, version: 2, statut: 'EN_VIGUEUR', dateCreation: null, motif: null, disponible: true, emailEnvoye: false },
        { id: 11, version: 1, statut: 'REMPLACE', dateCreation: null, motif: null, disponible: true, emailEnvoye: false },
      ],
    });
    http.expectOne('/api/assurance-iard-api/documents-contrat/12').flush(new Blob(['%PDF'], { type: 'application/pdf' }));
    fixture.detectChanges();

    expect(page.querySelector('iframe')?.getAttribute('title')).toBe('Contrat AE-RECETTE-A03');
    expect(page.querySelector('.apercu__recap')).toBeNull();
    expect(Array.from(page.querySelectorAll('.apercu__boutons button')).map((b) => b.textContent?.trim())).toEqual([
      'Télécharger le PDF',
      'Imprimer',
    ]);
  });

  it('regroupe les actions existantes du statut (garanties, régénérer, facture, sinistre) avec leurs liens', () => {
    afficher(CONTRAT_AUTO);
    http.expectOne(URL_FICHE).flush({}, { status: 404, statusText: 'x' });
    fixture.detectChanges();

    const liens = Array.from(page.querySelectorAll<HTMLAnchorElement>('.apercu__action'));
    expect(liens.map((l) => l.textContent?.replace('›', '').trim())).toEqual([
      'Voir mon contrat',
      'Modifier mes garanties',
      'Régénérer mon contrat',
      'Générer une facture',
      'Déclarer un sinistre',
    ]);
    expect(liens[1].getAttribute('href')).toBe('/espace-client/contrats/AE-RECETTE-A03/garanties');
    expect(liens[4].getAttribute('href')).toBe('/espace-client/sinistres/declarer?contrat=AE-RECETTE-A03');
  });

  it('un contrat suspendu n’a ni « Régénérer » ni « Déclarer un sinistre »', () => {
    afficher({ ...CONTRAT_AUTO, statut: 'SUSPENDU' });
    http.expectOne(URL_FICHE).flush({}, { status: 404, statusText: 'x' });
    fixture.detectChanges();

    expect(Array.from(page.querySelectorAll('.apercu__action')).map((l) => l.textContent?.replace('›', '').trim())).toEqual([
      'Voir mon contrat',
      'Générer une facture',
    ]);
  });

  it('avec la fiche déjà chargée par la page : pas de seconde lecture de la fiche, seul le PDF est demandé', () => {
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:contrat');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    fixture.componentRef.setInput('fiche', {
      ...FICHE_AUTO,
      versionsConditionsParticulieres: [
        { id: 12, version: 2, statut: 'EN_VIGUEUR', dateCreation: null, motif: null, disponible: true, emailEnvoye: false },
      ],
    });
    afficher(CONTRAT_AUTO);
    http.expectOne('/api/assurance-iard-api/documents-contrat/12').flush(new Blob(['%PDF'], { type: 'application/pdf' }));
    fixture.detectChanges();

    expect(page.querySelector('iframe')).not.toBeNull();
  });

  it('actions masquées à la demande (la fiche contrat les regroupe déjà)', () => {
    fixture.componentRef.setInput('actionsVisibles', false);
    afficher(CONTRAT_AUTO);
    http.expectOne(URL_FICHE).flush({ ...FICHE_AUTO, versionsConditionsParticulieres: [] });
    fixture.detectChanges();

    expect(page.querySelector('.apercu__actions')).toBeNull();
  });
});
