import { normaliser } from './recherche';

describe('normaliser', () => {
  it('retire les accents et les majuscules', () => {
    expect(normaliser('Sérénité À Créteil')).toBe('serenite a creteil');
  });

  it('laisse le reste du texte intact', () => {
    expect(normaliser('AE-RECETTE-A03 · 45,00')).toBe('ae-recette-a03 · 45,00');
  });
});
