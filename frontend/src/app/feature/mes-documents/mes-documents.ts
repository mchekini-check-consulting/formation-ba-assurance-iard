import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { forkJoin, of } from 'rxjs';
import { Avenant, dateJjMmAaaa } from '../../core/model/avenant';
import { ContratResume } from '../../core/model/contrat';
import { normaliser } from '../../core/model/recherche';
import {
  DocumentClient,
  FORMATS_JUSTIFICATIF,
  MESSAGE_DOCUMENT_A_FOURNIR,
  MESSAGE_DOCUMENT_PERDU,
  PieceAFournir,
  clePiece,
  estPerdu,
  libelleCategorie,
} from '../../core/model/document';
import { ConnexionService } from '../../core/service/connexion.service';
import { ContratService } from '../../core/service/contrat.service';
import {
  DocumentsContratService,
  MESSAGE_EN_PREPARATION,
  MESSAGE_ERREUR_TELECHARGEMENT,
  enregistrerFichier,
} from '../../core/service/documents-contrat.service';
import { DocumentsService } from '../../core/service/documents.service';

/** US-23 : un avenant accepté et son contrat. */
interface AvenantDuContrat {
  numeroContrat: string;
  avenant: Avenant;
}

/** Documents d'une même souscription (même référence de devis). */
interface GroupeDocuments {
  referenceDevis: string;
  /** « Renault Clio · AB-004-CD · Contrat AE-… » (le bien assuré seulement s'il est connu), sinon « Souscription en cours ». */
  titre: string;
  documents: DocumentClient[];
  /** Correctif US-17 : pièces attendues jamais déposées (« Document à fournir »). */
  aFournir: PieceAFournir[];
}

export const TITRE_SOUSCRIPTION_EN_COURS = 'Souscription en cours';

/**
 * US-04, AC1 : les documents déposés par le client connecté, et seulement les siens.
 * US-18 (recette) : liste compacte, une ligne par document, regroupée par souscription. Le titre d'un groupe est le
 * numéro du contrat issu de la souscription (liste « Mes contrats », route existante) ; aucune référence technique
 * n'est affichée au client.
 * IA-241 : un justificatif perdu affiche « Ce document n'est plus disponible. Merci de le déposer à nouveau. » et se
 * dépose à nouveau sur sa ligne (bouton « Déposer à nouveau »).
 */
@Component({
  selector: 'iard-mes-documents',
  imports: [RouterLink],
  styleUrls: ['../mes-devis/mes-devis.scss', './mes-documents.scss'],
  templateUrl: './mes-documents.html',
})
export class MesDocuments {
  protected readonly liste = signal<DocumentClient[] | null>(null);
  protected readonly chargement = signal(true);
  protected readonly libelleCategorie = libelleCategorie;
  /** Numéro de contrat par référence de devis de souscription. */
  private readonly contratsParDevis = signal(new Map<string, string>());
  /** Véhicule ou logement assuré (déjà fourni par la liste des contrats), par numéro de contrat. */
  private readonly biensParContrat = signal(new Map<string, string>());
  private readonly documentsContrat = inject(DocumentsContratService);
  /** US-23 : avenants acceptés des contrats du client, avec leur PDF. */
  protected readonly avenants = signal<AvenantDuContrat[]>([]);
  protected readonly messagesAvenants = signal<Record<number, string>>({});
  protected readonly dateJjMmAaaa = dateJjMmAaaa;
  /** IA-241 : justificatifs perdus, à déposer à nouveau. */
  protected readonly estPerdu = estPerdu;
  protected readonly messagePerdu = MESSAGE_DOCUMENT_PERDU;
  protected readonly formats = FORMATS_JUSTIFICATIF;
  protected readonly depotEnCours = signal<number | null>(null);
  protected readonly messagesDepot = signal<Record<number, string>>({});
  private readonly documents = inject(DocumentsService);
  /** Correctif US-17 : pièces attendues jamais déposées, à déposer depuis leur ligne (« Déposer »). */
  protected readonly aFournir = signal<PieceAFournir[]>([]);
  protected readonly messageAFournir = MESSAGE_DOCUMENT_A_FOURNIR;
  protected readonly clePiece = clePiece;
  protected readonly depotPieceEnCours = signal<string | null>(null);
  protected readonly messagesPiece = signal<Record<string, string>>({});

  /** Groupes dans l'ordre du serveur (premier document de chaque souscription), puis les pièces à fournir.
   * Habitation : groupé par referenceDevis (UUID). Auto : groupé par numeroContrat. */
  protected readonly groupes = computed<GroupeDocuments[]>(() => {
    const contrats = this.contratsParDevis();
    const biens = this.biensParContrat();
    const groupes = new Map<string, GroupeDocuments>();
    const groupe = (reference: string, numeroConnu?: string): GroupeDocuments => {
      if (!groupes.has(reference)) {
        const numero = contrats.get(reference) ?? numeroConnu;
        groupes.set(reference, {
          referenceDevis: reference,
          titre: numero
            ? [biens.get(numero), `Contrat ${numero}`].filter(Boolean).join(' · ')
            : TITRE_SOUSCRIPTION_EN_COURS,
          documents: [],
          aFournir: [],
        });
      }
      return groupes.get(reference)!;
    };
    for (const document of this.liste() ?? []) {
      // Auto : groupé par numeroContrat ; habitation : groupé par referenceDevis
      const cle = document.numeroContrat ?? document.referenceDevis ?? '';
      groupe(cle, document.numeroContrat ?? undefined).documents.push(document);
    }
    for (const piece of this.aFournir()) {
      // Auto : referenceDevis null → clé = numeroContrat ; habitation : clé = referenceDevis
      groupe(piece.referenceDevis ?? piece.numeroContrat, piece.numeroContrat).aFournir.push(piece);
    }
    return [...groupes.values()];
  });

