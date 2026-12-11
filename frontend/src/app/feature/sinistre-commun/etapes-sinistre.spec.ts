import { ComponentFixture, TestBed } from '@angular/core/testing';
import { EtapesSinistre } from './etapes-sinistre';

describe('EtapesSinistre : barre de progression', () => {
  let fixture: ComponentFixture<EtapesSinistre>;
  let page: HTMLElement;

  const afficher = (etape: number): void => {
    fixture = TestBed.createComponent(EtapesSinistre);
    fixture.componentRef.setInput('etape', etape);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
  };

  it('étape 2 : deux segments atteints (rouge), un restant (gris), et l’étape en cours est annoncée', () => {
    afficher(2);

    const segments = Array.from(page.querySelectorAll('.etapes__segment'));
    expect(segments.map((s) => s.classList.contains('etapes__segment--fait'))).toEqual([true, true, false]);
    expect(page.querySelector('[aria-current="step"]')?.textContent).toContain('Circonstances');
  });

  it('étape 1 : un seul segment atteint ; la barre est décorative (masquée aux lecteurs d’écran)', () => {
    afficher(1);

    expect(page.querySelectorAll('.etapes__segment--fait').length).toBe(1);
    expect(page.querySelector('.etapes__progression')?.getAttribute('aria-hidden')).toBe('true');
    expect(page.querySelectorAll('.etapes__etape').length).toBe(3);
  });
});
