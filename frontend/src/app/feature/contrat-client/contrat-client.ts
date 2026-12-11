import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { ANCRE_VERSIONS, CHEMIN_AVENANT, raccourcisDuContrat } from '../../core/config/raccourcis';
import { Avenant, LIBELLES_STATUT_AVENANT, dateJjMmAaaa, montantTtc } from '../../core/model/avenant';
import { AvenantService } from '../../core/service/avenant.service';
import {
  ContratResume,
  DocumentContrat,
  FicheContrat,
  LIBELLES_PRODUIT,
  LIBELLES_STATUT_VERSION,
  Regeneration,
  VersionDocument,
  dateFrancaise,
  libelleFormule,
  libelleGarantie,
  libelleMotif,
} from '../../core/model/contrat';
import { formaterDate } from '../../core/model/devis-enregistre';
import { formaterPrix } from '../../core/model/recommandation';
import { decrireStatut } from '../../core/model/statut-contrat';
import { ContratService } from '../../core/service/contrat.service';
import {
  DocumentsContratService,
  MESSAGE_EN_PREPARATION,
  MESSAGE_ERREUR_TELECHARGEMENT,
  enregistrerFichier,
} from '../../core/service/documents-contrat.service';
import { ApercuContrat } from '../apercu-contrat/apercu-contrat';
import { BadgeStatut } from '../badge-statut/badge-statut';
import { TextePlaque } from '../texte-plaque/texte-plaque';

/** Ancienne adresse de la fiche (US-04) : la référence du devis de souscription, un UUID. */
const REFERENCE_DEVIS = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/**
 * US-18, AC3 : fiche d'un contrat habitation ou auto (garanties, bien assuré, statut, documents), par son numéro.
 * L'ancienne adresse par référence de devis redirige vers la fiche par numéro du même contrat, après le contrôle
 * d'accès du serveur. Le contrat d'un autre client est refusé par le serveur (AC7).
 */
@Component({
  selector: 'iard-contrat-client',
  imports: [RouterLink, BadgeStatut, TextePlaque, ApercuContrat],
  styleUrls: ['../mes-devis/mes-devis.scss', './contrat-client.scss'],
  templateUrl: './contrat-client.html',
})
export class ContratClient {
  private readonly contrats = inject(ContratService);
  private readonly avenants = inject(AvenantService);
  private readonly documents = inject(DocumentsContratService);
  private readonly router = inject(Router);

  protected readonly fiche = signal<FicheContrat | null>(null);
  protected readonly erreur = signal<string | null>(null);
  /** Message de téléchargement par document. */
  protected readonly messages = signal<Record<number, string>>({});

