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
};

export function libelleCategorie(categorie: string): string {
  return LIBELLES_CATEGORIE[categorie] ?? categorie;
}

/** Correctif US-17 : pièce attendue d'un contrat habitation, jamais déposée (« Document à fournir »). */
export interface PieceAFournir {
  referenceDevis: string;
  numeroContrat: string;
  categorie: string;
}

/** Correctif US-17 : mention d'une pièce jamais déposée dans « Mes documents ». */
export const MESSAGE_DOCUMENT_A_FOURNIR = 'Document à fournir';

/** Correctif US-17 : clé d'une pièce à fournir (souscription + catégorie). */
export function clePiece(piece: PieceAFournir): string {
  return `${piece.referenceDevis}:${piece.categorie}`;
}
