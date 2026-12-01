import { MonCompte, SaisieCompte, aEnregistrer, erreursCompte, saisieDepuis } from './mon-compte';

const VALIDE: SaisieCompte = {
  civilite: 'madame',
  prenom: 'Camille',
  nom: 'Durand',
  telephone: '06 12 34 56 70',
  adresse: '8 allée des Tests',
  codePostal: '33000',
  ville: 'Bordeaux',
};

describe('US-66 : règles de saisie de « Mon compte »', () => {
  it('AC3 : une saisie complète et correcte n’a aucune erreur (espaces acceptés dans le téléphone)', () => {
    expect(erreursCompte(VALIDE)).toEqual({});
  });

  it('AC3 : chaque champ obligatoire vide a son message', () => {
    const vide = saisieDepuis({
      email: 'a@exemple.fr',
      dateNaissance: null,
      civilite: null,
      prenom: null,
      nom: null,
      telephone: null,
      adresse: null,
      codePostal: null,
      ville: null,
    } satisfies MonCompte);

    expect(Object.keys(erreursCompte(vide))).toEqual([
      'civilite',
      'prenom',
      'nom',
      'telephone',
      'adresse',
      'codePostal',
      'ville',
    ]);
    expect(erreursCompte(vide).ville).toBe('Indiquez votre ville.');
  });

  it('un champ rempli d’espaces est vide', () => {
    expect(erreursCompte({ ...VALIDE, nom: '   ' }).nom).toBe('Indiquez votre nom.');
  });

  it.each(['061234567', '06123456789', '1612345678', '06 12 34 56 7a', '+33612345678'])(
    'AC3 : téléphone refusé : %s',
    (telephone) => {
      expect(erreursCompte({ ...VALIDE, telephone }).telephone).toContain('10 chiffres commençant par 0');
    },
  );

  it.each(['3300', '330000', '33A00'])('AC3 : code postal refusé : %s', (codePostal) => {
    expect(erreursCompte({ ...VALIDE, codePostal }).codePostal).toBe('Saisissez un code postal à 5 chiffres.');
  });

  it('envoie le téléphone sans espaces et les textes sans espaces en trop', () => {
    expect(aEnregistrer({ ...VALIDE, prenom: ' Camille ', codePostal: ' 33000 ' })).toEqual({
      ...VALIDE,
      telephone: '0612345670',
    });
  });
});
