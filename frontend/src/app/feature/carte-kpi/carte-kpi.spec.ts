import { TestBed } from '@angular/core/testing';
import { CarteKpi } from './carte-kpi';

describe('CarteKpi (refonte)', () => {
  const creer = (entrees: Record<string, unknown>): HTMLElement => {
    const fixture = TestBed.createComponent(CarteKpi);
    for (const [nom, valeur] of Object.entries(entrees)) {
      fixture.componentRef.setInput(nom, valeur);
    }
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  };

  it('affiche le libellé, la valeur et le détail', () => {
    const kpi = creer({ libelle: 'Cotisation mensuelle', valeur: '29,80 €', detail: '2 contrats' });

    expect(kpi.querySelector('.kpi__libelle')?.textContent).toBe('Cotisation mensuelle');
    expect(kpi.querySelector('.kpi__valeur')?.textContent).toBe('29,80 €');
    expect(kpi.querySelector('.kpi__detail')?.textContent).toBe('2 contrats');
    expect(kpi.querySelector('.kpi--plein')).toBeNull();
  });

  it('tuile rouge pleine pour l’indicateur principal, sans détail si absent', () => {
    const kpi = creer({ libelle: 'Contrats en cours', valeur: '3', plein: true });

    expect(kpi.querySelector('.kpi--plein')).not.toBeNull();
    expect(kpi.querySelector('.kpi__detail')).toBeNull();
  });
});