  protected readonly statut = computed(() => {
    const fiche = this.fiche();
    return fiche ? decrireStatut(fiche.statut) : null;
  });
  /**
   * AC2 : raccourcis de la fiche. « Voir mon contrat » n'a pas lieu d'être ici, et la régénération a son bouton dans
   * la section « Versions » (US-21).
   */
  protected readonly raccourcis = computed(() => {
    const fiche = this.fiche();
    if (!fiche) return [];
    // US-23 : l'avenant en attente a son propre bandeau (Relire et accepter, Abandonner).
    return raccourcisDuContrat(fiche).filter(
      (raccourci) => !['detail', 'regenerer', 'relireAvenant'].includes(raccourci.action),
    );
  });
  /** US-23, AC5 : l'avenant en attente du contrat. */
  protected readonly avenantEnAttente = computed(
    () => this.fiche()?.avenants?.find((avenant) => avenant.statut === 'EN_ATTENTE') ?? null,
  );
  protected readonly abandonEnCours = signal(false);
  /** US-23 : message après l'abandon d'un avenant. */
  protected readonly messageAvenant = signal<{ succes: boolean; texte: string } | null>(null);
  /** US-67, AC2 : case à cocher « J'ai lu et j'accepte les nouvelles conditions générales ». */
  protected readonly cgAcceptee = signal(false);
  protected readonly acceptationCgEnCours = signal(false);
  /** US-67, AC2 : message après l'acceptation des nouvelles CG. */
  protected readonly messageCgAcceptation = signal<{ succes: boolean; texte: string } | null>(null);
  /** US-67, AC2 : document des conditions générales (nouvelles CG à accepter), pour le téléchargement. */
  protected readonly documentCgActuelle = computed(
    () => this.fiche()?.documents.find((doc) => doc.type === 'CONDITIONS_GENERALES') ?? null,
  );
  protected readonly CHEMIN_AVENANT = CHEMIN_AVENANT;
  protected readonly LIBELLES_STATUT_AVENANT = LIBELLES_STATUT_AVENANT;
  protected readonly montantTtc = montantTtc;
  protected readonly dateJjMmAaaa = dateJjMmAaaa;
  /** US-21, RG2 : régénération possible seulement si le réglage la dit livrée et si le statut la permet (RG3). */
  protected readonly peutRegenerer = computed(() => {
    const fiche = this.fiche();
    return !!fiche && raccourcisDuContrat(fiche).some((raccourci) => raccourci.action === 'regenerer');
  });
  /** US-21 : version en vigueur des conditions particulières. */
  protected readonly versionEnVigueur = computed(
    () => this.fiche()?.versionsConditionsParticulieres.find((version) => version.statut === 'EN_VIGUEUR') ?? null,
  );
  /**
   * US-21 (recette) : le bouton n'est proposé que si une donnée a changé depuis la version en vigueur ; sinon un
   * message indique que les conditions particulières sont à jour.
   */
  protected readonly aJour = computed(() => !!this.fiche()?.conditionsParticulieresAJour && !!this.versionEnVigueur());
  protected readonly messageAJour = computed(() => {
    const version = this.versionEnVigueur();
    if (!version || !this.aJour()) return null;
    const date = dateFrancaise(version.genereLe ?? version.dateCreation);
    return `Vos conditions particulières sont à jour (version ${version.version}${date ? `, générée le ${date}` : ''}).`;
  });
  protected readonly regenerationEnCours = signal(false);
  /** US-21, AC3 : message après une demande de régénération. */
  protected readonly messageRegeneration = signal<{ succes: boolean; texte: string } | null>(null);
  protected readonly LIBELLES_STATUT_VERSION = LIBELLES_STATUT_VERSION;

  protected readonly LIBELLES_PRODUIT = LIBELLES_PRODUIT;
  protected readonly libelleFormule = libelleFormule;
  protected readonly libelleGarantie = libelleGarantie;
  protected readonly formaterDate = formaterDate;
  protected readonly formaterPrix = formaterPrix;

  private readonly route = inject(ActivatedRoute);

  /** Grand écran : l'aperçu du contrat (PDF) s'affiche à droite, comme dans « Mes contrats ». */
  protected readonly grandEcran = signal(false);
  /** Résumé du contrat pour l'aperçu, tiré de la fiche déjà chargée. */
  protected readonly resume = computed<ContratResume | null>(() => {
    const f = this.fiche();
    if (!f) return null;
    const vehicule = f.vehicule
      ? [[f.vehicule.marque, f.vehicule.modele].filter(Boolean).join(' '), f.vehicule.immatriculation]
          .filter(Boolean)
          .join(' · ')
      : null;
    return {
      referenceDevis: f.referenceDevis,
      numero: f.numero,
      produit: f.produit,
      statut: f.statut,
      formule: f.formule,
      bienAssure: vehicule ?? f.logement?.adresse ?? null,
      typeLogement: f.logement?.type ?? null,
      ville: f.logement?.ville ?? null,
      cotisationMensuelle: f.cotisationMensuelle,
      dateEffet: f.dateEffet,
      dateEcheance: f.dateEcheance,
      dateFin: f.dateFin,
      ibanMasque: f.paiement.ibanMasque,
    };
  });

  constructor() {
    if (typeof matchMedia === 'function') {
      const requete = matchMedia('(width >= 1100px)');
      const suivre = (): void => this.grandEcran.set(requete.matches);
      suivre();
      requete.addEventListener?.('change', suivre);
      inject(DestroyRef).onDestroy(() => requete.removeEventListener?.('change', suivre));
    }
    this.route.paramMap
      .pipe(takeUntilDestroyed())
      .subscribe((parametres) => this.ouvrir(parametres.get('numero') ?? ''));
  }

