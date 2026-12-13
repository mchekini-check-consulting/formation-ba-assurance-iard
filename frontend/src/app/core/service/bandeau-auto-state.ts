import { Injectable, WritableSignal, signal } from '@angular/core';

/** État partagé du bandeau d'avancement du parcours auto (mode compact au défilement). */
@Injectable({ providedIn: 'root' })
export class BandeauAutoState {
  readonly compact: WritableSignal<boolean> = signal(false);
}
