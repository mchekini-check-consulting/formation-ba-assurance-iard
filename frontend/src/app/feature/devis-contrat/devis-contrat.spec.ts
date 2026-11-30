import { RECO_CONFORT } from '../../core/model/tarif.exemples';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { DevisService } from '../../core/service/devis.service';
import { DevisContrat } from './devis-contrat';

const UN_CONTRAT = {
  numero: 'AE-2026-000001',
  statut: 'EN_ATTENTE_DE_SIGNATURE',
  civilite: 'M.',
  prenom: 'Jean',
  nom: 'Dupont',
  telephone: '0612345678',
  adresseLogement: '12 rue des Lilas',
  codePostal: '75001',
  ville: 'Paris',
  typeLogement: 'appartement',
  surface: 45,
  formule: 'confort',
  options: ['assistance-depannage'],
  franchise: 300,
  cotisationMensuelle: 18.5,
  cotisationAnnuelle: 222.0,
  jourPrelevement: 10,
  ibanFin: '7890',
  rum: 'AE-2026-ABCDEF12',
  datePremierPrelevement: '2026-12-10',
  dateEffet: '2026-12-01',
  resiliationHamon: false,
  dateCreation: '2026-11-05',
};

const remplirDevis = (devis: DevisService): void => {
  devis.validerRecommandation('7c9e6679-7425-40de-944b-e07fc1f90ae7', RECO_CONFORT);
  devis.franchiseChoisie.set('300');
  devis.mettreAJour({
    adresse: '12 rue des Lilas',
    codePostal: '75001',
    ville: 'Paris',
    typeLogement: 'appartement',
    surface: '45',
  });
  devis.mandatSigne.set(true);
};

const genererContrat = (fixture: ComponentFixture<DevisContrat>, http: HttpTestingController): void => {
  http.expectOne((req) => req.method === 'POST' && req.url.includes('/devis/contrat') && !req.url.includes('/signature')).flush(UN_CONTRAT);
  fixture.detectChanges();
};

const cocherAcceptation = (page: HTMLElement, fixture: ComponentFixture<DevisContrat>): void => {
  const checkbox = page.querySelector<HTMLInputElement>('input[type="checkbox"]')!;
  checkbox.checked = true;
  checkbox.dispatchEvent(new Event('change'));
  fixture.detectChanges();
};

