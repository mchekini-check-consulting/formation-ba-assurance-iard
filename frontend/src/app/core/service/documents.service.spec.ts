import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { DocumentClient, MESSAGE_ERREUR_DEPOT, PieceAFournir, clePiece, estPerdu } from '../model/document';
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

  describe('Correctif US-17 : pièces jamais déposées', () => {
    const piece: PieceAFournir = {
      referenceDevis: '7c9e6679-7425-40de-944b-e07fc1f90ae7',
      numeroContrat: 'AE-RECETTE-US17-J3',
      categorie: 'domicile',
    };
    const URL_DEPOT = '/api/assurance-iard-api/documents/a-fournir/7c9e6679-7425-40de-944b-e07fc1f90ae7/domicile';

    it('liste les pièces à fournir, et rien si la liste ne se charge pas', () => {
      let pieces: PieceAFournir[] | undefined;
      service.listerAFournir().subscribe((p) => (pieces = p));
      http.expectOne('/api/assurance-iard-api/documents/a-fournir').flush([piece]);
      expect(pieces).toEqual([piece]);

      service.listerAFournir().subscribe((p) => (pieces = p));
      http.expectOne('/api/assurance-iard-api/documents/a-fournir').flush({}, { status: 500, statusText: 'x' });
      expect(pieces).toEqual([]);
    });

    it('dépose le fichier sur la souscription et la catégorie de la pièce', () => {
      let resultat: ResultatDepot | undefined;
      service.deposerPiece(piece, fichier).subscribe((r) => (resultat = r));
      const requete = http.expectOne(URL_DEPOT);
      expect(requete.request.method).toBe('POST');
      expect(((requete.request.body as FormData).get('fichier') as File).name).toBe('quittance.pdf');
      const depose = { id: 12, statut: 'DISPONIBLE' } as DocumentClient;
      requete.flush(depose);
      expect(resultat).toEqual({ document: depose });
    });

    it('reprend le message du serveur pour un fichier refusé, sinon un message général', () => {
      let resultat: ResultatDepot | undefined;
      service.deposerPiece(piece, fichier).subscribe((r) => (resultat = r));
      http.expectOne(URL_DEPOT).flush({ detail: 'Ce fichier dépasse 5 Mo.' }, { status: 422, statusText: 'x' });
      expect(resultat).toEqual({ erreur: 'Ce fichier dépasse 5 Mo.' });

      service.deposerPiece(piece, fichier).subscribe((r) => (resultat = r));
      http.expectOne(URL_DEPOT).flush({}, { status: 500, statusText: 'x' });
      expect(resultat).toEqual({ erreur: MESSAGE_ERREUR_DEPOT });
    });

    it('identifie une pièce par sa souscription et sa catégorie', () => {
      expect(clePiece(piece)).toBe('7c9e6679-7425-40de-944b-e07fc1f90ae7:domicile');
    });
  });

  describe('US-69 : pièce auto jamais déposée', () => {
    const pieceAuto: PieceAFournir = { referenceDevis: null, numeroContrat: 'AUTO-2026-00042', categorie: 'permis' };
    const URL_AUTO = '/api/assurance-iard-api/documents/auto/AUTO-2026-00042/permis';

    it('dépose sur la route auto quand referenceDevis est null', () => {
      let resultat: ResultatDepot | undefined;
      service.deposerPiece(pieceAuto, fichier).subscribe((r) => (resultat = r));
      const requete = http.expectOne(URL_AUTO);
      expect(requete.request.method).toBe('POST');
      expect(((requete.request.body as FormData).get('fichier') as File).name).toBe('quittance.pdf');
      requete.flush({ id: 20, statut: 'DISPONIBLE', numeroContrat: 'AUTO-2026-00042' } as DocumentClient);
      expect(resultat).toEqual({ document: { id: 20, statut: 'DISPONIBLE', numeroContrat: 'AUTO-2026-00042' } });
    });

    it('identifie une pièce auto par son numéro de contrat', () => {
      expect(clePiece(pieceAuto)).toBe('AUTO-2026-00042:permis');
    });
  });

  it('reconnaît un document perdu', () => {
    expect(estPerdu({ statut: 'FICHIER_PERDU' } as DocumentClient)).toBe(true);
    expect(estPerdu({ statut: 'DISPONIBLE' } as DocumentClient)).toBe(false);
    expect(estPerdu({} as DocumentClient)).toBe(false);
  });
});
