import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MonCompte as Informations } from '../../core/model/mon-compte';
import { ConnexionService } from '../../core/service/connexion.service';
import { EspaceClientService } from '../../core/service/espace-client.service';
import { MonCompte } from './mon-compte';

const URL = '/api/assurance-iard-api/mon-compte';

const CAMILLE: Informations = {
  email: 'camille@exemple.fr',
  dateNaissance: '1988-04-12',
  civilite: 'madame',
  prenom: 'Camille',
  nom: 'Durand',
  telephone: '0612345670',
  adresse: '8 allée des Tests',
  codePostal: '33000',
  ville: 'Bordeaux',
};

describe('US-66 : écran « Mon compte »', () => {
  let fixture: ComponentFixture<MonCompte>;
  let page: HTMLElement;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    TestBed.inject(ConnexionService).emailClient.set(CAMILLE.email);
    fixture = TestBed.createComponent(MonCompte);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
  });

  afterEach(() => http.verify());

  const charger = (compte: Informations = CAMILLE): void => {
    http.expectOne(URL).flush(compte);
    fixture.detectChanges();
  };
  const champ = (id: string): HTMLInputElement => page.querySelector<HTMLInputElement>(`#${id}`)!;
  const saisir = (id: string, valeur: string): void => {
    champ(id).value = valeur;
    champ(id).dispatchEvent(new Event('input'));
    fixture.detectChanges();
  };
  const bouton = (libelle: string): HTMLButtonElement =>
    Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.trim() === libelle)!;
  const cliquer = (libelle: string): void => {
    bouton(libelle).click();
    fixture.detectChanges();
  };

  it('AC1 : informations modifiables dans des champs, e-mail et date de naissance en texte simple', () => {
    charger();

    expect(champ('prenom').value).toBe('Camille');
    expect(champ('nom').value).toBe('Durand');
    expect(champ('telephone').value).toBe('0612345670');
    expect(champ('adresse').value).toBe('8 allée des Tests');
    expect(champ('codePostal').value).toBe('33000');
    expect(champ('ville').value).toBe('Bordeaux');
    expect(bouton('Madame').getAttribute('aria-pressed')).toBe('true');

    const bloc = page.querySelector('.profil')!;
    expect(bloc.textContent).toContain('camille@exemple.fr');
    expect(bloc.textContent).toContain('12/04/1988');
    expect(bloc.textContent).toContain('Pour les modifier, contactez le service client.');
    expect(bloc.querySelector('input')).toBeNull();
  });

  it('une date de naissance jamais saisie est « Non renseignée »', () => {
    charger({ ...CAMILLE, dateNaissance: null });

    expect(page.querySelector('.profil')?.textContent).toContain('Non renseignée');
  });

  it('AC2 : enregistre, confirme et met à jour le nom de l’en-tête', () => {
    charger();
    saisir('prenom', 'Camille-Marie');
    saisir('telephone', '07 11 22 33 44');
    cliquer('Monsieur');
    cliquer('Enregistrer');

    const requete = http.expectOne(URL);
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({
      civilite: 'monsieur',
      prenom: 'Camille-Marie',
      nom: 'Durand',
      telephone: '0711223344',
      adresse: '8 allée des Tests',
      codePostal: '33000',
      ville: 'Bordeaux',
    });
    expect(bouton('Enregistrement…').disabled).toBe(true);
    requete.flush({ ...CAMILLE, civilite: 'monsieur', prenom: 'Camille-Marie', telephone: '0711223344' });
    fixture.detectChanges();

    expect(page.querySelector('[role="status"]')?.textContent?.trim()).toBe('Vos informations ont été enregistrées.');
    expect(champ('telephone').value).toBe('0711223344');
    expect(TestBed.inject(EspaceClientService).identite()).toEqual({
      email: 'camille@exemple.fr',
      prenom: 'Camille-Marie',
      nom: 'Durand',
    });
  });

  it('AC3 : une erreur sous chaque champ en faute, rien n’est envoyé', () => {
    charger({ ...CAMILLE, civilite: null });
    saisir('prenom', '');
    saisir('telephone', '0612');
    saisir('codePostal', '33');
    saisir('ville', '');
    cliquer('Enregistrer');

    http.expectNone(URL);
    expect(page.querySelector('#erreur-civilite')?.textContent).toContain('Choisissez votre civilité.');
    expect(page.querySelector('#erreur-prenom')?.textContent).toContain('Indiquez votre prénom.');
    expect(page.querySelector('#erreur-telephone')?.textContent).toContain('10 chiffres commençant par 0');
    expect(page.querySelector('#erreur-codePostal')?.textContent).toContain('5 chiffres');
    expect(page.querySelector('#erreur-ville')?.textContent).toContain('Indiquez votre ville.');
    expect(page.querySelector('#erreur-nom')).toBeNull();
    expect(champ('ville').getAttribute('aria-invalid')).toBe('true');

    // L'erreur disparaît dès que le champ est corrigé.
    saisir('ville', 'Pessac');
    expect(page.querySelector('#erreur-ville')).toBeNull();
  });

  it('AC6 : « Annuler » réaffiche les valeurs enregistrées et efface les erreurs', () => {
    charger();
    saisir('nom', '');
    saisir('ville', 'Pessac');
    cliquer('Monsieur');
    cliquer('Enregistrer');
    cliquer('Annuler');

    http.expectNone(URL);
    expect(champ('nom').value).toBe('Durand');
    expect(champ('ville').value).toBe('Bordeaux');
    expect(bouton('Madame').getAttribute('aria-pressed')).toBe('true');
    expect(page.querySelector('.erreur')).toBeNull();
  });

  it('un enregistrement refusé garde la saisie et affiche un message', () => {
    charger();
    saisir('ville', 'Pessac');
    cliquer('Enregistrer');
    http.expectOne(URL).flush(null, { status: 500, statusText: 'Erreur' });
    fixture.detectChanges();

    expect(page.querySelector('[role="alert"]')?.textContent).toContain("n'ont pas pu être enregistrées");
    expect(champ('ville').value).toBe('Pessac');
    expect(bouton('Enregistrer').disabled).toBe(false);
  });

  it('un chargement en échec affiche un message', () => {
    expect(page.textContent).toContain('Chargement de vos informations…');
    http.expectOne(URL).flush(null, { status: 500, statusText: 'Erreur' });
    fixture.detectChanges();

    expect(page.querySelector('[role="alert"]')?.textContent).toContain("n'ont pas pu être chargées");
    expect(page.querySelector('form')).toBeNull();
  });

  describe('refonte (étape 6 et retouche)', () => {
    it('carte profil : initiales, nom complet, sous-titre, e-mail et date de naissance en lecture seule', () => {
      charger();

      const profil = page.querySelector('.profil')!;
      expect(profil.querySelector('.profil__pastille')?.textContent?.trim()).toBe('CD');
      expect(profil.querySelector('.profil__nom')?.textContent?.trim()).toBe('Camille Durand');
      expect(profil.querySelector('.profil__nom')?.classList).toContain('serif');
      expect(profil.querySelector('.profil__sous-titre')?.textContent?.trim()).toBe("Client Assur'Easy");
      expect(Array.from(profil.querySelectorAll('.profil__details dt')).map((d) => d.textContent?.trim())).toEqual([
        'Adresse e-mail',
        'Date de naissance',
      ]);
      expect(Array.from(profil.querySelectorAll('.profil__details dd')).map((d) => d.textContent?.trim())).toEqual([
        'camille@exemple.fr',
        '12/04/1988',
      ]);
      expect(profil.querySelector('.profil__note')?.textContent?.trim()).toBe('Pour les modifier, contactez le service client.');
      expect(profil.querySelector('input, button')).toBeNull();
    });

    it('le nom de l’en-tête suit l’enregistrement', () => {
      charger();
      saisir('prenom', 'Anne');
      cliquer('Enregistrer');
      http.expectOne(URL).flush({ ...CAMILLE, prenom: 'Anne' });
      fixture.detectChanges();

      expect(page.querySelector('.profil__nom')?.textContent?.trim()).toBe('Anne Durand');
      expect(page.querySelector('.profil__pastille')?.textContent?.trim()).toBe('AD');
    });

    it('une seule carte : identité puis adresse, titres en serif, pastille ronde avec icône, phrase d’aide', () => {
      charger();

      expect(page.querySelectorAll('.carte').length).toBe(1);
      const parties = Array.from(page.querySelectorAll('.carte .mon-compte__partie'));
      expect(parties.map((p) => p.querySelector('h2')?.textContent?.trim())).toEqual(['Mon identité', 'Mon adresse']);
      expect(parties.every((p) => p.querySelector('h2')?.classList.contains('serif'))).toBe(true);
      expect(parties.every((p) => p.querySelector('.partie-entete__pastille svg'))).toBe(true);
      expect(parties[0].querySelector('.partie-entete__aide')?.textContent?.trim()).toBe(
        'Ces informations nous permettent de vous contacter.',
      );
      expect(parties[1].querySelector('.partie-entete__aide')?.textContent).toContain(
        'ne modifie pas l\'adresse du logement assuré',
      );
      expect(page.querySelector('.non-modifiables')).toBeNull();
      expect(page.querySelector('.devis-ligne')).toBeNull();
    });

    it('champs : Prénom, Nom et Téléphone sur une ligne ; Adresse, Code postal et Ville sur une ligne', () => {
      charger();

      const dans = (id: string, bloc: string): boolean => champ(id).closest(bloc) !== null;
      expect(['prenom', 'nom', 'telephone'].every((id) => dans(id, '.mon-compte__champs--identite'))).toBe(true);
      expect(['adresse', 'codePostal', 'ville'].every((id) => dans(id, '.mon-compte__champs--adresse'))).toBe(true);
      // Aucun champ n'est forcé sur toute la largeur : chacun occupe sa colonne.
      for (const id of ['prenom', 'nom', 'telephone', 'adresse', 'codePostal', 'ville']) {
        expect(champ(id).closest('.champ')!.classList.contains('champ--pleine'), id).toBe(false);
      }
    });

    it('civilité : deux pastilles, aucune choisie quand la valeur est vide, ✓ et aria-pressed sur le choix', () => {
      charger({ ...CAMILLE, civilite: null });

      expect(page.querySelectorAll('.civilite__option').length).toBe(2);
      expect(page.querySelector('.civilite__option--actif')).toBeNull();
      expect(page.querySelectorAll('.civilite__option[aria-pressed="false"]').length).toBe(2);

      cliquer('Monsieur');
      const actif = page.querySelector('.civilite__option--actif')!;
      expect(actif.textContent?.trim()).toBe('Monsieur');
      expect(actif.getAttribute('aria-pressed')).toBe('true');
    });

    it('barre d’actions : « Annuler » (contour) puis « Enregistrer » (principal, à droite), seul bouton principal de la page', () => {
      charger();

      const barre = page.querySelector('.carte .mon-compte__actions')!;
      expect(Array.from(barre.querySelectorAll('button')).map((b) => b.textContent?.trim())).toEqual(['Annuler', 'Enregistrer']);
      expect(Array.from(page.querySelectorAll('button.btn:not(.btn--contour)')).map((b) => b.textContent?.trim())).toEqual([
        'Enregistrer',
      ]);
    });

    it('chaque champ a une étiquette visible', () => {
      charger();

      for (const id of ['prenom', 'nom', 'telephone', 'adresse', 'codePostal', 'ville']) {
        expect(page.querySelector(`label[for="${id}"]`)?.textContent?.trim(), id).toBeTruthy();
      }
    });

    it('la confirmation d’enregistrement est un message d’état (rose pâle avec ✓ côté style)', () => {
      charger();
      saisir('prenom', 'Camille-Anne');
      cliquer('Enregistrer');
      http.expectOne(URL).flush({ ...CAMILLE, prenom: 'Camille-Anne' });
      fixture.detectChanges();

      const message = page.querySelector('.mon-compte__succes')!;
      expect(message.getAttribute('role')).toBe('status');
      expect(message.textContent?.trim().length).toBeGreaterThan(0);
    });

    it('une erreur de saisie s’affiche sous le champ et rien n’est envoyé', () => {
      charger();
      saisir('prenom', '');
      cliquer('Enregistrer');

      expect(page.querySelector('#erreur-prenom')?.getAttribute('role')).toBe('alert');
      expect(champ('prenom').getAttribute('aria-invalid')).toBe('true');
    });

    it('grille : profil, carte d’aide puis formulaire (le formulaire est à droite sur grand écran)', () => {
      charger();

      const grille = page.querySelector('.mon-compte__grille')!;
      expect(Array.from(grille.children).map((e) => e.tagName)).toEqual(['SECTION', 'ASIDE', 'FORM']);
      expect(grille.children[0].classList).toContain('profil');
    });

    it('colonne latérale : une seule carte d’aide, une phrase et un lien vers l’aide existante', () => {
      charger();

      const aide = page.querySelector('.aide-compte')!;
      expect(page.querySelectorAll('aside').length).toBe(1);
      expect(aide.querySelector('h2')?.textContent?.trim()).toBe("Besoin d'aide ?");
      expect(aide.querySelector('p')?.textContent?.trim()).toBe(
        'Une question sur vos informations ou vos contrats ? Notre équipe vous répond.',
      );
      const lien = aide.querySelector('a')!;
      expect(lien.textContent?.trim()).toBe("Consulter l'aide");
      expect(lien.getAttribute('href')).toBe('/#section-aide');
      expect(aide.classList).toContain('sur-fonce');
    });

    it('la carte d’aide n’ajoute ni bouton principal ni champ au formulaire', () => {
      charger();

      expect(page.querySelectorAll('form input').length).toBe(6);
      expect(Array.from(page.querySelectorAll('button.btn:not(.btn--contour)')).map((b) => b.textContent?.trim())).toEqual([
        'Enregistrer',
      ]);
    });
  });
});
