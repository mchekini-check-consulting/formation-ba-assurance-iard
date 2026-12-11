import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ContratResume } from '../../core/model/contrat';
import { CONTRAT_AUTO, CONTRAT_HABITATION } from '../../core/model/contrat.exemples';
import { MesContrats } from './mes-contrats';

const IMPAYE: ContratResume = { ...CONTRAT_AUTO, numero: 'AE-R3', statut: 'IMPAYE', formule: 'INTER', bienAssure: 'Peugeot 3008 · EF-004-GH' };
const RESILIE: ContratResume = { ...CONTRAT_AUTO, numero: 'AE-R4', statut: 'RESILIE', formule: 'TIERS', bienAssure: 'Fiat 500 · GH-005-IJ', dateEcheance: null };
const TOUS = [CONTRAT_HABITATION, CONTRAT_AUTO, IMPAYE, RESILIE];

describe('MesContrats : liste, recherche, filtres, aperçu (refonte)', () => {
  let fixture: ComponentFixture<MesContrats>;
  let page: HTMLElement;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(MesContrats);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
  });

  /** Les fiches demandées par l'aperçu : sans PDF ici (404), l'aperçu affiche son récapitulatif. */
  const sansPdf = (): void => {
    fixture.detectChanges();
    http
      .match((requete) => /\/api\/assurance-iard-api\/contrats\/[^/]+$/.test(requete.url))
      .forEach((requete) => requete.flush({}, { status: 404, statusText: 'x' }));
    fixture.detectChanges();
  };
  const repondre = (corps: object, status = 200): void => {
    http.expectOne('/api/assurance-iard-api/contrats').flush(corps, { status, statusText: 'x' });
    sansPdf();
  };
  const titres = (): string[] =>
    Array.from(page.querySelectorAll('.ligne__titre')).map((t) => t.textContent?.replace(/\s+/g, ' ').trim() ?? '');
  const compteurs = (): string[] =>
    Array.from(page.querySelectorAll('.onglets__bouton')).map((b) => b.textContent?.replace(/[✓\s]+/g, ' ').trim() ?? '');
  const taper = (valeur: string): void => {
    const champ = page.querySelector<HTMLInputElement>('.recherche__champ')!;
    champ.value = valeur;
    champ.dispatchEvent(new Event('input'));
    sansPdf();
  };
  const cliquer = (selecteur: string, texte: string): void => {
    Array.from(page.querySelectorAll<HTMLButtonElement>(selecteur))
      .find((b) => b.textContent?.includes(texte))!
      .click();
    sansPdf();
  };

  afterEach(() => http.verify());

  it('affiche le chargement puis mes contrats en lignes (habitation et auto)', () => {
    expect(page.textContent).toContain('Chargement de vos contrats');
    repondre([CONTRAT_HABITATION, CONTRAT_AUTO]);

    expect(titres()).toEqual(['Appartement · Créteil', 'Renault Clio · AB-003-CD']);
    expect(page.querySelector('.ligne .badge-statut')?.textContent?.trim()).toBe('Actif');
    expect(page.querySelector('.mes-contrats__sous-titre')?.textContent).toBe('2 contrats');
    expect(page.querySelector('header')).toBeNull();
  });

  it("dit quand il n'y a aucun contrat et propose un devis", () => {
    repondre([]);

    expect(page.textContent).toContain("Vous n'avez pas encore de contrat.");
    expect(Array.from(page.querySelectorAll('.mes-contrats__invitation a')).map((a) => a.getAttribute('href'))).toEqual([
      '/devis/logement',
      '/devis-auto/vehicule',
    ]);
  });

  it('affiche un message clair si le chargement échoue', () => {
    repondre({}, 500);
    expect(page.querySelector('[role="alert"]')?.textContent).toContain("n'ont pas pu être chargés");
  });

  describe('onglets de statut et compteurs', () => {
    beforeEach(() => repondre(TOUS));

    it('les compteurs comptent chaque contrat une seule fois', () => {
      expect(compteurs()).toEqual(['Tous 4', 'En cours 2', 'À traiter 1', 'Terminés 1']);
    });

    it('un onglet ne garde que ses contrats et se marque par ✓ et aria-pressed', () => {
      cliquer('.onglets__bouton', 'À traiter');
      expect(titres()).toEqual(['Peugeot 3008 · EF-004-GH']);

      const actif = page.querySelector('.onglets__bouton--actif')!;
      expect(actif.getAttribute('aria-pressed')).toBe('true');
      expect(actif.textContent).toContain('✓');
      expect(page.querySelectorAll('.onglets__bouton[aria-pressed="true"]')).toHaveLength(1);

      cliquer('.onglets__bouton', 'Terminés');
      expect(titres()).toEqual(['Fiat 500 · GH-005-IJ']);
    });

    it('les compteurs ne bougent pas avec la recherche ni le type', () => {
      taper('Clio');
      cliquer('.filtres__bouton', 'Habitation');
      expect(compteurs()).toEqual(['Tous 4', 'En cours 2', 'À traiter 1', 'Terminés 1']);
    });
  });

  describe('filtre de type', () => {
    beforeEach(() => repondre(TOUS));

    it('Habitation et Auto ne se mélangent que sur « Tous les types »', () => {
      expect(titres()).toHaveLength(4);

      cliquer('.filtres__bouton', 'Habitation');
      expect(titres()).toEqual(['Appartement · Créteil']);
      expect(page.querySelector('.filtres__bouton--actif')?.textContent).toContain('✓');

      cliquer('.filtres__bouton', 'Auto');
      expect(titres()).toHaveLength(3);

      cliquer('.filtres__bouton', 'Tous les types');
      expect(titres()).toHaveLength(4);
    });
  });

  describe('recherche', () => {
    beforeEach(() => repondre(TOUS));

    it('par numéro de contrat', () => {
      taper('ae-r3');
      expect(titres()).toEqual(['Peugeot 3008 · EF-004-GH']);
    });

    it('par véhicule', () => {
      taper('fiat');
      expect(titres()).toEqual(['Fiat 500 · GH-005-IJ']);
    });

    it('par formule, sans tenir compte des accents ni des majuscules', () => {
      taper('INTERMEDIAIRE');
      expect(titres()).toEqual(['Peugeot 3008 · EF-004-GH']);
    });

    it('par statut', () => {
      taper('impayé');
      expect(titres()).toEqual(['Peugeot 3008 · EF-004-GH']);
    });

    it('se combine avec le type et l’onglet ; message clair sans résultat', () => {
      cliquer('.filtres__bouton', 'Habitation');
      taper('clio');
      expect(titres()).toEqual([]);
      expect(page.querySelector('.mes-contrats__vide')?.textContent).toContain('Aucun contrat ne correspond');
      expect(page.querySelector('iard-apercu-contrat')).toBeNull();
    });
  });

  describe('sélection et aperçu', () => {
    beforeEach(() => repondre(TOUS));

    const pressees = (): (string | null)[] =>
      Array.from(page.querySelectorAll('.ligne')).map((l) => l.getAttribute('aria-pressed'));

    it('la première ligne est ouverte au départ : aria-pressed, ✓ et aperçu', () => {
      expect(pressees()).toEqual(['true', 'false', 'false', 'false']);
      expect(page.querySelectorAll('.ligne__coche')).toHaveLength(1);
      expect(page.querySelector('.ligne--choisie')).not.toBeNull();
      expect(page.querySelector('.apercu__titre')?.textContent?.trim()).toBe('Appartement · Créteil');
    });

    it('un clic ouvre le contrat choisi à droite, une seule ligne à la fois', () => {
      page.querySelectorAll<HTMLButtonElement>('.ligne')[2].click();
      sansPdf();

      expect(pressees()).toEqual(['false', 'false', 'true', 'false']);
      expect(page.querySelector('.apercu__titre')?.textContent?.trim()).toBe('Peugeot 3008 · EF-004-GH');
      expect(page.querySelector('.apercu .badge-statut')?.textContent?.trim()).toBe('Impayé');
    });

    it('si le contrat choisi disparaît du filtre, le premier restant est ouvert', () => {
      page.querySelectorAll<HTMLButtonElement>('.ligne')[0].click();
      cliquer('.filtres__bouton', 'Auto');

      expect(pressees()[0]).toBe('true');
      expect(page.querySelector('.apercu__titre')?.textContent?.trim()).toBe('Renault Clio · AB-003-CD');
    });
  });
});
