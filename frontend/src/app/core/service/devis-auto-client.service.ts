import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, of } from 'rxjs';
import { apiBase } from '../config/api';
import { DevisAutoDetail, DevisAutoResume } from '../model/devis-auto-client';

/** US-68 : devis auto du client connecté. Chaque appel renvoie null en cas d'échec. */
@Injectable({ providedIn: 'root' })
export class DevisAutoClientService {
  private readonly http = inject(HttpClient);
  private readonly url = `${apiBase('assurance-iard-api')}/devis/auto-enregistres`;

  lister(): Observable<DevisAutoResume[] | null> {
    return this.http.get<DevisAutoResume[]>(this.url).pipe(catchError(() => of(null)));
  }

  detail(id: number): Observable<DevisAutoDetail | null> {
    return this.http.get<DevisAutoDetail>(`${this.url}/${id}`).pipe(catchError(() => of(null)));
  }

  telechargerPdf(id: number): Observable<Blob | null> {
    return this.http.get(`${this.url}/${id}/pdf`, { responseType: 'blob' }).pipe(catchError(() => of(null)));
  }
}
