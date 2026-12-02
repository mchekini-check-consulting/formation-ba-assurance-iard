/** US-04 : un document déposé par le client (US-13). */
export interface DocumentClient {
  id: number;
  referenceDevis: string;
  categorie: string;
  typeDocument: string;
  nomFichier: string;
  typeFichier: string;
  taille: number;
  /** IA-241 : DISPONIBLE, ou FICHIER_PERDU (le fichier a disparu : le client doit le déposer à nouveau). */
  statut?: string;
  /** US-69 : non null pour les justificatifs auto (pas de referenceDevis dans ce cas). */
  numeroContrat?: string;
}

/** IA-241 : message affiché au client pour un justificatif perdu (jamais d'erreur technique). */
export const MESSAGE_DOCUMENT_PERDU = "Ce document n'est plus disponible. Merci de le déposer à nouveau.";

/** IA-241 : message si le nouveau dépôt n'a pas abouti sans explication du serveur. */
export const MESSAGE_ERREUR_DEPOT = "Votre document n'a pas pu être déposé. Réessayez dans quelques instants.";

/** Formats acceptés pour un justificatif (US-13, RG4). */
export const FORMATS_JUSTIFICATIF = '.pdf,.jpg,.jpeg,.png';

export function estPerdu(document: DocumentClient): boolean {
  return document.statut === 'FICHIER_PERDU';
}

const LIBELLES_CATEGORIE: Record<string, string> = {
  identite: "Pièce d'identité",
  domicile: 'Justificatif de domicile',
  permis: 'Permis de conduire du conducteur principal',
  carte_grise: 'Carte grise du véhicule assuré',
  releve_info: "Relevé d'information de votre précédent assureur",
};

export function libelleCategorie(categorie: string): string {
  return LIBELLES_CATEGORIE[categorie] ?? categorie;
}

/** Correctif US-17 / US-69 : pièce attendue d'un contrat habitation ou auto, jamais déposée (« Document à fournir »). */
export interface PieceAFournir {
  /** UUID pour l'habitation ; null pour l'auto. */
  referenceDevis: string | null;
  numeroContrat: string;
  categorie: string;
}

/** Correctif US-17 : mention d'une pièce jamais déposée dans « Mes documents ». */
export const MESSAGE_DOCUMENT_A_FOURNIR = 'Document à fournir';

/** Clé d'une pièce à fournir : UUID souscription pour l'habitation, numéro contrat pour l'auto. */
export function clePiece(piece: PieceAFournir): string {
  return `${piece.referenceDevis ?? piece.numeroContrat}:${piece.categorie}`;
}
