// US-68 : devis auto du client, dans « Mes devis », sa page de détail et son PDF.

/** Une ligne de « Mes devis » pour un devis auto. */
export interface DevisAutoResume {
  id: number;
  numero: string;
  marque: string;
  modele: string;
  /** Libellé de la formule (Tiers, Intermédiaire, Tous risques). */
  formule: string;
  prixMensuel: number;
  dateFinValidite: string;
  dateCreation: string;
  expire: boolean;
  devenuContrat: boolean;
}

export interface DevisAutoDetail {
  id: number;
  numero: string;
  vehicule: { marque: string; modele: string; version: string | null; immatriculation: string | null };
  conducteur: { nom: string; datePermis: string | null; bonusMalus: number | null };
  formule: string;
  garanties: string[];
  options: string[];
  franchise: string;
  prixMensuel: number;
  prixAnnuel: number;
  dateCreation: string;
  dateFinValidite: string;
  expire: boolean;
  devenuContrat: boolean;
}

export const MENTION_DEVIS_AUTO_EXPIRE = 'Expiré, prix plus garanti';
export const ADRESSE_NOUVEAU_DEVIS_AUTO = '/devis-auto/vehicule';
export const ADRESSE_NOUVEAU_DEVIS_HABITATION = '/devis/logement';

/** Date et heure reçues au format ISO, affichées 05/12/2026. */
export function formaterDateIso(dateHeure: string): string {
  return dateHeure.slice(0, 10).split('-').reverse().join('/');
}

/** Coefficient bonus-malus à la française : 0,95 (deux décimales, virgule). */
export function formaterBonusMalus(valeur: number): string {
  return valeur.toFixed(2).replace('.', ',');
}
