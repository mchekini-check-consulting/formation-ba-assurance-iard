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

    const bloc = page.querySelector('.non-modifiables')!;
    expect(bloc.querySelector('h2')?.textContent).toBe('Informations non modifiables');
    expect(bloc.textContent).toContain('camille@exemple.fr');
    expect(bloc.textContent).toContain('12/04/1988');
    expect(bloc.textContent).toContain('Pour les modifier, contactez le service client.');
    expect(bloc.querySelector('input')).toBeNull();
  });

  it('une date de naissance jamais saisie est « Non renseignée »', () => {
    charger({ ...CAMILLE, dateNaissance: null });

    expect(page.querySelector('.non-modifiables')?.textContent).toContain('Non renseignée');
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
});