  protected readonly recherche = signal('');

  /** Groupes après recherche (type, nom de fichier, contrat) ; un groupe sans résultat disparaît. */
  protected readonly groupesAffiches = computed<GroupeDocuments[]>(() => {
    const requete = normaliser(this.recherche().trim());
    if (!requete) return this.groupes();
    const correspond = (...textes: string[]): boolean => normaliser(textes.join(' ')).includes(requete);
    return this.groupes()
      .map((groupe) => {
        // Le nom du contrat (titre du groupe) rend tous ses documents.
        if (correspond(groupe.titre)) return groupe;
        return {
          ...groupe,
          documents: groupe.documents.filter((d) => correspond(libelleCategorie(d.categorie), d.nomFichier)),
          aFournir: groupe.aFournir.filter((p) => correspond(libelleCategorie(p.categorie))),
        };
      })
      .filter((groupe) => groupe.documents.length > 0 || groupe.aFournir.length > 0);
  });

  protected readonly avenantsAffiches = computed(() => {
    const requete = normaliser(this.recherche().trim());
    if (!requete) return this.avenants();
    return this.avenants().filter((l) =>
      normaliser(`avenant ${l.avenant.numero} ${l.numeroContrat}`).includes(requete),
    );
  });

  protected readonly rienNeCorrespond = computed(
    () => this.groupesAffiches().length === 0 && this.avenantsAffiches().length === 0,
  );

  protected chercher(evenement: Event): void {
    this.recherche.set((evenement.target as HTMLInputElement).value);
  }

  /** Aucun document déposé ni à fournir. */
  protected readonly aucunDocument = computed(() => this.liste()?.length === 0 && this.aFournir().length === 0);

  constructor() {
    // Les contrats ne sont lus qu'avec le droit de les consulter (sinon le serveur refuserait l'accès, US-04).
    const peutLireContrats = inject(ConnexionService).aLeDroit('CONTRATS', 'CONSULTER');
    forkJoin({
      documents: this.documents.lister(),
      contrats: peutLireContrats ? inject(ContratService).lister() : of<ContratResume[] | null>([]),
      aFournir: this.documents.listerAFournir(),
    }).subscribe(({ documents, contrats, aFournir }) => {
      this.aFournir.set(documents === null ? [] : aFournir);
      this.contratsParDevis.set(
        new Map((contrats ?? []).filter((c) => c.referenceDevis).map((c) => [c.referenceDevis!, c.numero])),
      );
      this.biensParContrat.set(
        new Map((contrats ?? []).filter((c) => c.bienAssure).map((c) => [c.numero, c.bienAssure!])),
      );
      this.avenants.set(
        (contrats ?? []).flatMap((contrat) =>
          (contrat.avenants ?? []).map((avenant) => ({ numeroContrat: contrat.numero, avenant })),
        ),
      );
      this.chargement.set(false);
      this.liste.set(documents);
    });
  }

  /** IA-241 : dépose à nouveau le fichier choisi pour un justificatif perdu ; la ligne est mise à jour. */
  protected redeposer(document: DocumentClient, evenement: Event): void {
    const choix = evenement.target as HTMLInputElement;
    const fichier = choix.files?.[0];
    if (!fichier) return;
    this.depotEnCours.set(document.id);
    this.messagesDepot.update((messages) => ({ ...messages, [document.id]: '' }));
    this.documents.redeposer(document.id, fichier).subscribe((resultat) => {
      this.depotEnCours.set(null);
      choix.value = '';
      if ('document' in resultat) {
        this.liste.update((liste) => liste?.map((d) => (d.id === document.id ? resultat.document : d)) ?? liste);
        return;
      }
      this.messagesDepot.update((messages) => ({ ...messages, [document.id]: resultat.erreur }));
    });
  }

  /**
   * Correctif US-17 : premier dépôt d'une pièce jamais déposée. Après le dépôt, la pièce devient un document
   * déposé : sa ligne affiche « Ouvrir ».
   */
  protected deposerPiece(piece: PieceAFournir, evenement: Event): void {
    const choix = evenement.target as HTMLInputElement;
    const fichier = choix.files?.[0];
    if (!fichier) return;
    const cle = clePiece(piece);
    this.depotPieceEnCours.set(cle);
    this.messagesPiece.update((messages) => ({ ...messages, [cle]: '' }));
    this.documents.deposerPiece(piece, fichier).subscribe((resultat) => {
      this.depotPieceEnCours.set(null);
      choix.value = '';
      if ('document' in resultat) {
        this.aFournir.update((pieces) => pieces.filter((p) => clePiece(p) !== cle));
        this.liste.update((liste) => [...(liste ?? []), resultat.document]);
        return;
      }
      this.messagesPiece.update((messages) => ({ ...messages, [cle]: resultat.erreur }));
    });
  }

  /** US-23 : télécharge le PDF d'un avenant accepté (route de T-03, contrôle du propriétaire). */
  protected telechargerAvenant(ligne: AvenantDuContrat): void {
    const id = ligne.avenant.documentId;
    if (id === null) return;
    this.messagesAvenants.update((messages) => ({ ...messages, [id]: '' }));
    this.documentsContrat.telecharger(id).subscribe((resultat) => {
      if (resultat.statut === 'telecharge') {
        enregistrerFichier(resultat.contenu, `avenant-${ligne.avenant.numero}.pdf`);
        return;
      }
      const texte = resultat.statut === 'en-preparation' ? MESSAGE_EN_PREPARATION : MESSAGE_ERREUR_TELECHARGEMENT;
      this.messagesAvenants.update((messages) => ({ ...messages, [id]: texte }));
    });
  }
}
