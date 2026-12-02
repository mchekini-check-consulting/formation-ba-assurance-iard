import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import {
  ADRESSE_NOUVEAU_DEVIS_AUTO,
  DevisAutoDetail,
  MENTION_DEVIS_AUTO_EXPIRE,
  formaterBonusMalus,
  formaterDateIso,
  mentionSouscrit,
} from '../../core/model/devis-auto-client';
import { formaterDate } from '../../core/model/devis-enregistre';
import { formaterPrix } from '../../core/model/recommandation';
import { DevisAutoClientService } from '../../core/service/devis-auto-client.service';
import { enregistrerFichier } from '../../core/service/documents-contrat.service';

const NOM_PDF = 'devis-auto-assureasy.pdf';

/** US-68, AC3 : détail d'un devis auto, avec son PDF. Pas de « Reprendre » (hors périmètre, RG5). */
@Component({
  selector: 'iard-devis-auto-detail',
  imports: [RouterLink],
  styleUrls: ['./devis-auto-detail.scss'],
  templateUrl: './devis-auto-detail.html',
})
export class DevisAutoDetailPage {
  private readonly service = inject(DevisAutoClientService);

  protected readonly devis = signal<DevisAutoDetail | null>(null);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);

  protected readonly MENTION_EXPIRE = MENTION_DEVIS_AUTO_EXPIRE;
  protected readonly ADRESSE_AUTO = ADRESSE_NOUVEAU_DEVIS_AUTO;
  protected readonly formaterDate = formaterDate;
  protected readonly mentionSouscrit = mentionSouscrit;
  protected readonly formaterBonusMalus = formaterBonusMalus;
  protected readonly formaterDateIso = formaterDateIso;
  protected readonly formaterPrix = formaterPrix;

  constructor() {
    const id = Number(inject(ActivatedRoute).snapshot.paramMap.get('id'));
    this.service.detail(id).subscribe((detail) => {
      this.chargement.set(false);
      this.devis.set(detail);
      if (detail === null) {
        this.erreur.set("Ce devis est introuvable ou n'a pas pu être chargé.");
      }
    });
  }

  protected telecharger(): void {
    const devis = this.devis();
    if (devis === null) {
      return;
    }
    this.erreur.set(null);
    this.service.telechargerPdf(devis.id).subscribe((fichier) => {
      if (fichier === null) {
        this.erreur.set("Le PDF n'a pas pu être téléchargé. Réessayez dans quelques instants.");
        return;
      }
      enregistrerFichier(fichier, NOM_PDF);
    });
  }
}
