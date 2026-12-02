import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { DevisAutoDetail } from '../../core/model/devis-auto-client';
import { DevisAutoDetailPage } from './devis-auto-detail';

describe('DevisAutoDetailPage', () => {
  const url = '/api/assurance-iard-api/devis/auto-enregistres/7';
  const detail: DevisAutoDetail = {
    id: 7,
    numero: 'DA-2026-000007',
    vehicule: { marque: 'Renault', modele: 'Clio', version: 'TCe 90', immatriculation: 'AB-123-CD' },
    conducteur: { nom: 'Camille Durand', datePermis: '2010-05-20', bonusMalus: 0.68 },
    formule: 'Intermédiaire',
    garanties: ['Responsabilité civile (obligatoire).', 'Bris de glace.'],
    options: ['Assistance dès 0 km'],
    franchise: '400 € (selon votre formule)',
    prixMensuel: 41.5,
    prixAnnuel: 498,
    dateCreation: '2026-11-20T10:00:00Z',
    dateFinValidite: '2026-12-20',
    expire: false,
    devenuContrat: false,
    numeroContrat: null,
  };
  let fixture: ComponentFixture<DevisAutoDetailPage>;
  let page: HTMLElement;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: '7' }) } } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(DevisAutoDetailPage);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
  });

  afterEach(() => http.verify());

  const afficher = (d: DevisAutoDetail): void => {
    http.expectOne(url).flush(d);
    fixture.detectChanges();
  };

  it('AC3 : affiche véhicule, conducteur, formule, garanties, options, franchise, prix et dates', () => {
    afficher(detail);
    const texte = page.textContent ?? '';
    for (const attendu of [
      'DA-2026-000007', 'Renault Clio', 'TCe 90', 'Camille Durand', '20/05/2010', 'Bonus-malus : 0,68', 'Formule Intermédiaire',
      'Bris de glace.', 'Assistance dès 0 km', '400 € (selon votre formule)', '41,50', '498,00',
      '20/11/2026', 'Fin de validité : 20/12/2026',
    ]) {
      expect(texte).toContain(attendu);
    }
    expect(texte).not.toContain('Reprendre');
    expect(texte).not.toContain('Refaire un devis auto');
  });

  it('affiche « Aucune option » et pas de bonus-malus absent', () => {
    afficher({ ...detail, options: [], conducteur: { nom: 'Camille Durand', datePermis: null, bonusMalus: null } });
    expect(page.textContent).toContain('Aucune option');
    expect(page.textContent).not.toContain('Bonus-malus');
    expect(page.textContent).not.toContain('Permis obtenu');
  });

  it('écrit le bonus-malus avec une virgule, sur deux décimales', () => {
    afficher({ ...detail, conducteur: { ...detail.conducteur, bonusMalus: 0.95 } });
    expect(page.textContent).toContain('Bonus-malus : 0,95');
    expect(page.textContent).not.toContain('0.95');
  });

  it('AC2 : un devis expiré reste consultable avec sa mention et « Refaire un devis auto »', () => {
    afficher({ ...detail, expire: true });
    expect(page.textContent).toContain('Expiré, prix plus garanti');
    expect(page.textContent).toContain('Refaire un devis auto');
  });

  it('devis devenu contrat : « Souscrit – contrat … », ni « Expiré » ni « Refaire », PDF conservé', () => {
    afficher({ ...detail, expire: false, devenuContrat: true, numeroContrat: 'AE-RECETTE-US68-A' });
    const texte = page.textContent ?? '';
    expect(texte).toContain('Souscrit – contrat AE-RECETTE-US68-A');
    expect(texte).not.toContain('Expiré, prix plus garanti');
    expect(texte).not.toContain('Refaire un devis auto');
    expect(texte).toContain('Télécharger le PDF');
  });

  it('refus ou devis inconnu : message clair et retour à Mes devis', () => {
    http.expectOne(url).flush(null, { status: 404, statusText: 'Inconnu' });
    fixture.detectChanges();
    expect(page.querySelector('[role="alert"]')?.textContent).toContain('introuvable');
    expect(page.textContent).toContain('Retour à Mes devis');
  });

  it('AC4 : télécharge le PDF', () => {
    const creer = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:pdf');
    vi.spyOn(URL, 'revokeObjectURL').mockReturnValue();
    afficher(detail);
    Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.includes('Télécharger le PDF'))!.click();
    http.expectOne(`${url}/pdf`).flush(new Blob(['pdf']));
    expect(creer).toHaveBeenCalled();
  });

  it('signale un PDF impossible à télécharger', () => {
    afficher(detail);
    Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.includes('Télécharger le PDF'))!.click();
    http.expectOne(`${url}/pdf`).flush(null, { status: 500, statusText: 'Erreur' });
    fixture.detectChanges();
    expect(page.querySelector('[role="alert"]')?.textContent).toContain('pas pu être téléchargé');
  });
});
