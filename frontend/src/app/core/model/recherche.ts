/** Sans accent ni majuscule : « Sérénité » se trouve avec « serenite ». Sert aux recherches des listes. */
export function normaliser(texte: string): string {
  return texte
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLowerCase();
}
