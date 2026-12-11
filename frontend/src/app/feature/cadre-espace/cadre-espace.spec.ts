import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RouterTestingHarness } from '@angular/router/testing';
import { Router, provideRouter } from '@angular/router';
import { AnnonceService } from '../../core/service/annonce.service';
import { ConnexionService } from '../../core/service/connexion.service';
import { EspaceClientService } from '../../core/service/espace-client.service';
import { CadreEspace } from './cadre-espace';

/** Page enfant fictive, affichée par le gabarit de route. */
@Component({ template: '<p class="projete">Contenu</p>' })
class PageDEssai {}

const URL_TABLEAU = '/api/assurance-iard-api/espace-client/tableau-de-bord';

describe('CadreEspace : en-tête et barre latérale (US-18, maquette ; US-04)', () => {
  let fixture: ComponentFixture<CadreEspace>;
  let page: HTMLElement;
  let http: HttpTestingController;
  let connexion: ConnexionService;
  let router: Router;

  const afficherAvec = (profil: string, droits: string[]): void => {
    connexion.profilClient.set(profil);
    connexion.droitsClient.set(droits);
    fixture = TestBed.createComponent(CadreEspace);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
  };
  const liens = (selecteur: string): string[] =>
    Array.from(page.querySelectorAll(`${selecteur} a`)).map((lien) => lien.textContent?.trim() ?? '');

  beforeEach(() => {
    sessionStorage.setItem('assureasy.session', 'session');
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'espace-client', component: CadreEspace, children: [{ path: '', component: PageDEssai }] },
          { path: 'espace-client/contrats/:numero', children: [] },
          { path: 'back-office/clients/:id', children: [] },
        ]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    connexion = TestBed.inject(ConnexionService);
    router = TestBed.inject(Router);
    connexion.emailClient.set('ines@exemple.fr');
  });

  afterEach(() => {
    http.verify();
    sessionStorage.clear();
  });

  it('gabarit de route : affiche la page enfant à droite de la barre latérale', async () => {
    connexion.droitsClient.set([]);
    const harnais = await RouterTestingHarness.create('/espace-client');
    const rendu = harnais.routeNativeElement?.closest('iard-cadre-espace') ?? harnais.fixture.nativeElement;
    expect(rendu.querySelector('.cadre > main .projete')?.textContent).toBe('Contenu');
    expect(rendu.querySelector('.cadre > aside.barre')).not.toBeNull();
  });

  describe('en-tête', () => {
    it('initiales dans un rond, prénom et nom avec une majuscule initiale, même saisis en majuscules', () => {
      afficherAvec('ASSURE', ['CONTRATS:CONSULTER']);
      http.expectOne(URL_TABLEAU).flush({ prenom: 'INES', nom: 'BRAHIMI' });
      fixture.detectChanges();

      expect(page.querySelector('.compte__initiales')?.textContent?.trim()).toBe('IB');
      expect(page.querySelector('.compte__nom')?.textContent?.trim()).toBe('Ines Brahimi');
    });

    it("ne relit pas l'identité déjà connue pour ce compte", () => {
      TestBed.inject(EspaceClientService).identite.set({ email: 'ines@exemple.fr', prenom: 'Inès', nom: 'Brahimi' });
      afficherAvec('ASSURE', ['CONTRATS:CONSULTER']);

      http.expectNone(URL_TABLEAU);
      expect(page.querySelector('.compte__nom')?.textContent?.trim()).toBe('Inès Brahimi');
    });

    it("n'affiche jamais l'identité d'un autre compte : l'e-mail en attendant", () => {
      TestBed.inject(EspaceClientService).identite.set({ email: 'autre@exemple.fr', prenom: 'Bruno', nom: 'Petit' });
      afficherAvec('GESTIONNAIRE', []);

      expect(page.querySelector('.compte__nom')?.textContent?.trim()).toBe('ines@exemple.fr');
      expect(page.querySelector('.compte__initiales')).toBeNull();
    });

    it('« Se déconnecter » ferme la session, oublie l’identité et revient à l’accueil (US-07, AC3)', () => {
      TestBed.inject(EspaceClientService).identite.set({ email: 'ines@exemple.fr', prenom: 'Inès', nom: 'Brahimi' });
      afficherAvec('ASSURE', []);
      vi.spyOn(router, 'navigate').mockResolvedValue(true);

      page.querySelector<HTMLButtonElement>('.compte__deconnexion')!.click();
      const requete = http.expectOne('/api/assurance-iard-api/session');
      expect(requete.request.method).toBe('DELETE');
      requete.flush(null, { status: 204, statusText: 'No Content' });

      expect(TestBed.inject(EspaceClientService).identite()).toBeNull();
      expect(router.navigate).toHaveBeenCalledWith(['/']);
      expect(TestBed.inject(AnnonceService).prendre()).toBe('Vous êtes bien déconnecté.');
    });
  });

  describe('navigation client (ordre de la maquette, droits du profil)', () => {
    it('un assuré voit Tableau de bord, Mes contrats, Mes devis, Mes documents, Mes factures (US-22), Mes sinistres (US-24), Mon compte (US-66)', () => {
      afficherAvec('ASSURE', ['CONTRATS:CONSULTER', 'DEVIS:CONSULTER', 'DOCUMENTS:CONSULTER', 'SINISTRES:CONSULTER']);
      http.expectOne(URL_TABLEAU).flush({ prenom: 'Alice', nom: 'Martin' });

      expect(liens('.barre__navigation')).toEqual([
        'Tableau de bord',
        'Mes contrats',
        'Mes devis',
        'Mes documents',
        'Mes factures',
        'Mes sinistres',
        'Mon compte',
      ]);
    });

    it('US-66 : un prospect voit « Mon compte »', () => {
      afficherAvec('PROSPECT', ['CONTRATS:CONSULTER']);
      http.expectOne(URL_TABLEAU).flush({ prenom: 'David', nom: 'Leroy' });

      expect(liens('.barre__navigation')).toContain('Mon compte');
    });

    it.each(['GESTIONNAIRE', 'ADMINISTRATEUR'])('US-66 : « Mon compte » est masqué pour le profil %s', (profil) => {
      afficherAvec(profil, ['CONTRATS:CONSULTER']);
      http.expectOne(URL_TABLEAU).flush({ prenom: 'Gina', nom: 'Interne' });

      expect(liens('.barre__navigation')).toContain('Mes contrats');
      expect(liens('.barre__navigation')).not.toContain('Mon compte');
    });

    it('une rubrique dont le droit est retiré disparaît (US-04, AC5)', () => {
      afficherAvec('ASSURE', ['DEVIS:CONSULTER']);

      expect(liens('.barre__navigation')).toEqual(['Tableau de bord', 'Mes devis']);
    });

    it('le lien actif est mis en évidence et annoncé (aria-current), y compris sur une page en dessous', async () => {
      afficherAvec('ASSURE', ['CONTRATS:CONSULTER', 'DEVIS:CONSULTER']);
      http.expectOne(URL_TABLEAU).flush({ prenom: 'Alice', nom: 'Martin' });
      await router.navigateByUrl('/espace-client/contrats/AE-1');
      fixture.detectChanges();

      const actif = page.querySelectorAll('.barre__lien--actif');
      expect(Array.from(actif).map((lien) => lien.textContent?.trim())).toEqual(['Mes contrats']);
      expect(actif[0].getAttribute('aria-current')).toBe('page');
      // « Tableau de bord » n'est actif que sur son adresse exacte.
      expect(page.querySelector('a[href="/espace-client"]')?.getAttribute('aria-current')).toBeNull();
    });

    it('le lien interne de la page affichée est actif dans le bloc « Espace interne »', async () => {
      afficherAvec('ADMINISTRATEUR', ['COMPTES_UTILISATEURS:CONSULTER', 'PROFILS:CONSULTER']);
      await router.navigateByUrl('/back-office/clients/12');
      fixture.detectChanges();

      expect(page.querySelector('.interne .barre__lien--actif')?.textContent?.trim()).toBe('Dossiers clients');
    });
  });

  describe('espace interne (US-04)', () => {
    it("n'apparaît jamais pour un assuré, même avec le droit « Comptes »", () => {
      afficherAvec('ASSURE', ['COMPTES_UTILISATEURS:CONSULTER', 'PROFILS:CONSULTER']);

      expect(page.querySelector('.interne')).toBeNull();
      expect(liens('.barre')).not.toContain('Dossiers clients');
    });

    it("n'apparaît jamais pour un prospect", () => {
      afficherAvec('PROSPECT', ['DEVIS:CONSULTER']);
      expect(page.querySelector('.interne')).toBeNull();
    });

    it("l'administrateur voit un bloc séparé « Espace interne » en bas de la barre latérale", () => {
      afficherAvec('ADMINISTRATEUR', ['COMPTES_UTILISATEURS:CONSULTER', 'PROFILS:CONSULTER']);

      expect(page.querySelector('.interne__titre')?.textContent).toBe('Espace interne');
      expect(liens('.interne')).toEqual(['Dossiers clients', 'Gérer les profils', 'Journal des accès refusés']);
      expect(liens('.barre__navigation')).not.toContain('Dossiers clients');
      // Refonte : le bas de la barre (sinistre, identité) vient après le bloc interne.
      expect(page.querySelector('.barre__defilement')?.lastElementChild?.classList).toContain('interne');
    });

    it('le gestionnaire voit les dossiers clients mais pas la gestion des profils', () => {
      afficherAvec('GESTIONNAIRE', ['COMPTES_UTILISATEURS:CONSULTER']);

      expect(liens('.interne')).toEqual(['Dossiers clients']);
    });
  });

  describe('petit écran : barre fine et tiroir de navigation', () => {
    const bouton = (): HTMLButtonElement => page.querySelector<HTMLButtonElement>('.entete-mobile__menu')!;
    const tiroir = (): HTMLElement => page.querySelector<HTMLElement>('#barre-laterale')!;

    beforeEach(() => {
      afficherAvec('ASSURE', ['CONTRATS:CONSULTER', 'SINISTRES:CONSULTER']);
      http.expectOne(URL_TABLEAU).flush({ prenom: 'Ines', nom: 'Brahimi' });
      // Le focus ne se déplace que sur un élément présent dans la page.
      document.body.appendChild(page);
    });
    // jsdom ne donne pas le focus à un élément masqué : la barre fine est masquée sur ordinateur, on l'affiche ici.
    let styleMobile: HTMLStyleElement;
    beforeEach(() => {
      styleMobile = document.createElement('style');
      styleMobile.textContent = '.entete-mobile { display: flex !important; }';
      document.head.appendChild(styleMobile);
    });
    afterEach(() => {
      page.remove();
      styleMobile.remove();
    });

    it('une barre fine avec le logo et un bouton « Menu » relié au tiroir (aria-controls), fermé au départ', () => {
      expect(page.querySelector('.entete-mobile .logo')).not.toBeNull();
      expect(bouton().textContent?.trim()).toBe('Menu');
      expect(bouton().getAttribute('aria-controls')).toBe('barre-laterale');
      expect(bouton().getAttribute('aria-expanded')).toBe('false');
      expect(tiroir().classList).not.toContain('barre--ouverte');
    });

    it('le bouton ouvre puis ferme le tiroir, qui garde navigation, sinistre et bloc utilisateur', () => {
      bouton().click();
      fixture.detectChanges();

      expect(bouton().getAttribute('aria-expanded')).toBe('true');
      expect(tiroir().classList).toContain('barre--ouverte');
      expect(tiroir().querySelector('.barre__navigation')).not.toBeNull();
      expect(tiroir().querySelector('.barre__sinistre')).not.toBeNull();
      expect(tiroir().querySelector('.compte__deconnexion')).not.toBeNull();

      bouton().click();
      fixture.detectChanges();
      expect(bouton().getAttribute('aria-expanded')).toBe('false');
      expect(tiroir().classList).not.toContain('barre--ouverte');
    });

    it('Échap ferme le tiroir et renvoie le focus au bouton', () => {
      bouton().click();
      fixture.detectChanges();

      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
      fixture.detectChanges();

      expect(tiroir().classList).not.toContain('barre--ouverte');
      expect(document.activeElement).toBe(bouton());
    });

    it('Échap sans tiroir ouvert ne fait rien', () => {
      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
      fixture.detectChanges();

      expect(bouton().getAttribute('aria-expanded')).toBe('false');
    });

    it('un clic sur un lien ferme le tiroir, focus renvoyé au bouton', () => {
      bouton().click();
      fixture.detectChanges();

      tiroir().querySelector<HTMLAnchorElement>('.barre__navigation a')!.click();
      fixture.detectChanges();

      expect(tiroir().classList).not.toContain('barre--ouverte');
      expect(bouton().getAttribute('aria-expanded')).toBe('false');
      expect(document.activeElement).toBe(bouton());
    });
  });

  describe('refonte : accessibilité et bas de barre', () => {
    it('le lien « Aller au contenu » est le premier élément et vise la zone principale', () => {
      afficherAvec('ASSURE', ['CONTRATS:CONSULTER']);
      http.expectOne(URL_TABLEAU).flush({ prenom: 'Ines', nom: 'Brahimi' });

      const evitement = page.querySelector('a')!;
      expect(evitement.textContent?.trim()).toBe('Aller au contenu');
      expect(evitement.getAttribute('href')).toBe('#contenu');
      expect(page.querySelector('main#contenu')).not.toBeNull();
    });

    it('« Déclarer un sinistre » est dans le bas de la barre pour qui a le droit Sinistres', () => {
      afficherAvec('ASSURE', ['CONTRATS:CONSULTER', 'SINISTRES:CONSULTER']);
      http.expectOne(URL_TABLEAU).flush({ prenom: 'Ines', nom: 'Brahimi' });

      const bouton = page.querySelector('.barre__bas .barre__sinistre');
      expect(bouton?.textContent?.trim()).toBe('Déclarer un sinistre');
      expect(bouton?.getAttribute('href')).toBe('/espace-client/sinistres/declarer');
    });

    it('sans le droit Sinistres, pas de bouton « Déclarer un sinistre »', () => {
      afficherAvec('ASSURE', ['CONTRATS:CONSULTER']);
      http.expectOne(URL_TABLEAU).flush({ prenom: 'Ines', nom: 'Brahimi' });

      expect(page.querySelector('.barre__sinistre')).toBeNull();
    });
  });
});