  private ouvrir(identifiant: string): void {
    this.fiche.set(null);
    this.erreur.set(null);
    this.messages.set({});
    this.messageRegeneration.set(null);
    this.messageAvenant.set(null);
    this.cgAcceptee.set(false);
    this.messageCgAcceptation.set(null);
    if (REFERENCE_DEVIS.test(identifiant)) {
      this.redirigerVersLeNumero(identifiant);
      return;
    }
    this.charger(identifiant, true);
  }

  /** Lit la fiche ; à l'ouverture depuis le raccourci « Régénérer mon contrat », affiche la section « Versions ». */
  private charger(numero: string, ouverture: boolean): void {
    this.contrats.obtenirFiche(numero).subscribe((resultat) => {
      if (resultat.statut === 'obtenu') {
        this.fiche.set(resultat.fiche);
        if (ouverture && this.route.snapshot?.fragment === ANCRE_VERSIONS) {
          setTimeout(() => document.getElementById(ANCRE_VERSIONS)?.scrollIntoView?.());
        }
      } else if (resultat.statut === 'introuvable') {
        this.erreur.set('Ce contrat est introuvable.');
      } else {
        this.erreur.set("Ce contrat n'a pas pu être chargé. Réessayez dans quelques instants.");
      }
    });
  }

  /** Compatibilité : /espace-client/contrats/<référence du devis> → /espace-client/contrats/<numéro>. */
  private redirigerVersLeNumero(referenceDevis: string): void {
    this.contrats.obtenir(referenceDevis).subscribe((resultat) => {
      if (resultat.statut === 'obtenu') {
        void this.router.navigate(['/espace-client/contrats', resultat.contrat.numero], { replaceUrl: true });
      } else if (resultat.statut === 'introuvable') {
        this.erreur.set('Ce contrat est introuvable.');
      } else {
        this.erreur.set("Ce contrat n'a pas pu être chargé. Réessayez dans quelques instants.");
      }
    });
  }

  /** US-21, AC1 et AC3 : régénère les conditions particulières, confirme, puis relit les versions (AC2). */
  protected regenerer(): void {
    const fiche = this.fiche();
    if (!fiche || this.regenerationEnCours()) return;
    this.regenerationEnCours.set(true);
    this.messageRegeneration.set(null);
    this.contrats.regenerer(fiche.numero).subscribe((resultat) => {
      this.regenerationEnCours.set(false);
      if (resultat.statut === 'regenere') {
        this.messageRegeneration.set({ succes: true, texte: messageDeConfirmation(resultat.regeneration) });
        this.charger(fiche.numero, false);
      } else if (resultat.statut === 'a-jour') {
        // Une donnée était revenue à l'identique entre-temps : on relit la fiche, qui affiche « à jour ».
        this.messageRegeneration.set({ succes: true, texte: resultat.message });
        this.charger(fiche.numero, false);
      } else if (resultat.statut === 'trop-tot' || resultat.statut === 'impossible') {
        this.messageRegeneration.set({ succes: false, texte: resultat.message });
      } else {
        this.messageRegeneration.set({
          succes: false,
          texte: "La régénération n'a pas pu aboutir. Réessayez dans quelques instants.",
        });
      }
    });
  }

  /** US-23, AC5 : abandonne l'avenant en attente, puis relit la fiche (sans recharger la page). */
  protected abandonnerAvenant(): void {
    const fiche = this.fiche();
    if (!fiche || this.abandonEnCours()) return;
    this.abandonEnCours.set(true);
    this.messageAvenant.set(null);
    this.avenants.abandonner(fiche.numero).subscribe((resultat) => {
      this.abandonEnCours.set(false);
      if (resultat.statut === 'abandonne') {
        this.messageAvenant.set({
          succes: true,
          texte: `Votre avenant ${resultat.avenant.numero} est abandonné : votre contrat reste aux conditions actuelles.`,
        });
        this.charger(fiche.numero, false);
      } else {
        this.messageAvenant.set({ succes: false, texte: resultat.message });
      }
    });
  }

