import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { LIBELLES_PRODUIT } from '../../core/model/contrat';
import { formaterDate } from '../../core/model/devis-enregistre';
import {
  ContratFactures,
  EcheanceFacture,
  FactureClient,
  LIBELLES_STATUT_ECHEANCE,
  MESSAGE_ANNEE_NON_REGLEE,
  MESSAGE_AUCUNE_COTISATION,
  MesFactures as DonneesFactures,
  PeriodeFacture,
} from '../../core/model/facture';
import { formaterPrix } from '../../core/model/recommandation';
import { groupeStatut } from '../../core/model/statut-contrat';
import { normaliser } from '../../core/model/recherche';
import { ConnexionService } from '../../core/service/connexion.service';
import {
  DocumentsContratService,
  MESSAGE_EN_PREPARATION,
  MESSAGE_ERREUR_TELECHARGEMENT,
  enregistrerFichier,
} from '../../core/service/documents-contrat.service';
import { FacturesService, MESSAGE_ERREUR_FACTURE } from '../../core/service/factures.service';
import { BadgeStatut } from '../badge-statut/badge-statut';

/** Message affiché sous un contrat (génération) ou sous une facture (téléchargement). */
export interface Message {
  succes: boolean;
  texte: string;
}

/** Ancre d'un contrat dans la page (raccourci « Générer une facture » des contrats). */
export function ancreContrat(numero: string): string {
  return `contrat-${numero}`;
}

/** Message après « Générer une facture ». */
export function messageGeneration(numero: string, existante: boolean, disponible: boolean): string {
  const debut = existante
    ? `Cette facture a déjà été générée : ${numero}.`
    : `Votre facture ${numero} est générée.`;
  return disponible ? `${debut} Son téléchargement commence.` : `${debut} ${MESSAGE_EN_PREPARATION}`;
}

/**
 * US-22 : « Mes factures ». AC1 : échéancier de chaque contrat (date, montant TTC, statut), du plus récent au plus
 * ancien ; AC2 : « Générer une facture » pour une échéance ou une année de cotisation, puis téléchargement, et la
 * facture apparaît dans la liste ; AC4 : message tant qu'aucune cotisation n'a été émise.
 */
@Component({
  selector: 'iard-mes-factures',
  imports: [BadgeStatut, NgTemplateOutlet],
  styleUrls: ['../mes-devis/mes-devis.scss', './mes-factures.scss'],
  templateUrl: './mes-factures.html',
})
export class MesFactures {
  private readonly factures = inject(FacturesService);
  private readonly documents = inject(DocumentsContratService);
  private readonly route = inject(ActivatedRoute, { optional: true });

  protected readonly donnees = signal<DonneesFactures | null>(null);
  protected readonly chargement = signal(true);
  protected readonly recherche = signal('');
  /** Contrats après recherche (numéro, bien assuré, produit, numéro ou période de facture). */
  protected readonly contratsAffiches = computed(() => {
    const requete = normaliser(this.recherche().trim());
    const contrats = this.donnees()?.contrats ?? [];
    if (!requete) return contrats;
    return contrats.filter((contrat) =>
      normaliser(
        [
          contrat.numero,
          contrat.bienAssure ?? '',
          LIBELLES_PRODUIT[contrat.produit],
          ...contrat.factures.map((f) => `${f.numero} ${formaterDate(f.periodeDebut)} ${formaterDate(f.periodeFin)}`),
        ].join(' '),
      ).includes(requete),
    );
  });
  /** Contrats dont le détail est ouvert : un choix explicite du client, sinon ouvert seulement s'il n'y a qu'un contrat. */
  protected readonly depliages = signal<Record<string, boolean>>({});
  /** Contrats dont l'échéancier est affiché en entier. */
  protected readonly toutVoir = signal<Record<string, boolean>>({});
  protected readonly terminesDeplies = signal(false);

