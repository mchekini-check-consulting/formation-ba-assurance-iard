import { NgTemplateOutlet } from '@angular/common';
import { Component, DestroyRef, ElementRef, computed, effect, inject, input, signal, viewChild } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { of, switchMap } from 'rxjs';
import { raccourcisDuContrat } from '../../core/config/raccourcis';
import { ContratResume, FicheContrat, LIBELLES_PRODUIT, libelleFormule } from '../../core/model/contrat';
import { formaterDate } from '../../core/model/devis-enregistre';
import { formaterNomPropre } from '../../core/model/identite';
import { formaterPrix } from '../../core/model/recommandation';
import { ContratService, ResultatFiche } from '../../core/service/contrat.service';
import { DocumentsContratService, enregistrerFichier } from '../../core/service/documents-contrat.service';
import { BadgeStatut } from '../badge-statut/badge-statut';
import { TextePlaque } from '../texte-plaque/texte-plaque';

type EtatPdf = 'chargement' | 'pdf' | 'recapitulatif';

/** En dessous de cette largeur : pas de lecteur PDF intégré, un récapitulatif à la place. */
const REQUETE_PETIT_ECRAN = '(width < 900px)';

/**
 * Refonte, « Mes contrats » : aperçu à droite du contrat choisi. Le PDF des conditions particulières en vigueur s'il
 * est disponible (mêmes appels qu'avant : fiche du contrat, puis téléchargement du document), sinon un récapitulatif.
 * Les actions existantes du contrat (raccourcis du statut) sont regroupées dessous.
 */
@Component({
  selector: 'iard-apercu-contrat',
  imports: [RouterLink, BadgeStatut, TextePlaque, NgTemplateOutlet],
  templateUrl: './apercu-contrat.html',
  styleUrl: './apercu-contrat.scss',
})
export class ApercuContrat {
  private readonly contrats = inject(ContratService);
  private readonly documents = inject(DocumentsContratService);
  private readonly sanitizer = inject(DomSanitizer);

  readonly contrat = input.required<ContratResume>();
  /** Fiche déjà chargée par la page (fiche contrat) : évite de la lire une seconde fois. */
  readonly fiche = input<FicheContrat | null>(null);
  /** Faux sur la fiche contrat, qui regroupe déjà les actions. */
  readonly actionsVisibles = input(true);

  protected readonly etat = signal<EtatPdf>('chargement');
  protected readonly adressePdf = signal<SafeResourceUrl | null>(null);
  private contenuPdf: Blob | null = null;
  private adresseBrute: string | null = null;

  /** Petit écran : récapitulatif au lieu du lecteur PDF ; « Imprimer » ouvre le PDF dans un nouvel onglet. */
  protected readonly petitEcran = signal(false);
  private readonly cadre = viewChild<ElementRef<HTMLIFrameElement>>('cadrePdf');

  protected readonly titre = computed(() => {
    const c = this.contrat();
    if (c.produit === 'HABITATION' && (c.typeLogement || c.ville)) {
      return [formaterNomPropre(c.typeLogement), c.ville].filter(Boolean).join(' · ');
    }
    return c.bienAssure ?? `Contrat ${c.numero}`;
  });
  /** Actions existantes du contrat, selon son statut (règles inchangées). */
  protected readonly actions = computed(() => raccourcisDuContrat(this.contrat()));

  protected readonly LIBELLES_PRODUIT = LIBELLES_PRODUIT;
  protected readonly libelleFormule = libelleFormule;
  protected readonly formaterDate = formaterDate;
  protected readonly formaterPrix = formaterPrix;

  constructor() {
    if (typeof matchMedia === 'function') {
      const requete = matchMedia(REQUETE_PETIT_ECRAN);
      const suivre = (): void => this.petitEcran.set(requete.matches);
      suivre();
      requete.addEventListener?.('change', suivre);
      inject(DestroyRef).onDestroy(() => requete.removeEventListener?.('change', suivre));
    }

    // À chaque contrat choisi : on cherche son PDF ; le précédent est abandonné et son adresse libérée.
    effect((surDemontage) => {
      const numero = this.contrat().numero;
      this.etat.set('chargement');
      this.adressePdf.set(null);
      this.contenuPdf = null;
      this.adresseBrute = null;
      let adresse: string | null = null;
      const prechargee = this.fiche();
      const source = prechargee ? of<ResultatFiche>({ statut: 'obtenu', fiche: prechargee }) : this.contrats.obtenirFiche(numero);
      const abonnement = source
        .pipe(
          switchMap((resultat) => {
            if (resultat.statut !== 'obtenu') return of(null);
            const versions = resultat.fiche.versionsConditionsParticulieres ?? [];
            const version = versions.find((v) => v.statut === 'EN_VIGUEUR') ?? versions[0];
            return version ? this.documents.telecharger(version.id) : of(null);
          }),
        )
        .subscribe((resultat) => {
          if (resultat?.statut === 'telecharge') {
            adresse = URL.createObjectURL(resultat.contenu);
            this.adresseBrute = adresse;
            this.contenuPdf = resultat.contenu;
            this.adressePdf.set(this.sanitizer.bypassSecurityTrustResourceUrl(adresse));
            this.etat.set('pdf');
          } else {
            this.etat.set('recapitulatif');
          }
        });
      surDemontage(() => {
        abonnement.unsubscribe();
        if (adresse) URL.revokeObjectURL(adresse);
      });
    });
  }

  protected telecharger(): void {
    if (this.contenuPdf) enregistrerFichier(this.contenuPdf, `${this.contrat().numero}.pdf`);
  }

  protected imprimer(): void {
    if (this.petitEcran()) {
      if (this.adresseBrute) window.open(this.adresseBrute, '_blank');
      return;
    }
    this.cadre()?.nativeElement.contentWindow?.print();
  }
}
