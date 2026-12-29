import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PrixFormule } from '../../core/model/tarif';
import { EncartTarif } from './encart-tarif';

@Component({
  imports: [EncartTarif],
  template: `<iard-encart-tarif [prix]="prix()" [calculEnCours]="calcul()"><p class="projete">Message</p></iard-encart-tarif>`,
})
class Hote {
  readonly prix = signal<PrixFormule | null>(null);
  readonly calcul = signal(false);
}

describe('EncartTarif', () => {
  let fixture: ComponentFixture<Hote>;
  let page: HTMLElement;
  const texte = (selecteur: string): string =>
    page.querySelector(selecteur)?.textContent?.replace(/\s+/g, ' ').trim() ?? '';

  beforeEach(() => {
    fixture = TestBed.createComponent(Hote);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
  });

  it('montre le titre, la formule par défaut et la phrase d’attente sans prix', () => {
    expect(page.querySelector('aside')?.getAttribute('aria-label')).toBe('Tarif estimé');
    expect(texte('.encart-tarif__titre')).toBe('Votre tarif');
    expect(texte('.encart-tarif__formule')).toBe('Formule Essentielle');
    expect(texte('.encart-tarif__attente')).toBe('Votre tarif est calculé dès que le formulaire est complet.');
    expect(page.querySelector('.encart-tarif__prix')).toBeNull();
  });

  it('affiche « dès », le prix mensuel, la formule et la mention', () => {
    fixture.componentInstance.prix.set({ formule: 'confort', mensuel: 12.5, annuel: 150 });
    fixture.detectChanges();
    expect(texte('.encart-tarif__formule')).toBe('Formule Confort');
    expect(texte('.encart-tarif__des')).toBe('dès');
    expect(texte('.encart-tarif__prix')).toBe('12,50 € / mois');
    expect(texte('.encart-tarif__aide')).toBe('Estimation mise à jour en temps réel');
  });

  it('montre un tiret pendant le calcul', () => {
    fixture.componentInstance.prix.set({ formule: 'confort', mensuel: 12.5, annuel: 150 });
    fixture.componentInstance.calcul.set(true);
    fixture.detectChanges();
    expect(texte('.encart-tarif__prix-attente')).toBe('—');
    expect(page.querySelector('.encart-tarif__prix')).toBeNull();
  });

  it('affiche le contenu projeté dans l’encart', () => {
    expect(page.querySelector('.encart-tarif__conteneur .projete')?.textContent).toBe('Message');
  });
});
