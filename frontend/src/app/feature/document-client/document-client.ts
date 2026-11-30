import { Component, DestroyRef, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { MESSAGE_DOCUMENT_PERDU } from '../../core/model/document';
import { DocumentsService } from '../../core/service/documents.service';

/**
 * US-04 : ouvre un document du client. Le document d'un autre client est refusé par le serveur (AC2).
 * IA-241 : un document perdu affiche le message prévu (à déposer à nouveau depuis « Mes documents »), jamais une erreur
 * technique.
 */
@Component({
  selector: 'iard-document-client',
  imports: [RouterLink],
  styleUrls: ['../mes-devis/mes-devis.scss'],
  templateUrl: './document-client.html',
})
export class DocumentClientPage {
  protected readonly adresse = signal<string | null>(null);
  protected readonly erreur = signal(false);
  protected readonly perdu = signal(false);
  protected readonly messagePerdu = MESSAGE_DOCUMENT_PERDU;

  constructor() {
    const id = inject(ActivatedRoute).snapshot.paramMap.get('id') ?? '';
    inject(DestroyRef).onDestroy(() => {
      const adresse = this.adresse();
      if (adresse) URL.revokeObjectURL(adresse);
    });
    inject(DocumentsService)
      .ouvrirDocument(id)
      .subscribe((resultat) => {
        if ('contenu' in resultat) {
          this.adresse.set(URL.createObjectURL(resultat.contenu));
        } else if (resultat.erreur === 'perdu') {
          this.perdu.set(true);
        } else {
          this.erreur.set(true);
        }
      });
  }
}
