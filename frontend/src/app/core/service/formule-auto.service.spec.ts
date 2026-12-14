import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { FormuleAutoChoisie } from '../model/devis-auto';
import { FormuleAutoService } from './formule-auto.service';

describe('FormuleAutoService', () => {
  let service: FormuleAutoService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(FormuleAutoService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it("devisUrl construit l'URL avec l'id et le token", () => {
    const url = service.devisUrl(42, 'tok-abc');
    expect(url).toContain('/v1/devis/auto/42/pdf/tok-abc');
  });

  it("ficheConseilUrl construit l'URL avec l'id", () => {
    const url = service.ficheConseilUrl(42);
    expect(url).toContain('/v1/devis/auto/42/fiche-conseil');
  });

  it('telechargerPdfDevis renvoie le blob quand le GET réussit', () => {
    const contenu = new Blob([new Uint8Array([1, 2, 3])], { type: 'application/pdf' });
    let resultat: unknown = null;
    service.telechargerPdfDevis(42, 'tok').subscribe((r) => (resultat = r));

    const req = http.expectOne((r) => r.url.includes('/v1/devis/auto/42/pdf/tok'));
    expect(req.request.method).toBe('GET');
    expect(req.request.responseType).toBe('blob');
    req.flush(contenu);

    expect(resultat).toEqual({ statut: 'telecharge', contenu });
  });

  it('telechargerPdfDevis renvoie { statut: erreur } si le GET échoue', () => {
    let resultat: unknown = null;
    service.telechargerPdfDevis(42, 'tok').subscribe((r) => (resultat = r));

    http.expectOne((r) => r.url.includes('/pdf/tok')).error(new ProgressEvent('error'));

    expect(resultat).toEqual({ statut: 'erreur' });
  });

  it('obtenirPrix récupère la grille de prix, null si erreur', () => {
    let resultat: unknown = null;
    service.obtenirPrix(42).subscribe((r) => (resultat = r));
    const req = http.expectOne((r) => r.url.includes('/v1/devis/auto/42/prix-formules'));
    req.flush({ prix: [], prixOptions: [], versionGrille: 'G1' });
    expect(resultat).toEqual({ prix: [], prixOptions: [], versionGrille: 'G1' });
  });

  it('obtenirPrix renvoie null en cas de 500', () => {
    let resultat: unknown = 'non-null';
    service.obtenirPrix(42).subscribe((r) => (resultat = r));
    http.expectOne((r) => r.url.includes('/prix-formules')).flush('', { status: 500, statusText: 'KO' });
    expect(resultat).toBeNull();
  });

  it('enregistrer envoie la formule choisie en PUT', () => {
    const choisie: FormuleAutoChoisie = {
      formuleMoteur: 'TR',
      options: ['ASSISTANCE_0KM'],
      choixDifferentDuConseil: false,
      versionGrille: 'G1',
      prixMensuelTtc: 45,
      prixAnnuelTtc: 500,
    };
    let resultat: unknown = null;
    service.enregistrer(42, choisie).subscribe((r) => (resultat = r));

    const req = http.expectOne((r) => r.url.includes('/v1/devis/auto/42/formule'));
    expect(req.request.method).toBe('PUT');
    expect(req.request.body.formuleChoisie).toBe('TR');
    expect(req.request.body.optionsChoisies).toEqual(['ASSISTANCE_0KM']);
    req.flush({
      formuleChoisie: 'TR',
      optionsChoisies: ['ASSISTANCE_0KM'],
      prixMensuelTtc: 45,
      prixAnnuelTtc: 500,
      dateFinValidite: null,
    });

    expect(resultat).toMatchObject({ formuleChoisie: 'TR' });
  });

  it('enregistrer renvoie null en cas de 500', () => {
    const choisie: FormuleAutoChoisie = {
      formuleMoteur: 'TR',
      options: [],
      choixDifferentDuConseil: false,
      versionGrille: null,
      prixMensuelTtc: null,
      prixAnnuelTtc: null,
    };
    let resultat: unknown = 'non-null';
    service.enregistrer(42, choisie).subscribe((r) => (resultat = r));
    http.expectOne((r) => r.url.includes('/formule')).flush('', { status: 500, statusText: 'KO' });
    expect(resultat).toBeNull();
  });
});