  /** Contrats en cours (y compris ceux à traiter), avant les contrats terminés. */
  protected readonly contratsEnCours = computed(() =>
    this.contratsAffiches().filter((c) => groupeStatut(c.statut) !== 'termines'),
  );
  protected readonly contratsTermines = computed(() =>
    this.contratsAffiches().filter((c) => groupeStatut(c.statut) === 'termines'),
  );
  /** Une recherche qui trouve un contrat terminé le montre sans qu'il faille ouvrir la section. */
  protected readonly terminesOuverts = computed(() => this.terminesDeplies() || this.recherche().trim() !== '');
  /** US-04 : le bouton n'est proposé qu'avec le droit de créer des documents (le serveur le vérifie aussi). */
  protected readonly peutGenerer = inject(ConnexionService).aLeDroit('DOCUMENTS', 'CREER');
  /** Clé de la génération en cours (un seul clic à la fois). */
  protected readonly enCours = signal<string | null>(null);
  /** Message de génération par numéro de contrat. */
  protected readonly messagesContrat = signal<Record<string, Message>>({});
  /** Message de téléchargement par numéro de facture. */
  protected readonly messagesFacture = signal<Record<string, Message>>({});

  protected readonly libellesProduit = LIBELLES_PRODUIT;
  protected readonly libellesStatut = LIBELLES_STATUT_ECHEANCE;
  protected readonly messageAucuneCotisation = MESSAGE_AUCUNE_COTISATION;
  protected readonly messageAnneeNonReglee = MESSAGE_ANNEE_NON_REGLEE;
  protected readonly formaterDate = formaterDate;
  protected readonly formaterPrix = formaterPrix;
  protected readonly ancreContrat = ancreContrat;

  constructor() {
    this.factures.lister().subscribe((donnees) => {
      this.donnees.set(donnees);
      this.chargement.set(false);
      // Raccourci « Générer une facture » d'un contrat : la page s'ouvre sur ce contrat.
      const fragment = this.route?.snapshot?.fragment;
      if (fragment) {
        // Le raccourci « Générer une facture » ouvre le contrat visé.
        if (fragment.startsWith('contrat-')) {
          this.depliages.update((d) => ({ ...d, [fragment.slice('contrat-'.length)]: true }));
        }
        setTimeout(() => document.getElementById(fragment)?.scrollIntoView?.());
      }
    });
  }

  protected libelleProduit(contrat: ContratFactures): string {
    return LIBELLES_PRODUIT[contrat.produit];
  }

  protected ouvert(numero: string): boolean {
    const choix = this.depliages()[numero];
    return choix ?? (this.donnees()?.contrats.length === 1);
  }

  protected basculer(numero: string): void {
    const actuel = this.ouvert(numero);
    this.depliages.update((d) => ({ ...d, [numero]: !actuel }));
  }

  protected basculerTermines(): void {
    this.terminesDeplies.update((v) => !v);
  }

  protected basculerEcheancier(numero: string): void {
    this.toutVoir.update((v) => ({ ...v, [numero]: !v[numero] }));
  }

  /** Prochaine échéance : la plus proche parmi celles à venir. */
  protected prochaineEcheance(contrat: ContratFactures): EcheanceFacture | null {
    const aVenir = contrat.echeances.filter((e) => e.statut === 'A_VENIR').sort((a, b) => a.date.localeCompare(b.date));
    return aVenir[0] ?? null;
  }

  /** Échéancier replié : les 3 prochaines échéances (à défaut, les plus récentes), dans l'ordre d'affichage. */
  protected echeancesVisibles(contrat: ContratFactures): EcheanceFacture[] {
    if (this.toutVoir()[contrat.numero]) return contrat.echeances;
    const aVenir = contrat.echeances.filter((e) => e.statut === 'A_VENIR').sort((a, b) => a.date.localeCompare(b.date));
    const retenues = aVenir.slice(0, 3);
    if (retenues.length < 3) {
      const passees = contrat.echeances.filter((e) => e.statut !== 'A_VENIR');
      retenues.push(...passees.slice(0, 3 - retenues.length));
    }
    return contrat.echeances.filter((e) => retenues.includes(e));
  }

