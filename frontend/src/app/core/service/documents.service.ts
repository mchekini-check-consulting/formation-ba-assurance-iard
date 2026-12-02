import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, map, of } from 'rxjs';
import { apiBase } from '../config/api';
import { DocumentClient, MESSAGE_ERREUR_DEPOT, PieceAFournir } from '../model/document';

/** IA-241 : résultat d'un nouveau dépôt : le document à jour, ou un message compréhensible pour le client. */
export type ResultatDepot = { document: DocumentClient } | { erreur: string };

/** IA-241 : résultat de l'ouverture d'un document. */
export type ResultatOuverture = { contenu: Blob } | { erreur: 'perdu' | 'indisponible' };

/** US-04 : « Mes documents ». Un refus (403) est affiché par la page « Accès non autorisé ». */
@Injectable({ providedIn: 'root' })
export class DocumentsService {
  private readonly http = inject(HttpClient);
  private readonly url = `${apiBase('assurance-iard-api')}/documents`;

  /** null si la liste n'a pas pu être chargée. */
  lister(): Observable<DocumentClient[] | null> {
    return this.http.get<DocumentClient[]>(this.url).pipe(catchError(() => of(null)));
  }

  /** Contenu du document ; null s'il n'a pas pu être ouvert. */
  ouvrir(id: string): Observable<Blob | null> {
    return this.ouvrirDocument(id).pipe(map((resultat) => ('contenu' in resultat ? resultat.contenu : null)));
  }

  /** IA-241 : contenu du document, en distinguant un fichier perdu (410) des autres échecs. */
  ouvrirDocument(id: string): Observable<ResultatOuverture> {
    return this.http.get(`${this.url}/${id}`, { responseType: 'blob' }).pipe(
      map((contenu): ResultatOuverture => ({ contenu })),
      catchError((erreur: HttpErrorResponse) =>
        of<ResultatOuverture>({ erreur: erreur.status === 410 ? 'perdu' : 'indisponible' }),
      ),
    );
  }

  /** IA-241 : dépose à nouveau le fichier d'un justificatif perdu (PDF, JPG ou PNG, 5 Mo au plus). */
  redeposer(id: number, fichier: File): Observable<ResultatDepot> {
    const formulaire = new FormData();
    formulaire.append('fichier', fichier, fichier.name);
    return this.http.post<DocumentClient>(`${this.url}/${id}/fichier`, formulaire).pipe(
      map((document): ResultatDepot => ({ document })),
      catchError((erreur: HttpErrorResponse) => of<ResultatDepot>({ erreur: messageDepot(erreur) })),
    );
  }

  /** Correctif US-17 : pièces attendues jamais déposées ; liste vide si elle n'a pas pu être chargée. */
  listerAFournir(): Observable<PieceAFournir[]> {
    return this.http.get<PieceAFournir[]>(`${this.url}/a-fournir`).pipe(catchError(() => of<PieceAFournir[]>([])));
  }

  /** Correctif US-17 / US-69 : premier dépôt d'une pièce jamais déposée (PDF, JPG ou PNG, 5 Mo au plus). */
  deposerPiece(piece: PieceAFournir, fichier: File): Observable<ResultatDepot> {
    const formulaire = new FormData();
    formulaire.append('fichier', fichier, fichier.name);
    const adresse = piece.referenceDevis
      ? `${this.url}/a-fournir/${piece.referenceDevis}/${encodeURIComponent(piece.categorie)}`
      : `${this.url}/auto/${piece.numeroContrat}/${encodeURIComponent(piece.categorie)}`;
    return this.http.post<DocumentClient>(adresse, formulaire).pipe(
      map((document): ResultatDepot => ({ document })),
      catchError((erreur: HttpErrorResponse) => of<ResultatDepot>({ erreur: messageDepot(erreur) })),
    );
  }
}

/** Le message du serveur s'il est destiné au client (fichier refusé, déjà disponible), sinon un message général. */
function messageDepot(erreur: HttpErrorResponse): string {
  const detail: unknown = erreur.error?.detail;
  if ((erreur.status === 422 || erreur.status === 409) && typeof detail === 'string' && detail) {
    return detail;
  }
  return MESSAGE_ERREUR_DEPOT;
}
