import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { ContratAutoService } from './contrat-auto.service';

describe('ContratAutoService', () => {
  let service: ContratAutoService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ContratAutoService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('obtenir : GET /contrat/signature', () => {
    service.obtenir(42).subscribe();
    const req = http.expectOne((r) => r.url.includes('/v1/devis/auto/42/contrat/signature'));
    expect(req.request.method).toBe('GET');
    req.flush({});
  });

  it('envoyerCode : POST /signature/code', () => {
    service.envoyerCode(42).subscribe((r) => expect(r.emailMasque).toBe('j***@g.com'));
    const req = http.expectOne(
      (r) => r.url.includes('/signature/code') && !r.url.includes('renvoyer'),
    );
    expect(req.request.method).toBe('POST');
    req.flush({ emailMasque: 'j***@g.com' });
  });

  it('renvoyerCode : POST /signature/code/renvoyer', () => {
    service.renvoyerCode(42).subscribe();
    const req = http.expectOne((r) => r.url.includes('/signature/code/renvoyer'));
    expect(req.request.method).toBe('POST');
    req.flush({ emailMasque: '' });
  });

  it('signer : POST /signature avec le code', () => {
    service.signer(42, '123456').subscribe();
    const req = http.expectOne(
      (r) => r.url.endsWith('/v1/devis/auto/42/contrat/signature') && r.method === 'POST',
    );
    expect(req.request.body).toEqual({ code: '123456' });
    req.flush({});
  });

  it('signer : 422 → code-incorrect avec essaisRestants', () => {
    let erreur: unknown;
    service.signer(42, 'X').subscribe({ error: (e) => (erreur = e) });
    http
      .expectOne((r) => r.url.endsWith('/signature') && r.method === 'POST')
      .flush({ essaisRestants: 2 }, { status: 422, statusText: 'KO' });
    expect(erreur).toEqual({ code: 'code-incorrect', essaisRestants: 2 });
  });

  it('signer : 409 → essais-epuises', () => {
    let erreur: unknown;
    service.signer(42, 'X').subscribe({ error: (e) => (erreur = e) });
    http
      .expectOne((r) => r.method === 'POST')
      .flush('', { status: 409, statusText: 'KO' });
    expect(erreur).toEqual({ code: 'essais-epuises' });
  });

  it('signer : 401 → session-expiree', () => {
    let erreur: unknown;
    service.signer(42, 'X').subscribe({ error: (e) => (erreur = e) });
    http
      .expectOne((r) => r.method === 'POST')
      .flush('', { status: 401, statusText: 'KO' });
    expect(erreur).toEqual({ code: 'session-expiree' });
  });

  it('signer : 410 → code-expire', () => {
    let erreur: unknown;
    service.signer(42, 'X').subscribe({ error: (e) => (erreur = e) });
    http
      .expectOne((r) => r.method === 'POST')
      .flush('', { status: 410, statusText: 'KO' });
    expect(erreur).toEqual({ code: 'code-expire' });
  });

  it('signer : autre erreur → erreur-serveur', () => {
    let erreur: unknown;
    service.signer(42, 'X').subscribe({ error: (e) => (erreur = e) });
    http
      .expectOne((r) => r.method === 'POST')
      .flush('', { status: 500, statusText: 'KO' });
    expect(erreur).toEqual({ code: 'erreur-serveur' });
  });

  it('telechargerProjet renvoie le blob quand le GET réussit', () => {
    const contenu = new Blob([new Uint8Array([9, 9, 9])], { type: 'application/pdf' });
    let resultat: unknown;
    service.telechargerProjet(42).subscribe((r) => (resultat = r));

    const req = http.expectOne((r) => r.url.includes('/v1/devis/auto/42/contrat/projet-pdf'));
    expect(req.request.method).toBe('GET');
    expect(req.request.responseType).toBe('blob');
    req.flush(contenu);

    expect(resultat).toEqual({ statut: 'telecharge', contenu });
  });

  it('telechargerProjet renvoie { statut: erreur } en cas d\'échec', () => {
    let resultat: unknown;
    service.telechargerProjet(42).subscribe((r) => (resultat = r));
    http
      .expectOne((r) => r.url.includes('/projet-pdf'))
      .error(new ProgressEvent('error'));
    expect(resultat).toEqual({ statut: 'erreur' });
  });
});
