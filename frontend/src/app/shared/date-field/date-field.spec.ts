import { TestBed } from '@angular/core/testing';
import { DateField } from './date-field';

describe('DateField', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [DateField] });
  });

  const saisir = (fixture: ReturnType<typeof TestBed.createComponent<DateField>>, texte: string) => {
    const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>('input')!;
    input.value = texte;
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    return input;
  };

  it("affiche la valeur initiale au format JJ/MM/AAAA (format jjmmaaaa)", () => {
    const fixture = TestBed.createComponent(DateField);
    fixture.componentRef.setInput('value', '15/03/1990');
    fixture.detectChanges();
    const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>('input')!;

    expect(input.value).toBe('15/03/1990');
  });

  it("convertit la valeur initiale ISO en JJ/MM/AAAA (format iso)", () => {
    const fixture = TestBed.createComponent(DateField);
    fixture.componentRef.setInput('format', 'iso');
    fixture.componentRef.setInput('value', '1990-03-15');
    fixture.detectChanges();
    const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>('input')!;

    expect(input.value).toBe('15/03/1990');
  });

  it("applique le masque JJ/MM/AAAA pendant la frappe", () => {
    const fixture = TestBed.createComponent(DateField);
    fixture.detectChanges();
    const input = saisir(fixture, '15031990');

    expect(input.value).toBe('15/03/1990');
  });

  it("émet la date au format JJ/MM/AAAA quand format est jjmmaaaa", () => {
    const fixture = TestBed.createComponent(DateField);
    fixture.detectChanges();
    let dernier = '';
    fixture.componentInstance.valueChange.subscribe((v) => (dernier = v));
    saisir(fixture, '15031990');

    expect(dernier).toBe('15/03/1990');
  });

  it("émet la date au format ISO quand format est iso", () => {
    const fixture = TestBed.createComponent(DateField);
    fixture.componentRef.setInput('format', 'iso');
    fixture.detectChanges();
    let dernier = '';
    fixture.componentInstance.valueChange.subscribe((v) => (dernier = v));
    saisir(fixture, '15031990');

    expect(dernier).toBe('1990-03-15');
  });

  it("émet une chaîne vide en format iso tant que la date n'est pas complète", () => {
    const fixture = TestBed.createComponent(DateField);
    fixture.componentRef.setInput('format', 'iso');
    fixture.detectChanges();
    let dernier = 'X';
    fixture.componentInstance.valueChange.subscribe((v) => (dernier = v));
    saisir(fixture, '150319');

    expect(dernier).toBe('');
  });

  it("ouvre le panneau du calendrier quand on clique sur l'icône", () => {
    const fixture = TestBed.createComponent(DateField);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('.date-field__panneau')).toBeNull();

    const bouton = (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('.date-field__bouton')!;
    bouton.click();
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('.date-field__panneau')).not.toBeNull();
  });

  it("ferme le panneau quand on clique sur une cellule (hors mois courant exclu)", () => {
    const fixture = TestBed.createComponent(DateField);
    fixture.detectChanges();
    const bouton = (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('.date-field__bouton')!;
    bouton.click();
    fixture.detectChanges();

    const cellule = (fixture.nativeElement as HTMLElement)
      .querySelector<HTMLButtonElement>('.date-field__cellule:not(:disabled)')!;
    cellule.click();
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('.date-field__panneau')).toBeNull();
  });

  it("émet « touched » au blur de l'input", () => {
    const fixture = TestBed.createComponent(DateField);
    fixture.detectChanges();
    let touchedEmis = 0;
    fixture.componentInstance.touched.subscribe(() => touchedEmis++);

    const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>('input')!;
    input.dispatchEvent(new Event('blur'));

    expect(touchedEmis).toBe(1);
  });

  it("navigue entre les mois avec les flèches", () => {
    const fixture = TestBed.createComponent(DateField);
    fixture.componentRef.setInput('value', '15/03/1990');
    fixture.detectChanges();
    const bouton = (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('.date-field__bouton')!;
    bouton.click();
    fixture.detectChanges();

    const nav = (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('.date-field__nav');
    nav[0].click();
    fixture.detectChanges();

    // Devrait être sur février 1990 maintenant ; le sélecteur mois affiche la valeur courante.
    const selectMois = (fixture.nativeElement as HTMLElement)
      .querySelectorAll<HTMLSelectElement>('.date-field__select')[0];
    expect(selectMois.value).toBe('1'); // Février = index 1
  });
});