  /** US-67, AC2 : accepte les nouvelles conditions générales, confirme, puis relit la fiche. */
  protected accepterCg(): void {
    const fiche = this.fiche();
    if (!fiche || !this.cgAcceptee() || this.acceptationCgEnCours()) return;
    this.acceptationCgEnCours.set(true);
    this.messageCgAcceptation.set(null);
    this.contrats.accepterConditionsGenerales(fiche.numero).subscribe((resultat) => {
      this.acceptationCgEnCours.set(false);
      if (resultat.statut === 'accepte') {
        this.cgAcceptee.set(false);
        this.messageCgAcceptation.set({ succes: true, texte: messageAcceptationCg(resultat.regeneration) });
        this.charger(fiche.numero, false);
      } else if (resultat.statut === 'sans-proposition') {
        this.messageCgAcceptation.set({ succes: false, texte: resultat.message });
      } else {
        this.messageCgAcceptation.set({
          succes: false,
          texte: "L'acceptation n'a pas pu aboutir. Réessayez dans quelques instants.",
        });
      }
    });
  }

  /** Recette US-23 : seul un avenant accepté (avec son PDF) se télécharge. */
  protected avenantTelechargeable(avenant: Avenant): boolean {
    return avenant.statut === 'ACCEPTE' && avenant.documentId !== null;
  }

  /** US-23 : le PDF d'un avenant accepté. */
  protected telechargerAvenant(avenant: Avenant): void {
    if (!this.avenantTelechargeable(avenant) || avenant.documentId === null) return;
    this.telecharger({
      id: avenant.documentId,
      type: 'AVENANT',
      libelle: `Avenant ${avenant.numero}`,
      version: 1,
      dateCreation: avenant.accepteLe,
    });
  }

  /** AC2 : chaque version (en vigueur ou remplacée) se télécharge par la route de T-03. */
  protected telechargerVersion(version: VersionDocument): void {
    this.telecharger({
      id: version.id,
      type: 'CONDITIONS_PARTICULIERES',
      libelle: 'Conditions particulières',
      version: version.version,
      dateCreation: version.dateCreation,
    });
  }

  protected readonly dateFrancaise = dateFrancaise;
  protected readonly libelleMotif = libelleMotif;

  protected telecharger(document: DocumentContrat): void {
    const fiche = this.fiche();
    this.messages.update((messages) => ({ ...messages, [document.id]: '' }));
    this.documents.telecharger(document.id).subscribe((resultat) => {
      if (resultat.statut === 'telecharge') {
        enregistrerFichier(resultat.contenu, nomDuFichier(document, fiche?.numero ?? ''));
        return;
      }
      const message = resultat.statut === 'en-preparation' ? MESSAGE_EN_PREPARATION : MESSAGE_ERREUR_TELECHARGEMENT;
      this.messages.update((messages) => ({ ...messages, [document.id]: message }));
    });
  }
}

/** US-21, AC3 : confirmation, selon que le PDF est prêt et que l'e-mail est parti. */
export function messageDeConfirmation(regeneration: Regeneration): string {
  const debut = `Vos conditions particulières sont régénérées (version ${regeneration.version}).`;
  if (!regeneration.disponible) {
    return `${debut} Le document est en préparation : il sera téléchargeable dans quelques minutes.`;
  }
  if (regeneration.emailEnvoye) {
    return `${debut} Nous vous les avons aussi envoyées par e-mail.`;
  }
  return `${debut} L'envoi par e-mail n'a pas abouti : téléchargez-les ci-dessous.`;
}

/** US-67, AC2 : confirmation d'acceptation des CG, selon que les CP sont prêtes et l'e-mail parti. */
export function messageAcceptationCg(regeneration: Regeneration): string {
  const debut = `Vos nouvelles conditions générales sont acceptées (version ${regeneration.version}).`;
  if (!regeneration.disponible) {
    return `${debut} Les conditions particulières mises à jour sont en préparation.`;
  }
  if (regeneration.emailEnvoye) {
    return `${debut} Vos nouvelles conditions particulières vous ont été envoyées par e-mail.`;
  }
  return `${debut} Téléchargez vos nouvelles conditions particulières ci-dessous.`;
}

function nomDuFichier(document: DocumentContrat, numero: string): string {
  const type = document.libelle
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replace(/[^a-zA-Z0-9]+/g, '-')
    .replace(/^-|-$/g, '')
    .toLowerCase();
  return `${type}-${numero}-v${document.version}.pdf`;
}
