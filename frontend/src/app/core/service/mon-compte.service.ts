import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { apiBase } from '../config/api';
import { MonCompte, SaisieCompte } from '../model/mon-compte';

/** US-66 : informations personnelles du client connecté (le serveur ne lit que le compte de la session). */
@Injectable({ providedIn: 'root' })
export class MonCompteService {
  private readonly http = inject(HttpClient);
  private readonly url = `${apiBase('assurance-iard-api')}/mon-compte`;

  lire(): Observable<MonCompte> {
    return this.http.get<MonCompte>(this.url);
  }

  enregistrer(saisie: SaisieCompte): Observable<MonCompte> {
    return this.http.put<MonCompte>(this.url, saisie);
  }
}
