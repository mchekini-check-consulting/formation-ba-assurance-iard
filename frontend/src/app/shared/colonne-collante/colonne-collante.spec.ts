import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ColonneCollante } from './colonne-collante';

@Component({
  imports: [ColonneCollante],
  template: `<aside iardColonneCollante style="position: sticky; top: 200px">colonne</aside>`,
})
class Hote {}

describe('ColonneCollante', () => {
  const colonne = (): HTMLElement => {
    const fixture = TestBed.createComponent(Hote);
    fixture.detectChanges();
    return fixture.nativeElement.querySelector('aside');
  };

  it('reste collée si elle tient dans la hauteur de l’écran', () => {
    vi.spyOn(window, 'innerHeight', 'get').mockReturnValue(900);
    const aside = colonne();
    vi.spyOn(aside, 'offsetHeight', 'get').mockReturnValue(500);

    window.dispatchEvent(new Event('resize'));
    TestBed.tick();

    expect(aside.classList.contains('colonne-libre')).toBe(false);
  });

  it('défile avec la page si elle est plus haute que l’écran sous son décalage', () => {
    vi.spyOn(window, 'innerHeight', 'get').mockReturnValue(700);
    const aside = colonne();
    vi.spyOn(aside, 'offsetHeight', 'get').mockReturnValue(600);

    window.dispatchEvent(new Event('resize'));
    TestBed.tick();

    expect(aside.classList.contains('colonne-libre')).toBe(true);
  });
});
