import { RECO_CONFORT } from '../../core/model/tarif.exemples';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { DevisService } from '../../core/service/devis.service';
import { RenduPdf } from '../../shared/apercu-pdf/rendu-pdf';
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

/** Le projet de contrat (aperçu PDF) est demandé à chaque relecture : ces tests ne s'y intéressent pas. */
const estProjet = (url: string): boolean => url.endsWith('/projet-pdf');
const ignorerProjet = (http: HttpTestingController): void => {
  http.match((req) => estProjet(req.url));
};

describe('DevisContrat', () => {
  let fixture: ComponentFixture<DevisContrat>;
  let page: HTMLElement;
  let devis: DevisService;
  let http: HttpTestingController;
  let ouvrirPdf: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    // pdf.js est remplacé : ces tests vérifient seulement quel PDF la visionneuse reçoit.
    ouvrirPdf = vi.fn(() => new Promise<never>(() => undefined));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: RenduPdf, useValue: { ouvrir: ouvrirPdf } },
      ],
    });
    devis = TestBed.inject(DevisService);
    remplirDevis(devis);
    fixture = TestBed.createComponent(DevisContrat);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    ignorerProjet(http);
    http.verify();
  });

  it('appelle POST /devis/contrat au demarrage', () => {
    const requete = http.expectOne((req) => req.method === 'POST' && req.url.includes('/devis/contrat'));
    expect(requete.request.body.referenceDevis).toBe('7c9e6679-7425-40de-944b-e07fc1f90ae7');
    requete.flush(UN_CONTRAT);
  });

  it('decrit les pieces du logement, « 5 pieces ou plus » a partir de 5', () => {
    genererContrat(fixture, http);
    devis.mettreAJour({ nombrePieces: '1' });
    fixture.detectChanges();
    expect(page.textContent).toContain('1 pièce');
    devis.mettreAJour({ nombrePieces: '3' });
    fixture.detectChanges();
    expect(page.textContent).toContain('3 pièces');
    devis.mettreAJour({ nombrePieces: '8' });
    fixture.detectChanges();
    expect(page.textContent).toContain('5 pièces ou plus');
  });

  it('affiche le numero de contrat apres generation', () => {
    genererContrat(fixture, http);
    expect(page.textContent).toContain('AE-2026-000001');
  });

  it('n’affiche pas d’icône devant le nom de la formule dans les garanties', () => {
    genererContrat(fixture, http);
    fixture.detectChanges();
    expect(page.querySelector('img.picto-formule')).toBeNull();
    expect(page.textContent).toContain('Confort');
  });

  it('affiche le nom du souscripteur en titlecase', () => {
    genererContrat(fixture, http);
    expect(page.textContent).toContain('Dupont');
  });

  it('affiche le bandeau de l’étape 6 avec le titre de relecture et sa phrase', () => {
    genererContrat(fixture, http);

    expect(page.querySelector('iard-devis-entete h1')?.textContent).toContain('Relisez votre contrat');
    expect(page.querySelector('[aria-current="step"]')?.textContent).toContain('Mon contrat');
    expect(page.querySelector('.bandeau__mention')?.textContent).toContain('Vérifiez-le avant de signer.');
    expect(page.querySelectorAll('h1')).toHaveLength(1);
  });

  it('présente le contrat en sections avec pastille, et la colonne de signature avec ses cartes', () => {
    genererContrat(fixture, http);

    expect(page.querySelector('.contrat__type')?.textContent).toBe("Contrat d'assurance habitation");
    expect(Array.from(page.querySelectorAll('.section__titre')).map((t) => t.textContent)).toEqual([
      'Souscripteur',
      'Logement assuré',
      'Garanties',
      'Cotisation et paiement',
      "Date d'effet",
    ]);
    expect(page.querySelectorAll('.section .section__pastille').length).toBeGreaterThanOrEqual(5);
    const titres = Array.from(page.querySelectorAll('.colonne-signature h2')).map((t) => t.textContent);
    expect(titres).toEqual([
      'Signer en ligne',
      'Visualiser mon contrat',
      'Signature électronique',
      "Pas d'engagement définitif",
    ]);
    expect(page.textContent).toContain('Le code à usage unique envoyé par e-mail vaut signature.');
    expect(page.textContent).toContain('Vous disposez de 14 jours après la signature pour renoncer, sans frais.');
  });

  describe('Visualiser mon contrat (projet avant signature, comme l’auto)', () => {
    const PROJET = (req: { url: string }): boolean =>
      req.url.endsWith('/devis/contrat/7c9e6679-7425-40de-944b-e07fc1f90ae7/projet-pdf');

    beforeEach(() => {
      vi.stubGlobal('URL', Object.assign(URL, {
        createObjectURL: vi.fn(() => 'blob:projet-1'),
        revokeObjectURL: vi.fn(),
      }));
    });

    afterEach(() => vi.unstubAllGlobals());

    it('charge le projet de contrat et l’affiche dans la visionneuse ajustée à la largeur', () => {
      genererContrat(fixture, http);
      const carte = page.querySelector('.carte-visualiser-contrat')!;
      expect(carte.textContent).toContain('Chargement de votre contrat…');
      expect(carte.querySelector<HTMLButtonElement>('.bouton-plein-ecran')!.disabled).toBe(true);

      const requete = http.expectOne(PROJET);
      expect(requete.request.responseType).toBe('blob');
      requete.flush(new Blob(['%PDF'], { type: 'application/pdf' }));
      fixture.detectChanges();

      expect(carte.querySelector('iard-apercu-pdf .apercu-pdf__pages')).not.toBeNull();
      expect(ouvrirPdf).toHaveBeenCalledWith('blob:projet-1');
      const bouton = carte.querySelector<HTMLButtonElement>('.bouton-plein-ecran')!;
      expect(bouton.textContent?.trim()).toBe('Lire en plein écran');
      expect(bouton.disabled).toBe(false);
      expect(carte.textContent).not.toContain('Télécharger mon contrat');
    });

    it('« Lire en plein écran » ouvre la modale de la visionneuse', () => {
      genererContrat(fixture, http);
      http.expectOne(PROJET).flush(new Blob(['%PDF']));
      fixture.detectChanges();

      page.querySelector<HTMLButtonElement>('.bouton-plein-ecran')!.click();
      fixture.detectChanges();

      expect(document.querySelector('.apercu-pdf__modale')).not.toBeNull();
      document.querySelectorAll('.apercu-pdf__portail').forEach((el) => el.remove());
      document.body.style.overflow = '';
    });

    it('l’icône de téléchargement enregistre le projet sous un nom clair', () => {
      genererContrat(fixture, http);
      http.expectOne(PROJET).flush(new Blob(['%PDF']));
      fixture.detectChanges();
      const lien = { href: '', download: '', click: vi.fn() };
      vi.spyOn(document, 'createElement').mockReturnValueOnce(lien as unknown as HTMLAnchorElement);

      page.querySelectorAll<HTMLButtonElement>('.apercu-pdf__toolbar-bouton')[1].click();

      expect(lien.href).toBe('blob:projet-1');
      expect(lien.download).toBe('projet-contrat-habitation.pdf');
      expect(lien.click).toHaveBeenCalled();
    });

    it('en cas d’échec, « Réessayer » relance le chargement', () => {
      genererContrat(fixture, http);
      http.expectOne(PROJET).flush(new Blob(), { status: 500, statusText: 'Erreur' });
      fixture.detectChanges();

      const reessayer = page.querySelector<HTMLButtonElement>('.carte-visualiser-contrat .bouton-plein-ecran')!;
      expect(reessayer.textContent?.trim()).toBe('Réessayer');
      reessayer.click();
      fixture.detectChanges();

      http.expectOne(PROJET).flush(new Blob(['%PDF']));
      fixture.detectChanges();
      expect(page.querySelector('.carte-visualiser-contrat .apercu-pdf__pages')).not.toBeNull();
    });

    it('après la signature, le projet est libéré et la visionneuse disparaît', () => {
      genererContrat(fixture, http);
      http.expectOne(PROJET).flush(new Blob(['%PDF']));
      fixture.detectChanges();
      cocherAcceptation(page, fixture);
      page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!.click();
      http.expectOne((req) => req.url.includes('/signature/code')).flush({ emailMasque: 'j***@example.com' });
      fixture.detectChanges();
      const code = page.querySelector<HTMLInputElement>('#code-signature')!;
      code.value = '123456';
      code.dispatchEvent(new InputEvent('input'));
      fixture.detectChanges();
      page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!.click();
      http.expectOne((req) => req.method === 'POST' && req.url.endsWith('/signature')).flush({ ...UN_CONTRAT, statut: 'ACTIF' });
      fixture.detectChanges();
      http.expectOne((req) => req.method === 'GET' && !estProjet(req.url)).flush({ ...UN_CONTRAT, statut: 'ACTIF' });
      fixture.detectChanges();

      expect(page.querySelector('.carte-visualiser-contrat')).toBeNull();
      expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:projet-1');
    });
  });

  it('ouvre et referme le droit de renonciation en accordéon', () => {
    genererContrat(fixture, http);
    const bouton = page.querySelector<HTMLButtonElement>('button.lien-details')!;

    expect(bouton.getAttribute('aria-expanded')).toBe('false');
    expect(page.querySelector('#texte-renonciation')).toBeNull();
    bouton.click();
    fixture.detectChanges();
    expect(bouton.getAttribute('aria-expanded')).toBe('true');
    expect(page.querySelector('#texte-renonciation')?.textContent).toContain('14 jours calendaires');
    bouton.click();
    fixture.detectChanges();
    expect(page.querySelector('#texte-renonciation')).toBeNull();
  });

  it('n’affiche pas le titre de relecture pendant le chargement', () => {
    expect(page.querySelector('iard-devis-entete h1')).toBeNull();
    http.expectOne((req) => req.method === 'POST').flush(UN_CONTRAT);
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
    const bouton = page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!;
    expect(bouton.disabled).toBe(true);
  });

  it('AC1 : le bouton Recevoir le code sactive apres avoir coche la case', () => {
    genererContrat(fixture, http);
    cocherAcceptation(page, fixture);
    const bouton = page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!;
    expect(bouton.disabled).toBe(false);
  });

  it('AC2 : envoie le code et affiche email masque', () => {
    genererContrat(fixture, http);
    cocherAcceptation(page, fixture);

    page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!.click();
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

    page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!.click();
    http.expectOne((req) => req.url.includes('/signature/code') && !req.url.includes('/renvoyer'))
      .flush({ emailMasque: 'j***@example.com' });
    fixture.detectChanges();

    const codeInput = page.querySelector<HTMLInputElement>('#code-signature')!;
    codeInput.value = '123456';
    codeInput.dispatchEvent(new InputEvent('input'));
    fixture.detectChanges();

    page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!.click();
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
    page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!.click();
    http.expectOne((req) => req.url.includes('/signature/code')).flush({ emailMasque: 'j***@example.com' });
    fixture.detectChanges();
    const codeInput = page.querySelector<HTMLInputElement>('#code-signature')!;
    codeInput.value = '123456';
    codeInput.dispatchEvent(new InputEvent('input'));
    fixture.detectChanges();
    page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!.click();
    http.expectOne((req) => req.method === 'POST' && req.url.endsWith('/signature')).flush(reponse);
    fixture.detectChanges();
    const get = http.expectOne((req) => req.method === 'GET' && !estProjet(req.url));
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
    const actions = Array.from(page.querySelectorAll<HTMLElement>('.confirmation__actions a, .confirmation__actions button'));
    expect(actions.map((action) => action.textContent?.trim())).toEqual(['Accéder à mon espace', 'Mon attestation']);
    expect(actions[0].getAttribute('href')).toBe('/espace-client');
    // « Mon attestation » télécharge le PDF de l'attestation (document n° 2).
    expect(actions[1].tagName).toBe('BUTTON');
    expect(actions[1].getAttribute('aria-label')).toBe('Télécharger Attestation d’assurance');
  });

  it('US-17 AC1 : sans attestation encore produite, « Mon attestation » mène à « Mes documents »', () => {
    signer({ ...UN_CONTRAT, statut: 'ACTIF' }, { ...SIGNE, documents: { ...SIGNE.documents, attestation: null } });

    const lien = page.querySelector<HTMLAnchorElement>('.confirmation__actions a.btn-charte-secondaire')!;
    expect(lien.textContent?.trim()).toBe('Mon attestation');
    expect(lien.getAttribute('href')).toBe('/espace-client/documents');
  });

  it('US-17 AC2 : les cinq documents, téléchargeables quand ils existent, « Bientôt disponible » sinon', () => {
    signer({ ...UN_CONTRAT, statut: 'ACTIF' }, SIGNE);

    const items = Array.from(page.querySelectorAll('.encadre__liste li'));
    expect(items.map((item) => item.querySelector('.document__nom')?.textContent?.trim())).toEqual([
      'Contrat signé (conditions particulières)',
      'Attestation d’assurance',
      'Conditions générales',
      'Mandat de prélèvement SEPA',
      'Fiche conseil',
    ]);
    expect(items[2].querySelector('button')?.getAttribute('aria-label')).toBe('Télécharger Conditions générales');
    expect(items[2].querySelector('.document__telecharger')).not.toBeNull();
    expect(items[4].querySelector('button')).toBeNull();
    expect(items[4].querySelector('.document__telecharger')).toBeNull();
    expect(items[4].querySelector('.document__bientot')?.textContent?.trim()).toBe('Bientôt disponible');
    expect(page.textContent).toContain('envoyés par e-mail');
    expect(page.querySelector<HTMLAnchorElement>('.sous-titre-section a')?.getAttribute('href')).toBe(
      '/espace-client/contrats/AE-2026-000001',
    );
  });

  describe('US-17 AC2 : téléchargement des documents de la confirmation', () => {
    let creerUrl: ReturnType<typeof vi.fn>;
    let lien: { href: string; download: string; click: ReturnType<typeof vi.fn> };

    beforeEach(() => {
      creerUrl = vi.fn(() => 'blob:document');
      vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: creerUrl, revokeObjectURL: vi.fn() }));
      lien = { href: '', download: '', click: vi.fn() };
    });

    afterEach(() => vi.unstubAllGlobals());

    const telecharger = (index: number): void => {
      page.querySelectorAll<HTMLButtonElement>('.encadre__liste .document__lien')[index].click();
    };

    it('télécharge le PDF avec un nom de fichier clair', () => {
      signer({ ...UN_CONTRAT, statut: 'ACTIF' }, SIGNE);
      telecharger(2);
      vi.spyOn(document, 'createElement').mockReturnValueOnce(lien as unknown as HTMLAnchorElement);
      const requete = http.expectOne((req) => req.url.endsWith('/documents-contrat/3'));
      expect(requete.request.responseType).toBe('blob');
      requete.flush(new Blob(['%PDF']));

      expect(lien.download).toBe('conditions-generales-habitation.pdf');
      expect(lien.click).toHaveBeenCalled();
    });

    it('« Mon attestation » télécharge l’attestation', () => {
      signer({ ...UN_CONTRAT, statut: 'ACTIF' }, SIGNE);
      page.querySelector<HTMLButtonElement>('.confirmation__actions button')!.click();
      vi.spyOn(document, 'createElement').mockReturnValueOnce(lien as unknown as HTMLAnchorElement);
      http.expectOne((req) => req.url.endsWith('/documents-contrat/2')).flush(new Blob(['%PDF']));

      expect(lien.download).toBe('attestation-AE-2026-000001.pdf');
    });

    it('prévient sous le document s’il est en préparation ou si le téléchargement échoue', () => {
      signer({ ...UN_CONTRAT, statut: 'ACTIF' }, SIGNE);
      telecharger(0);
      http.expectOne((req) => req.url.endsWith('/documents-contrat/1')).flush(null, { status: 409, statusText: 'Conflit' });
      fixture.detectChanges();
      expect(page.querySelector('.document__message')?.textContent).toContain('Document en préparation');

      telecharger(0);
      http.expectOne((req) => req.url.endsWith('/documents-contrat/1')).flush(null, { status: 500, statusText: 'Erreur' });
      fixture.detectChanges();
      expect(page.querySelector('.document__message')?.textContent).toContain("n'a pas pu être téléchargé");
    });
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

  it('confirmation : petite barre « Connecté », sans barre d’étapes, formule dans la phrase', () => {
    signer({ ...UN_CONTRAT, statut: 'ACTIF' }, SIGNE);

    expect(page.querySelector('iard-devis-entete')).toBeNull();
    expect(page.querySelector('header.entete')).not.toBeNull();
    expect(page.querySelectorAll('h1')).toHaveLength(1);
    const phrase = page.querySelector('.confirmation__texte')?.textContent?.replace(/\s+/g, ' ');
    expect(phrase).toContain('Contrat n° AE-2026-000001, formule Confort, qui prend effet le 01/12/2026 à 0 h.');
  });

  it('confirmation : frise « Et maintenant ? » avec les dates du contrat', () => {
    signer({ ...UN_CONTRAT, statut: 'ACTIF' }, SIGNE);

    const etapes = Array.from(page.querySelectorAll('.frise__etape')).map((e) =>
      [e.querySelector('.frise__date'), e.querySelector('.frise__texte')].map((p) => p?.textContent?.replace(/\s+/g, ' ').trim()),
    );
    expect(etapes).toEqual([
      ['Aujourd’hui', 'Contrat signé, documents envoyés.'],
      ['01/12/2026', 'Votre contrat prend effet à 0 h.'],
      ['19/11/2026', 'Fin du délai de renonciation.'],
      ['10 décembre 2026', 'Premier prélèvement de 18,50 €.'],
    ]);
  });

  it('confirmation : l’ancien contrat apparaît dans la frise seulement avec la loi Hamon', () => {
    signer({ ...UN_CONTRAT, statut: 'ACTIF' }, { ...SIGNE, resiliationHamon: true });

    const derniere = Array.from(page.querySelectorAll('.frise__etape')).at(-1);
    expect(derniere?.textContent).toContain('Votre ancien contrat');
  });

  it('confirmation : « Dans votre espace » liste les fonctions disponibles', () => {
    signer({ ...UN_CONTRAT, statut: 'ACTIF' }, SIGNE);

    expect(page.querySelector('#titre-espace')?.textContent).toBe('Dans votre espace');
    expect(Array.from(page.querySelectorAll('.espace li')).map((li) => li.textContent?.trim())).toEqual([
      'Votre attestation à tout moment',
      'Déclaration et suivi des sinistres',
      'Tous vos documents',
    ]);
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

    page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!.click();
    http.expectOne((req) => req.url.includes('/signature/code') && !req.url.includes('/renvoyer'))
      .flush({ emailMasque: 'j***@example.com' });
    fixture.detectChanges();

    const codeInput = page.querySelector<HTMLInputElement>('#code-signature')!;
    codeInput.value = '999999';
    codeInput.dispatchEvent(new InputEvent('input'));
    fixture.detectChanges();

    page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!.click();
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

    page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!.click();
    http.expectOne((req) => req.url.includes('/signature/code') && !req.url.includes('/renvoyer'))
      .flush({ emailMasque: 'j***@example.com' });
    fixture.detectChanges();

    const codeInput = page.querySelector<HTMLInputElement>('#code-signature')!;
    codeInput.value = '999999';
    codeInput.dispatchEvent(new InputEvent('input'));
    fixture.detectChanges();

    page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!.click();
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

    page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!.click();
    http.expectOne((req) => req.url.includes('/signature/code') && !req.url.includes('/renvoyer'))
      .flush({ emailMasque: 'j***@example.com' });
    fixture.detectChanges();

    const codeInput = page.querySelector<HTMLInputElement>('#code-signature')!;
    codeInput.value = '123456';
    codeInput.dispatchEvent(new InputEvent('input'));
    fixture.detectChanges();

    page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!.click();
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

    page.querySelector<HTMLButtonElement>('button.btn-charte-primaire')!.click();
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

  afterEach(() => {
    ignorerProjet(http);
    http.verify();
  });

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
