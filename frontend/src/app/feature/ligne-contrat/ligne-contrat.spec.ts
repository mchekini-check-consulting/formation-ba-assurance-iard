import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ContratResume } from '../../core/model/contrat';
import { CONTRAT_AUTO, CONTRAT_HABITATION } from '../../core/model/contrat.exemples';
import { LigneContrat } from './ligne-contrat';

describe('LigneContrat (refonte)', () => {
  let fixture: ComponentFixture<LigneContrat>;
  let ligne: HTMLElement;

  const afficher = (contrat: ContratResume, selectionne = false): void => {
    fixture.componentRef.setInput('contrat', contrat);
    fixture.componentRef.setInput('selectionne', selectionne);
    fixture.detectChanges();
    ligne = fixture.nativeElement as HTMLElement;
  };
  const texte = (selecteur: string): string =>
    (ligne.querySelector(selecteur)?.textContent ?? '').replace(/\s+/g, ' ').trim();

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    fixture = TestBed.createComponent(LigneContrat);
  });

  it('habitation : bien assuré, produit, formule, numéro, statut et prix mensuel', () => {
    afficher(CONTRAT_HABITATION);

    expect(texte('.ligne__titre')).toBe('Appartement · Créteil');
    expect(texte('.ligne__detail')).toBe('Habitation · Formule Confort · N° AE-2026-000001');
    expect(texte('.badge-statut')).toBe('Actif');
    expect(texte('.ligne__prix')).toBe('14,90 €/mois');
  });

  it('auto : le véhicule en titre', () => {
    afficher(CONTRAT_AUTO);

    expect(texte('.ligne__titre')).toBe('Renault Clio · AB-003-CD');
    expect(texte('.ligne__detail')).toContain('Auto');
  });

  it('ligne non choisie : aria-pressed faux, pas de coche', () => {
    afficher(CONTRAT_AUTO);

    expect(ligne.querySelector('button')?.getAttribute('aria-pressed')).toBe('false');
    expect(ligne.querySelector('.ligne__coche')).toBeNull();
  });

  it('ligne choisie : aria-pressed vrai et coche visible', () => {
    afficher(CONTRAT_AUTO, true);

    expect(ligne.querySelector('button')?.getAttribute('aria-pressed')).toBe('true');
    expect(ligne.querySelector('.ligne__coche')).not.toBeNull();
  });

  it('un clic émet le contrat choisi', () => {
    afficher(CONTRAT_HABITATION);
    const choisis: ContratResume[] = [];
    fixture.componentInstance.choisir.subscribe((c) => choisis.push(c));

    ligne.querySelector('button')!.click();

    expect(choisis).toEqual([CONTRAT_HABITATION]);
  });

  it('avec une adresse, la ligne est un lien vers la fiche du contrat (pas un bouton)', () => {
    fixture.componentRef.setInput('adresse', '/espace-client/contrats/AE-RECETTE-A03');
    afficher(CONTRAT_AUTO);

    expect(ligne.querySelector('button')).toBeNull();
    expect(ligne.querySelector('a.ligne')?.getAttribute('href')).toBe('/espace-client/contrats/AE-RECETTE-A03');
    expect(texte('.ligne__titre')).toBe('Renault Clio · AB-003-CD');
  });

  it('mode lien : prochaine échéance et formule en colonnes dédiées ; absentes en mode choix', () => {
    fixture.componentRef.setInput('adresse', '/espace-client/contrats/AE-RECETTE-A03');
    afficher({ ...CONTRAT_AUTO, dateEcheance: '2027-09-25' });

    const infos = Array.from(ligne.querySelectorAll('.ligne__info')).map((i) => [
      i.querySelector('.ligne__info-libelle')?.textContent,
      i.querySelector('.ligne__info-valeur')?.textContent,
    ]);
    expect(infos).toEqual([
      ['Prochaine échéance', '25/09/2027'],
      ['Formule', 'Tous risques'],
    ]);

    const choix = TestBed.createComponent(LigneContrat);
    choix.componentRef.setInput('contrat', CONTRAT_AUTO);
    choix.detectChanges();
    expect(choix.nativeElement.querySelector('.ligne__info')).toBeNull();
  });
});
