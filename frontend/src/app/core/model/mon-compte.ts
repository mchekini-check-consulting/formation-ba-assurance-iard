// US-66 « Mon compte » : informations personnelles et règles de saisie, séparées de l'écran pour les tester une par une.
import { Civilite, normaliserTelephone } from './informations';

/** AC1 : ce que le serveur renvoie ; une information jamais saisie est vide (null). */
export interface MonCompte {
  email: string;
  dateNaissance: string | null;
  civilite: Civilite | null;
  prenom: string | null;
  nom: string | null;
  telephone: string | null;
  adresse: string | null;
  codePostal: string | null;
  ville: string | null;
}

/** Les champs modifiables. L'e-mail et la date de naissance n'en font pas partie (RG2, RG3). */
export interface SaisieCompte {
  civilite: Civilite | null;
  prenom: string;
  nom: string;
  telephone: string;
  adresse: string;
  codePostal: string;
  ville: string;
}

export type ChampCompte = keyof SaisieCompte;
export type ErreursCompte = Partial<Record<ChampCompte, string>>;

export const MESSAGE_ENREGISTRE = 'Vos informations ont été enregistrées.';
export const MESSAGE_NON_ENREGISTRE =
  "Vos informations n'ont pas pu être enregistrées. Réessayez dans quelques instants.";

/** Message sous chaque champ obligatoire laissé vide. */
const MESSAGES_VIDES: Record<ChampCompte, string> = {
  civilite: 'Choisissez votre civilité.',
  prenom: 'Indiquez votre prénom.',
  nom: 'Indiquez votre nom.',
  telephone: 'Indiquez votre numéro de téléphone.',
  adresse: 'Indiquez votre adresse.',
  codePostal: 'Indiquez votre code postal.',
  ville: 'Indiquez votre ville.',
};

const FORMATS: Partial<Record<ChampCompte, { valide: (valeur: string) => boolean; message: string }>> = {
  // AC3 : 10 chiffres commençant par 0 ; les espaces sont acceptés à la saisie.
  telephone: {
    valide: (valeur) => /^0\d{9}$/.test(normaliserTelephone(valeur)),
    message: 'Saisissez un numéro à 10 chiffres commençant par 0, par exemple 06 12 34 56 78.',
  },
  codePostal: {
    valide: (valeur) => /^\d{5}$/.test(valeur.trim()),
    message: 'Saisissez un code postal à 5 chiffres.',
  },
};

export function saisieDepuis(compte: MonCompte): SaisieCompte {
  return {
    civilite: compte.civilite,
    prenom: compte.prenom ?? '',
    nom: compte.nom ?? '',
    telephone: compte.telephone ?? '',
    adresse: compte.adresse ?? '',
    codePostal: compte.codePostal ?? '',
    ville: compte.ville ?? '',
  };
}

/** AC3 : une erreur par champ en faute ; aucun champ en faute : objet vide. */
export function erreursCompte(saisie: SaisieCompte): ErreursCompte {
  const erreurs: ErreursCompte = {};
  for (const champ of Object.keys(MESSAGES_VIDES) as ChampCompte[]) {
    const valeur = (saisie[champ] ?? '').trim();
    const format = FORMATS[champ];
    if (!valeur) {
      erreurs[champ] = MESSAGES_VIDES[champ];
    } else if (format && !format.valide(valeur)) {
      erreurs[champ] = format.message;
    }
  }
  return erreurs;
}

/** Ce qui est envoyé au serveur : sans espaces en trop, téléphone sans espaces. */
export function aEnregistrer(saisie: SaisieCompte): SaisieCompte {
  return {
    civilite: saisie.civilite,
    prenom: saisie.prenom.trim(),
    nom: saisie.nom.trim(),
    telephone: normaliserTelephone(saisie.telephone),
    adresse: saisie.adresse.trim(),
    codePostal: saisie.codePostal.trim(),
    ville: saisie.ville.trim(),
  };
}
