import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { DocumentClient, MESSAGE_ERREUR_DEPOT, estPerdu } from '../model/document';
import { DocumentsService, ResultatDepot, ResultatOuverture } from './documents.service';

/** IA-241 : ouverture d'un document perdu et nouveau dépôt d'un justificatif. */
describe('DocumentsService (IA-241)', () => {
  let http: HttpTestingController;
  let service: DocumentsService;
  const fichier = new File(['%PDF-1'], 'quittance.pdf', { type: 'application/pdf' });

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    service = TestBed.inject(DocumentsService);
  });

  afterEach(() => http.verify());

  const ouvrir = (status: number): ResultatOuverture | undefined => {
    let resultat: ResultatOuverture | undefined;
    service.ouvrirDocument('5').subscribe((r) => (resultat = r));
    http.expectOne('/api/assurance-iard-api/documents/5').flush(new Blob(), { status, statusText: 'x' });
    return resultat;
  };

  it('distingue un document perdu (410) des autres échecs', () => {
    expect(ouvrir(410)).toEqual({ erreur: 'perdu' });
    expect(ouvrir(500)).toEqual({ erreur: 'indisponible' });
  });

  /** Dépose, fait répondre le serveur en erreur et renvoie le résultat obtenu. */
  const deposerEnErreur = (corps: object, status: number): ResultatDepot | undefined => {
    let resultat: ResultatDepot | undefined;
    service.redeposer(7, fichier).subscribe((r) => (resultat = r));
    http.expectOne('/api/assurance-iard-api/documents/7/fichier').flush(corps, { status, statusText: 'x' });
    return resultat;
  };

  it('envoie le fichier choisi et renvoie le document à jour', () => {
    let resultat: ResultatDepot | undefined;
    service.redeposer(7, fichier).subscribe((r) => (resultat = r));
    const requete = http.expectOne('/api/assurance-iard-api/documents/7/fichier');
    expect(requete.request.method).toBe('POST');
    expect((requete.request.body as FormData).get('fichier')).toBeInstanceOf(File);
    const document = { id: 7, statut: 'DISPONIBLE' } as DocumentClient;
    requete.flush(document);

    expect(resultat).toEqual({ document });
  });

  it('reprend le message du serveur pour un fichier refusé ou déjà disponible', () => {
    expect(deposerEnErreur({ detail: 'Ce fichier dépasse 5 Mo.' }, 422)).toEqual({
      erreur: 'Ce fichier dépasse 5 Mo.',
    });
    expect(deposerEnErreur({ detail: 'Ce document est déjà disponible.' }, 409)).toEqual({
      erreur: 'Ce document est déjà disponible.',
    });
  });

  it('affiche un message général, jamais une erreur technique', () => {
    expect(deposerEnErreur({ detail: 'NullPointerException' }, 500)).toEqual({ erreur: MESSAGE_ERREUR_DEPOT });
    expect(deposerEnErreur({}, 422)).toEqual({ erreur: MESSAGE_ERREUR_DEPOT });
  });

  it('reconnaît un document perdu', () => {
    expect(estPerdu({ statut: 'FICHIER_PERDU' } as DocumentClient)).toBe(true);
    expect(estPerdu({ statut: 'DISPONIBLE' } as DocumentClient)).toBe(false);
    expect(estPerdu({} as DocumentClient)).toBe(false);
  });
});
