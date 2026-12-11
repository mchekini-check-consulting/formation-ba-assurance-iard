import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { logementVide } from '../../core/model/devis';
import { DevisAutoResume } from '../../core/model/devis-auto-client';
import { DevisEnregistre, RepriseDevis } from '../../core/model/devis-enregistre';
import { reponsesVides } from '../../core/model/recommandation';
import { DevisService } from '../../core/service/devis.service';
import { MesDevis } from './mes-devis';

describe('MesDevis', () => {
  let fixture: ComponentFixture<MesDevis>;
  let page: HTMLElement;
  let http: HttpTestingController;
  let router: Router;

  const valide: DevisEnregistre = {
    reference: 'ref-1',
    formule: 'confort',
    typeLogement: 'appartement',
    surface: 60,
    adresse: '12 rue des Lilas',
    codePostal: '75001',
    ville: 'Paris',
    prixMensuel: 14.3,
    prixAnnuel: 171.6,
    dateFinValidite: '2026-12-05',
    expire: false,
  };
  const auto: DevisAutoResume = {
    id: 7,
    numero: 'DA-2026-000007',
    marque: 'Renault',
    modele: 'Clio',
    formule: 'Intermédiaire',
    prixMensuel: 41.5,
    dateFinValidite: '2026-12-20',
    dateCreation: '2026-11-20T10:00:00Z',
    expire: false,
    devenuContrat: false,
    numeroContrat: null,
  };
  const souscrit: DevisAutoResume = {
    ...auto,
    id: 9,
    marque: 'Toyota',
    modele: 'Yaris',
    formule: 'Tiers',
    dateFinValidite: '2026-09-23',
    dateCreation: '2026-08-24T10:00:00Z',
    expire: false,
    devenuContrat: true,
    numeroContrat: 'AE-RECETTE-US68-A',
  };
  const autoExpire: DevisAutoResume = {
    ...auto,
    id: 8,
    numero: 'DA-2026-000008',
    dateFinValidite: '2026-01-05',
    dateCreation: '2026-12-01T10:00:00Z',
    expire: true,
  };
  const expire: DevisEnregistre = { ...valide, reference: 'ref-2', expire: true, dateFinValidite: '2026-01-05' };
  const reprise: RepriseDevis = {
    reference: 'ref-2',
    logement: logementVide(),
    besoins: reponsesVides(),
    formule: 'confort',
    options: [],
    franchise: '300',
    prixMensuel: 14.3,
    ancienPrixMensuel: 12.5,
    dateFinValidite: '2026-12-05',
  };

  const afficher = (liste: DevisEnregistre[], autos: DevisAutoResume[] = []): void => {
    http.expectOne('/api/assurance-iard-api/devis/enregistres').flush(liste);
    http.expectOne('/api/assurance-iard-api/devis/auto-enregistres').flush(autos);
    fixture.detectChanges();
  };
  const cliquer = (texte: string, rang = 0): void => {
    const boutons = Array.from(page.querySelectorAll('button')).filter((b) => b.textContent?.trim() === texte);
    boutons[rang].click();
    fixture.detectChanges();
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fixture = TestBed.createComponent(MesDevis);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
  });

  afterEach(() => http.verify());

  it('US-18 : n’a plus son propre en-tête (le cadre commun est apporté par la route)', () => {
    afficher([]);
    expect(page.querySelector('header')).toBeNull();
    expect(page.querySelector('main')).toBeNull();
    expect(Array.from(page.querySelectorAll('a')).map((a) => a.textContent?.trim())).not.toContain('Mon espace');
  });

  it('AC1 : affiche le devis et sa date de fin de validité', () => {
    afficher([valide]);
    expect(page.textContent).toContain('Formule Confort');
    expect(page.textContent).toContain('Fin de validité : 05/12/2026');
    expect(page.querySelector('.badge')?.textContent).toBe('Valide');
  });

  it('AC6 : affiche « Expiré » au-delà de la validité', () => {
    afficher([expire]);
    expect(page.querySelector('.badge--expire')?.textContent).toBe('Expiré');
  });

  it('indique quand il n’y a aucun devis', () => {
    afficher([]);
    expect(page.textContent).toContain('pas encore de devis');
  });

  it('informe de la durée de conservation', () => {
    afficher([valide]);
    expect(page.textContent).toContain('conservé 3 ans');
  });

  it('signale un échec de chargement', () => {
    http.expectOne('/api/assurance-iard-api/devis/enregistres').flush(null, { status: 500, statusText: 'Erreur' });
    http.expectOne('/api/assurance-iard-api/devis/auto-enregistres').flush([]);
    fixture.detectChanges();
    expect(page.querySelector('[role="alert"]')?.textContent).toContain('pas pu être chargés');
  });

  it('AC5 et AC6 : reprend le devis et prépare le message de recalcul', () => {
    afficher([expire]);
    cliquer('Reprendre');
    http.expectOne('/api/assurance-iard-api/devis/enregistres/ref-2/reprise').flush(reprise);
    const devis = TestBed.inject(DevisService);
    expect(devis.reference()).toBe('ref-2');
    expect(devis.messageReprise()).toContain('de 12,50 € à 14,30 €');
    expect(router.navigate).toHaveBeenCalledWith(['/devis/formule']);
  });

  it('affiche le picto de la formule à côté de son nom', () => {
    afficher([valide]);
    const titre = page.querySelector('.devis-ligne h2')!;
    expect(titre.textContent?.trim()).toBe('Formule Confort');
    expect(titre.querySelector('img.picto-formule')?.getAttribute('src')).toBe('picto-confort.png');
  });

  it('signale un devis impossible à reprendre', () => {
    afficher([valide]);
    cliquer('Reprendre');
    http.expectOne('/api/assurance-iard-api/devis/enregistres/ref-1/reprise').flush(null, { status: 404, statusText: 'Inconnu' });
    fixture.detectChanges();
    expect(page.querySelector('[role="alert"]')?.textContent).toContain('pas pu être repris');
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('RGPD : demande confirmation, puis supprime le devis', () => {
    afficher([valide, expire]);
    cliquer('Supprimer');
    http.expectNone('/api/assurance-iard-api/devis/enregistres/ref-1');
    cliquer('Confirmer la suppression');
    http.expectOne('/api/assurance-iard-api/devis/enregistres/ref-1').flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();
    expect(page.querySelectorAll('.devis-ligne')).toHaveLength(1);
  });

  it('RGPD : la suppression peut être annulée', () => {
    afficher([valide]);
    cliquer('Supprimer');
    cliquer('Annuler');
    expect(page.querySelectorAll('.devis-ligne')).toHaveLength(1);
    expect(page.textContent).not.toContain('définitivement');
  });

  it('garde le devis si la suppression échoue', () => {
    afficher([valide]);
    cliquer('Supprimer');
    cliquer('Confirmer la suppression');
    http.expectOne('/api/assurance-iard-api/devis/enregistres/ref-1').flush(null, { status: 500, statusText: 'Erreur' });
    fixture.detectChanges();
    expect(page.querySelectorAll('.devis-ligne')).toHaveLength(1);
    expect(page.querySelector('[role="alert"]')?.textContent).toContain('pas pu être supprimé');
  });

  describe('US-68 : devis auto', () => {
    const titres = (): string[] =>
      Array.from(page.querySelectorAll('.devis-ligne h2')).map((t) => t.textContent?.replace(/s+/g, ' ').trim() ?? '');

    it('AC1 : affiche la mention Auto, le véhicule, la formule, le prix mensuel et la fin de validité', () => {
      afficher([], [auto]);
      const ligne = page.querySelector('.devis-ligne--auto')!;
      expect(ligne.textContent).toContain('Auto');
      expect(ligne.textContent).toContain('Renault Clio');
      expect(ligne.textContent).toContain('Formule Intermédiaire');
      expect(ligne.textContent).toContain('41,50');
      expect(ligne.textContent).toContain('Fin de validité : 20/12/2026');
      expect(ligne.querySelector('.badge:not(.badge--produit)')?.textContent?.trim()).toBe('Valide');
    });

    it('AC1 : mélange habitation et auto, du plus récent au plus ancien', () => {
      const recent = { ...valide, reference: 'ref-r', dateCreation: '2026-11-25T10:00:00Z' };
      const ancien = { ...valide, reference: 'ref-a', dateCreation: '2026-11-01T10:00:00Z' };
      afficher([ancien, recent], [auto]);
      const produits = Array.from(page.querySelectorAll('.devis-ligne')).map((l) =>
        l.classList.contains('devis-ligne--auto') ? 'auto' : 'habitation',
      );
      expect(produits).toEqual(['habitation', 'auto', 'habitation']);
    });

    it('AC2 : un devis auto expiré passe après les devis valides, avec sa mention et « Refaire un devis auto »', () => {
      afficher([valide], [autoExpire, auto]);
      const lignes = Array.from(page.querySelectorAll('.devis-ligne'));
      expect(lignes).toHaveLength(3);
      expect(lignes[2].textContent).toContain('Expiré, prix plus garanti');
      expect(lignes[2].textContent).toContain('Refaire un devis auto');
      expect(lignes[2].textContent).toContain('Voir le détail');
    });

    it('un devis devenu contrat affiche « Souscrit – contrat … », jamais « Expiré » ni « Refaire »', () => {
      afficher([], [souscrit]);
      const ligne = page.querySelector('.devis-ligne--auto')!;
      expect(ligne.textContent).toContain('Souscrit – contrat AE-RECETTE-US68-A');
      expect(ligne.textContent).not.toContain('Expiré');
      expect(ligne.textContent).not.toContain('Refaire un devis auto');
      expect(ligne.textContent).not.toContain('Reprendre');
      expect(Array.from(ligne.querySelectorAll('a, button')).map((b) => b.textContent?.trim())).toEqual([
        'Voir le détail',
        'Télécharger le PDF',
      ]);
    });

    it('un devis souscrit ne passe pas après les devis valides, même ancien', () => {
      afficher([], [souscrit, autoExpire, auto]);
      const lignes = Array.from(page.querySelectorAll('.devis-ligne--auto'));
      expect(lignes).toHaveLength(3);
      expect(lignes[1].textContent).toContain('Toyota');
      expect(lignes[1].textContent).not.toContain('Expiré');
      expect(lignes[2].textContent).toContain('Expiré, prix plus garanti');
    });

    it('AC3 : un devis auto n’a pas de bouton Reprendre ; un devis valide n’a pas « Refaire »', () => {
      afficher([], [auto]);
      const ligne = page.querySelector('.devis-ligne--auto')!;
      expect(ligne.textContent).not.toContain('Reprendre');
      expect(ligne.textContent).not.toContain('Refaire un devis auto');
      expect(ligne.textContent).toContain('Voir le détail');
      expect(ligne.textContent).toContain('Télécharger le PDF');
    });

    it('propose deux boutons de nouveau devis, même sans devis', () => {
      afficher([]);
      const liens = Array.from(page.querySelectorAll('.mes-devis__nouveau a'));
      expect(liens.map((a) => a.textContent?.trim())).toEqual(['Nouveau devis habitation', 'Nouveau devis auto']);
      expect(liens.map((a) => a.getAttribute('href'))).toEqual(['/devis/logement', '/devis-auto/vehicule']);
    });

    it('AC4 : télécharge le PDF du devis auto', () => {
      const enregistrer = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:pdf');
      vi.spyOn(URL, 'revokeObjectURL').mockReturnValue();
      afficher([], [auto]);
      cliquer('Télécharger le PDF');
      http.expectOne('/api/assurance-iard-api/devis/auto-enregistres/7/pdf').flush(new Blob(['pdf']));
      expect(enregistrer).toHaveBeenCalled();
    });

    it('signale un PDF impossible à télécharger', () => {
      afficher([], [auto]);
      cliquer('Télécharger le PDF');
      http.expectOne('/api/assurance-iard-api/devis/auto-enregistres/7/pdf').flush(null, { status: 404, statusText: 'Inconnu' });
      fixture.detectChanges();
      expect(page.querySelector('[role="alert"]')?.textContent).toContain('pas pu être téléchargé');
    });

    it('garde les devis habitation si les devis auto ne se chargent pas', () => {
      http.expectOne('/api/assurance-iard-api/devis/enregistres').flush([valide]);
      http.expectOne('/api/assurance-iard-api/devis/auto-enregistres').flush(null, { status: 500, statusText: 'Erreur' });
      fixture.detectChanges();
      expect(titres()).toEqual(['Formule Confort']);
      expect(page.querySelector('[role="alert"]')?.textContent).toContain('pas pu être chargés');
    });
  });

  describe('refonte : recherche, filtre de type et onglets de statut', () => {
    const saisir = (valeur: string): void => {
      const champ = page.querySelector<HTMLInputElement>('.recherche__champ')!;
      champ.value = valeur;
      champ.dispatchEvent(new Event('input'));
      fixture.detectChanges();
    };
    const titres = (): string[] =>
      Array.from(page.querySelectorAll('.devis-ligne h2')).map((t) => t.textContent?.replace(/\s+/g, ' ').trim() ?? '');
    const onglet = (libelle: string): HTMLButtonElement =>
      Array.from(page.querySelectorAll<HTMLButtonElement>('.onglets__bouton')).find((b) => b.textContent?.includes(libelle))!;
    const filtre = (libelle: string): HTMLButtonElement =>
      Array.from(page.querySelectorAll<HTMLButtonElement>('.filtres__bouton')).find((b) => b.textContent?.includes(libelle))!;

    it('compte les devis par statut : Tous, Valides, Expirés, Souscrits', () => {
      afficher([valide, expire], [auto, souscrit, autoExpire]);
      const compteurs = Array.from(page.querySelectorAll('.onglets__bouton')).map((b) => b.textContent?.replace(/\s+/g, ' ').trim());
      expect(compteurs).toEqual(['✓ Tous 5', 'Valides 2', 'Expirés 2', 'Souscrits 1']);
    });

    it('un onglet ne garde que les devis du statut, avec ✓ et aria-pressed', () => {
      afficher([valide, expire], [auto, souscrit, autoExpire]);
      onglet('Souscrits').click();
      fixture.detectChanges();
      expect(titres()).toHaveLength(1);
      expect(titres()[0]).toContain('Toyota');
      expect(onglet('Souscrits').getAttribute('aria-pressed')).toBe('true');
      expect(onglet('Souscrits').textContent).toContain('✓');
      expect(onglet('Valides').getAttribute('aria-pressed')).toBe('false');
    });

    it('le filtre Auto ne garde que les devis auto, le filtre Habitation que les habitations', () => {
      afficher([valide], [auto]);
      filtre('Auto').click();
      fixture.detectChanges();
      expect(page.querySelectorAll('.devis-ligne--auto')).toHaveLength(1);
      expect(page.querySelectorAll('.devis-ligne')).toHaveLength(1);
      filtre('Habitation').click();
      fixture.detectChanges();
      expect(page.querySelectorAll('.devis-ligne--auto')).toHaveLength(0);
      expect(page.querySelectorAll('.devis-ligne')).toHaveLength(1);
    });

    it('la recherche ignore accents et majuscules (véhicule, adresse, formule)', () => {
      afficher([valide], [auto, souscrit]);
      saisir('CLIO');
      expect(titres()).toHaveLength(1);
      saisir('intermediaire');
      expect(titres()).toHaveLength(1);
      saisir('lilas');
      expect(titres()).toEqual(['Formule Confort']);
    });

    it('affiche un message quand rien ne correspond, sans perdre les devis', () => {
      afficher([valide], [auto]);
      saisir('zzz');
      expect(page.textContent).toContain('Aucun devis ne correspond');
      saisir('');
      expect(page.querySelectorAll('.devis-ligne')).toHaveLength(2);
    });

    it('garde les boutons de nouveau devis en haut, un seul principal', () => {
      afficher([valide]);
      const boutons = Array.from(page.querySelectorAll('.mes-devis__nouveau a'));
      expect(boutons.map((b) => b.textContent?.trim())).toEqual(['Nouveau devis habitation', 'Nouveau devis auto']);
      expect(boutons.filter((b) => !b.classList.contains('btn--contour'))).toHaveLength(1);
    });

    it('classe un devis auto souscrit à part, jamais expiré', () => {
      afficher([], [souscrit]);
      expect(page.querySelector('.badge--souscrit')).not.toBeNull();
      onglet('Expirés').click();
      fixture.detectChanges();
      expect(page.querySelectorAll('.devis-ligne')).toHaveLength(0);
    });
  });

});