  protected echeancesMasquees(contrat: ContratFactures): number {
    return contrat.echeances.length - this.echeancesVisibles(contrat).length;
  }

  protected chercher(evenement: Event): void {
    this.recherche.set((evenement.target as HTMLInputElement).value);
  }

  /** Recette point 3 : la facture (de la liste du contrat) qui couvre déjà une échéance ou une année. */
  protected factureDe(contrat: ContratFactures, numero: string): FactureClient | null {
    return contrat.factures.find((facture) => facture.numero === numero) ?? null;
  }

  protected cle(contrat: ContratFactures, periode: PeriodeFacture, date: string): string {
    return `${contrat.numero}|${periode}|${date}`;
  }

  protected generer(contrat: ContratFactures, periode: PeriodeFacture, date: string): void {
    if (this.enCours()) return;
    this.enCours.set(this.cle(contrat, periode, date));
    this.messagesContrat.update((messages) => ({ ...messages, [contrat.numero]: { succes: true, texte: '' } }));
    this.factures.generer(contrat.numero, periode, date).subscribe((resultat) => {
      this.enCours.set(null);
      if (resultat.statut === 'genere') {
        const { facture, existante, disponible } = resultat.generation;
        this.ajouter(contrat.numero, facture, periode, date);
        this.messageContrat(contrat.numero, true, messageGeneration(facture.numero, existante, disponible));
        if (disponible) {
          this.telecharger(facture);
        }
      } else if (resultat.statut === 'erreur-technique') {
        this.messageContrat(contrat.numero, false, MESSAGE_ERREUR_FACTURE);
      } else {
        this.messageContrat(contrat.numero, false, resultat.message);
      }
    });
  }

  protected telecharger(facture: FactureClient): void {
    if (facture.documentId === null) return;
    this.messagesFacture.update((messages) => ({ ...messages, [facture.numero]: { succes: true, texte: '' } }));
    this.documents.telecharger(facture.documentId).subscribe((resultat) => {
      if (resultat.statut === 'telecharge') {
        enregistrerFichier(resultat.contenu, `${facture.numero}.pdf`);
        return;
      }
      const texte = resultat.statut === 'en-preparation' ? MESSAGE_EN_PREPARATION : MESSAGE_ERREUR_TELECHARGEMENT;
      this.messagesFacture.update((messages) => ({ ...messages, [facture.numero]: { succes: false, texte } }));
    });
  }

  /**
   * AC2 : la facture apparaît dans la liste (une seule fois), la plus récente période d'abord, et l'échéance ou
   * l'année propose désormais son téléchargement.
   */
  private ajouter(numeroContrat: string, facture: FactureClient, periode: PeriodeFacture, date: string): void {
    this.donnees.update((donnees) => {
      if (!donnees) return donnees;
      return {
        aucuneCotisation: false,
        contrats: donnees.contrats.map((contrat) => {
          if (contrat.numero !== numeroContrat) return contrat;
          const autres = contrat.factures.filter((une) => une.numero !== facture.numero);
          const factures = [facture, ...autres].sort((a, b) => b.periodeFin.localeCompare(a.periodeFin));
          const echeances = contrat.echeances.map((echeance) =>
            periode === 'ECHEANCE' && echeance.date === date ? { ...echeance, facture: facture.numero } : echeance,
          );
          const annees = contrat.annees.map((annee) =>
            periode === 'ANNEE' && annee.debut === date ? { ...annee, facture: facture.numero } : annee,
          );
          return { ...contrat, factures, echeances, annees };
        }),
      };
    });
  }

  private messageContrat(numero: string, succes: boolean, texte: string): void {
    this.messagesContrat.update((messages) => ({ ...messages, [numero]: { succes, texte } }));
  }
}
