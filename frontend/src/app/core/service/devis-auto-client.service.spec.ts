import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { DevisAutoClientService } from './devis-auto-client.service';

describe('DevisAutoClientService', () => {
  const base = '/api/assurance-iard-api/devis/auto-enregistres';
  let service: DevisAutoClientService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(DevisAutoClientService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('liste les devis auto du client', () => {
    let resultat: unknown;
    service.lister().subscribe((liste) => (resultat = liste));
    http.expectOne(base).flush([{ id: 1 }]);
    expect(resultat).toEqual([{ id: 1 }]);
  });

  it('renvoie null si la liste échoue', () => {
    let resultat: unknown = 'jamais';
    service.lister().subscribe((liste) => (resultat = liste));
    http.expectOne(base).flush(null, { status: 500, statusText: 'Erreur' });
    expect(resultat).toBeNull();
  });

  it('lit le détail d’un devis, null s’il est refusé', () => {
    const resultats: unknown[] = [];
    service.detail(3).subscribe((d) => resultats.push(d));
    http.expectOne(`${base}/3`).flush({ id: 3 });
    service.detail(4).subscribe((d) => resultats.push(d));
    http.expectOne(`${base}/4`).flush(null, { status: 403, statusText: 'Interdit' });
    expect(resultats).toEqual([{ id: 3 }, null]);
  });

  it('télécharge le PDF, null en cas d’échec', () => {
    const resultats: unknown[] = [];
    service.telechargerPdf(3).subscribe((f) => resultats.push(f));
    http.expectOne(`${base}/3/pdf`).flush(new Blob(['pdf']));
    service.telechargerPdf(4).subscribe((f) => resultats.push(f));
    http.expectOne(`${base}/4/pdf`).flush(null, { status: 404, statusText: 'Inconnu' });
    expect(resultats[0]).toBeInstanceOf(Blob);
    expect(resultats[1]).toBeNull();
  });
});