describe('DevisContrat', () => {
  let fixture: ComponentFixture<DevisContrat>;
  let page: HTMLElement;
  let devis: DevisService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    devis = TestBed.inject(DevisService);
    remplirDevis(devis);
    fixture = TestBed.createComponent(DevisContrat);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('appelle POST /devis/contrat au demarrage', () => {
    const requete = http.expectOne((req) => req.method === 'POST' && req.url.includes('/devis/contrat'));
    expect(requete.request.body.referenceDevis).toBe('7c9e6679-7425-40de-944b-e07fc1f90ae7');
    requete.flush(UN_CONTRAT);
  });

  it('affiche le numero de contrat apres generation', () => {
    genererContrat(fixture, http);
    expect(page.textContent).toContain('AE-2026-000001');
  });

  it('affiche le picto de la formule dans les garanties', () => {
    genererContrat(fixture, http);
    fixture.detectChanges();
    expect(page.querySelector('img.picto-formule')?.getAttribute('src')).toBe('picto-confort.png');
  });

  it('affiche le nom du souscripteur en titlecase', () => {
    genererContrat(fixture, http);
    expect(page.textContent).toContain('Dupont');
  });

  it('affiche un message de chargement initialement', () => {
    expect(page.textContent).toContain('Génération');
    http.expectOne((req) => req.method === 'POST').flush(UN_CONTRAT);
  });

  it('affiche la mention Hamon si le contrat le prevoit', () => {
    http.expectOne((req) => req.method === 'POST').flush({ ...UN_CONTRAT, resiliationHamon: true });
    fixture.detectChanges();
    expect(page.textContent).toContain('Hamon');
  });

  it('AC1 : le bouton Recevoir le code est desactive tant que la case nest pas cochee', () => {
    genererContrat(fixture, http);
    const bouton = page.querySelector<HTMLButtonElement>('button.btn')!;
    expect(bouton.disabled).toBe(true);
  });

  it('AC1 : le bouton Recevoir le code sactive apres avoir coche la case', () => {
    genererContrat(fixture, http);
    cocherAcceptation(page, fixture);
    const bouton = page.querySelector<HTMLButtonElement>('button.btn')!;
    expect(bouton.disabled).toBe(false);
  });

  it('AC2 : envoie le code et affiche email masque', () => {
    genererContrat(fixture, http);
    cocherAcceptation(page, fixture);

    page.querySelector<HTMLButtonElement>('button.btn')!.click();
    fixture.detectChanges();

    http.expectOne((req) => req.method === 'POST' && req.url.includes('/signature/code') && !req.url.includes('/renvoyer'))
      .flush({ emailMasque: 'j***@example.com' });
    fixture.detectChanges();

    expect(page.textContent).toContain('j***@example.com');
    expect(page.querySelector('#code-signature')).toBeTruthy();
  });

  it('AC3 : valide la signature et affiche le contrat actif', () => {
    genererContrat(fixture, http);
    cocherAcceptation(page, fixture);

    page.querySelector<HTMLButtonElement>('button.btn')!.click();
    http.expectOne((req) => req.url.includes('/signature/code') && !req.url.includes('/renvoyer'))
      .flush({ emailMasque: 'j***@example.com' });
    fixture.detectChanges();

    const codeInput = page.querySelector<HTMLInputElement>('#code-signature')!;
    codeInput.value = '123456';
    codeInput.dispatchEvent(new InputEvent('input'));
    fixture.detectChanges();

    page.querySelector<HTMLButtonElement>('button.btn')!.click();
    fixture.detectChanges();

    http.expectOne((req) => req.method === 'POST' && req.url.includes('/signature') && !req.url.includes('/code'))
      .flush({ ...UN_CONTRAT, statut: 'ACTIF' });
    fixture.detectChanges();

    // US-17 : la confirmation remplace la relecture ; le contrat est relu pour obtenir ses documents.
    http.expectOne((req) => req.method === 'GET' && req.url.endsWith('/devis/contrat/7c9e6679-7425-40de-944b-e07fc1f90ae7'))
      .flush({ ...UN_CONTRAT, statut: 'ACTIF' });
    fixture.detectChanges();
    expect(page.textContent).toContain('Votre logement est assuré');
  });

  const signer = (reponse: object, relecture: object | null): void => {
    genererContrat(fixture, http);
    cocherAcceptation(page, fixture);
    page.querySelector<HTMLButtonElement>('button.btn')!.click();
    http.expectOne((req) => req.url.includes('/signature/code')).flush({ emailMasque: 'j***@example.com' });
    fixture.detectChanges();
    const codeInput = page.querySelector<HTMLInputElement>('#code-signature')!;
    codeInput.value = '123456';
    codeInput.dispatchEvent(new InputEvent('input'));
    fixture.detectChanges();
    page.querySelector<HTMLButtonElement>('button.btn')!.click();
    http.expectOne((req) => req.method === 'POST' && req.url.endsWith('/signature')).flush(reponse);
    fixture.detectChanges();
    const get = http.expectOne((req) => req.method === 'GET');
    if (relecture) {
      get.flush(relecture);
    } else {
      get.flush('erreur', { status: 500, statusText: 'Erreur' });
    }
    fixture.detectChanges();
  };

  const SIGNE = {
    ...UN_CONTRAT,
    statut: 'ACTIF',
    dateSignature: '2026-11-05',
    dateLimiteRenonciation: '2026-11-19',
    documents: { conditionsParticulieres: 1, attestation: 2, conditionsGenerales: 3, mandatSepa: 4, ficheConseil: null },
  };

  it('US-17 AC1 : numéro, date d’effet, Accéder à mon espace et Mon attestation', () => {
    signer({ ...UN_CONTRAT, statut: 'ACTIF' }, SIGNE);

    expect(page.textContent).toContain('AE-2026-000001');
    expect(page.textContent).toContain('01/12/2026');
    const liens = Array.from(page.querySelectorAll<HTMLAnchorElement>('.confirmation__actions a'));
    expect(liens.map((lien) => lien.textContent?.trim())).toEqual(['Accéder à mon espace', 'Mon attestation']);
    expect(liens[0].getAttribute('href')).toBe('/espace-client');
    expect(liens[1].getAttribute('href')).toBe('/espace-client/documents/2');
  });

  it('US-17 AC2 : les cinq documents, avec un lien quand ils existent', () => {
    signer({ ...UN_CONTRAT, statut: 'ACTIF' }, SIGNE);

    const items = Array.from(page.querySelectorAll('.encadre__liste li'));
    expect(items.map((item) => item.textContent?.trim())).toEqual([
      'Contrat signé (conditions particulières)',
      'Attestation d’assurance',
      'Conditions générales',
      'Mandat de prélèvement SEPA',
      'Fiche conseil',
    ]);
    expect(items[2].querySelector('a')?.getAttribute('href')).toBe('/espace-client/documents/3');
    expect(items[4].querySelector('a')).toBeNull();
    expect(page.textContent).toContain('envoyés par e-mail');
  });

  it('US-17 AC3 : encadré de renonciation avec la date limite et le lien', () => {
    signer({ ...UN_CONTRAT, statut: 'ACTIF' }, SIGNE);

    const encadre = page.querySelector('.encadre--renonciation')!;
    expect(encadre.textContent).toContain('Vous pouvez encore changer d\'avis');
    expect(encadre.textContent).toContain('19/11/2026');
    expect(encadre.querySelector('a')?.textContent).toContain('Renoncer à mon contrat');
  });

  it('US-17 AC4 : section ancien contrat seulement si la résiliation a été demandée', () => {
    signer({ ...UN_CONTRAT, statut: 'ACTIF' }, { ...SIGNE, resiliationHamon: true });
    expect(page.textContent).toContain('Votre ancien contrat');
    expect(page.textContent).toContain('Assur\'Easy s\'en charge');
  });

  it('US-17 : sans ancien contrat ni documents relus, la confirmation reste affichée', () => {
    signer({ ...UN_CONTRAT, statut: 'ACTIF' }, null);

    expect(page.textContent).toContain('Votre logement est assuré');
    expect(page.textContent).not.toContain('Votre ancien contrat');
    const attestation = Array.from(page.querySelectorAll<HTMLAnchorElement>('.confirmation__actions a'))[1];
    expect(attestation.getAttribute('href')).toBe('/espace-client/documents');
  });

  it('AC4 : affiche les essais restants si le code est incorrect', () => {
    genererContrat(fixture, http);
    cocherAcceptation(page, fixture);

    page.querySelector<HTMLButtonElement>('button.btn')!.click();
    http.expectOne((req) => req.url.includes('/signature/code') && !req.url.includes('/renvoyer'))
      .flush({ emailMasque: 'j***@example.com' });
    fixture.detectChanges();

    const codeInput = page.querySelector<HTMLInputElement>('#code-signature')!;
    codeInput.value = '999999';
    codeInput.dispatchEvent(new InputEvent('input'));
    fixture.detectChanges();

    page.querySelector<HTMLButtonElement>('button.btn')!.click();
    fixture.detectChanges();

    http.expectOne((req) => req.url.includes('/signature') && !req.url.includes('/code'))
      .flush({ title: 'err', essaisRestants: 2 }, { status: 422, statusText: 'Unprocessable Entity' });
    fixture.detectChanges();

    expect(page.textContent).toContain('2 essai');
    expect(page.querySelector('#code-signature')).toBeTruthy();
  });

  it('AC5 : desactive la saisie apres epuisement des essais', () => {
    genererContrat(fixture, http);
    cocherAcceptation(page, fixture);

    page.querySelector<HTMLButtonElement>('button.btn')!.click();
    http.expectOne((req) => req.url.includes('/signature/code') && !req.url.includes('/renvoyer'))
      .flush({ emailMasque: 'j***@example.com' });
    fixture.detectChanges();

    const codeInput = page.querySelector<HTMLInputElement>('#code-signature')!;
    codeInput.value = '999999';
    codeInput.dispatchEvent(new InputEvent('input'));
    fixture.detectChanges();

    page.querySelector<HTMLButtonElement>('button.btn')!.click();
    fixture.detectChanges();

    http.expectOne((req) => req.url.includes('/signature') && !req.url.includes('/code'))
      .flush({ title: 'err' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();

    expect(page.querySelector<HTMLInputElement>('#code-signature')!.disabled).toBe(true);
    expect(page.querySelector('button.lien-renvoyer')).toBeTruthy();
  });

  it('AC6 : affiche un message expiration et invite a renvoyer le code', () => {
    genererContrat(fixture, http);
    cocherAcceptation(page, fixture);

    page.querySelector<HTMLButtonElement>('button.btn')!.click();
    http.expectOne((req) => req.url.includes('/signature/code') && !req.url.includes('/renvoyer'))
      .flush({ emailMasque: 'j***@example.com' });
    fixture.detectChanges();

    const codeInput = page.querySelector<HTMLInputElement>('#code-signature')!;
    codeInput.value = '123456';
    codeInput.dispatchEvent(new InputEvent('input'));
    fixture.detectChanges();

    page.querySelector<HTMLButtonElement>('button.btn')!.click();
    fixture.detectChanges();

    http.expectOne((req) => req.url.includes('/signature') && !req.url.includes('/code'))
      .flush({ title: 'err' }, { status: 410, statusText: 'Gone' });
    fixture.detectChanges();

    expect(page.textContent).toContain('expiré');
    expect(page.querySelector('button.lien-renvoyer')).toBeTruthy();
  });

  it('AC7 : renvoyer le code reinitialise le formulaire', () => {
    genererContrat(fixture, http);
    cocherAcceptation(page, fixture);

    page.querySelector<HTMLButtonElement>('button.btn')!.click();
    http.expectOne((req) => req.url.includes('/signature/code') && !req.url.includes('/renvoyer'))
      .flush({ emailMasque: 'j***@example.com' });
    fixture.detectChanges();

    page.querySelector<HTMLButtonElement>('button.lien-renvoyer')!.click();
    fixture.detectChanges();

    http.expectOne((req) => req.url.includes('/signature/code/renvoyer'))
      .flush({ emailMasque: 'j***@example.com' });
    fixture.detectChanges();

    expect(page.querySelector<HTMLInputElement>('#code-signature')!.value).toBe('');
    expect(page.querySelector<HTMLInputElement>('#code-signature')!.disabled).toBe(false);
  });
});

describe('DevisContrat : reprise de la signature depuis le tableau de bord (US-18, AC2)', () => {
  const REFERENCE = '7c9e6679-7425-40de-944b-e07fc1f90ae7';
  let fixture: ComponentFixture<DevisContrat>;
  let page: HTMLElement;
  let http: HttpTestingController;
  let devis: DevisService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({ reference: REFERENCE }) } } },
      ],
    });
    devis = TestBed.inject(DevisService);
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(DevisContrat);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
  });

  afterEach(() => http.verify());

  it('relit le contrat déjà généré par la référence de son devis, sans le régénérer', () => {
    const requete = http.expectOne(`/api/assurance-iard-api/devis/contrat/${REFERENCE}`);
    expect(requete.request.method).toBe('GET');
    requete.flush(UN_CONTRAT);
    fixture.detectChanges();

    expect(devis.reference()).toBe(REFERENCE);
    expect(page.querySelector('.badge')?.textContent?.trim()).toBe('En attente de signature');
    expect(page.textContent).toContain('Signer en ligne');
  });

  it('affiche le libellé exact du statut, sans la valeur SIGNE', () => {
    http.expectOne(`/api/assurance-iard-api/devis/contrat/${REFERENCE}`).flush({ ...UN_CONTRAT, statut: 'EN_ATTENTE_EFFET' });
    fixture.detectChanges();

    expect(page.querySelector('.badge')?.textContent?.trim()).toBe("En attente d'effet");
    expect(page.textContent).toContain('Votre contrat est signé.');
  });

  it('affiche une erreur si le contrat ne peut pas être relu', () => {
    http.expectOne(`/api/assurance-iard-api/devis/contrat/${REFERENCE}`).flush({}, { status: 500, statusText: 'x' });
    fixture.detectChanges();

    expect(page.querySelector('[role="alert"]')).not.toBeNull();
  });

  it('session expirée : retour à la connexion', () => {
    const router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    http.expectOne(`/api/assurance-iard-api/devis/contrat/${REFERENCE}`).flush({}, { status: 401, statusText: 'x' });

    expect(router.navigate).toHaveBeenCalledWith(['/connexion'], { queryParams: { retour: '/espace-client' } });
  });
});
