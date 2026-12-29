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

  describe('mois affiché à l’ouverture et liste des années', () => {
    type Fixture = ReturnType<typeof TestBed.createComponent<DateField>>;

    const ouvrir = (bornes: { value?: string; min?: string; max?: string; format?: 'iso' }): Fixture => {
      const fixture = TestBed.createComponent(DateField);
      if (bornes.format) fixture.componentRef.setInput('format', bornes.format);
      if (bornes.value) fixture.componentRef.setInput('value', bornes.value);
      if (bornes.min) fixture.componentRef.setInput('min', bornes.min);
      if (bornes.max) fixture.componentRef.setInput('max', bornes.max);
      fixture.detectChanges();
      (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('.date-field__bouton')!.click();
      fixture.detectChanges();
      return fixture;
    };

    const selects = (fixture: Fixture): HTMLSelectElement[] =>
      Array.from((fixture.nativeElement as HTMLElement).querySelectorAll<HTMLSelectElement>('.date-field__select'));
    const moisAffiche = (fixture: Fixture): string => {
      const [mois, annee] = selects(fixture);
      return `${mois.selectedOptions[0]?.textContent?.trim()} ${annee.selectedOptions[0]?.textContent?.trim()}`;
    };
    const annees = (fixture: Fixture): number[] => Array.from(selects(fixture)[1].options).map((o) => +o.value);

    beforeEach(() => {
      vi.useFakeTimers({ toFake: ['Date'] });
      vi.setSystemTime(new Date(2026, 11, 31, 10, 0)); // 31 décembre 2026
    });

    afterEach(() => vi.useRealTimers());

    it('champ vide sans borne : mois en cours (et non plus « Janvier 1906 »)', () => {
      const fixture = ouvrir({});
      expect(moisAffiche(fixture)).toBe('Décembre 2026');
    });

    it('date déjà saisie : le mois de cette date', () => {
      const fixture = ouvrir({ value: '15/03/1990', max: '31/12/2026' });
      expect(moisAffiche(fixture)).toBe('Mars 1990');
    });

    it('date à venir (début du contrat) : le mois de la première date autorisée, demain', () => {
      const fixture = ouvrir({ min: '01/01/2027', max: '31/03/2027' });
      expect(moisAffiche(fixture)).toBe('Janvier 2027');
      expect(annees(fixture)).toEqual([2027]);
    });

    it('même règle au format ISO (étape 5 auto)', () => {
      const fixture = ouvrir({ format: 'iso', min: '2027-01-01', max: '2027-03-31' });
      expect(moisAffiche(fixture)).toBe('Janvier 2027');
    });

    it('date de naissance avec âge minimum : mois en cours, année du max', () => {
      const fixture = ouvrir({ max: '31/12/2008' });
      expect(moisAffiche(fixture)).toBe('Décembre 2008');
      expect(annees(fixture).at(-1)).toBe(2008);
      expect(annees(fixture)[0]).toBe(1906);
    });

    it('date passée (naissance, permis, achat) : mois en cours, années jusqu’au max seulement', () => {
      const fixture = ouvrir({ max: '31/12/2026' });
      expect(moisAffiche(fixture)).toBe('Décembre 2026');
      expect(annees(fixture).at(-1)).toBe(2026);
    });

    it('les années vont du min au max du champ', () => {
      const fixture = ouvrir({ min: '30/12/2026', max: '29/03/2027' });
      expect(annees(fixture)).toEqual([2026, 2027]);
      expect(moisAffiche(fixture)).toBe('Décembre 2026');
    });

    it('les jours hors de la plage restent grisés et aujourd’hui reste repéré', () => {
      const fixture = ouvrir({ min: '30/12/2026', max: '29/03/2027' });
      const racine = fixture.nativeElement as HTMLElement;
      const jour = (n: string): HTMLButtonElement =>
        Array.from(racine.querySelectorAll<HTMLButtonElement>('.date-field__cellule:not(.date-field__cellule--hors-mois)'))
          .find((c) => c.textContent?.trim() === n)!;

      expect(jour('29').disabled).toBe(true);
      expect(jour('30').disabled).toBe(false);
      expect(jour('31').classList.contains('date-field__cellule--aujourdhui')).toBe(true);
    });

    it('les listes et les flèches changent le mois affiché, y compris d’une année à l’autre', () => {
      const fixture = ouvrir({});
      const [mois, annee] = selects(fixture);
      mois.value = '5';
      mois.dispatchEvent(new Event('change'));
      annee.value = '2020';
      annee.dispatchEvent(new Event('change'));
      fixture.detectChanges();
      expect(moisAffiche(fixture)).toBe('Juin 2020');

      const [precedent, suivant] = Array.from(
        (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('.date-field__nav'),
      );
      mois.value = '0';
      mois.dispatchEvent(new Event('change'));
      precedent.click();
      fixture.detectChanges();
      expect(moisAffiche(fixture)).toBe('Décembre 2019');
      suivant.click();
      fixture.detectChanges();
      expect(moisAffiche(fixture)).toBe('Janvier 2020');
    });
  });
});
