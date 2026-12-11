import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CONTRAT_AUTO, CONTRAT_HABITATION } from '../../core/model/contrat.exemples';
import { ConnexionService } from '../../core/service/connexion.service';
import { MesDocuments } from './mes-documents';

describe('MesDocuments (US-04, AC1)', () => {
  let fixture: ComponentFixture<MesDocuments>;
  let page: HTMLElement;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(MesDocuments);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
  });

  afterEach(() => http.verify());

  const repondre = (corps: object, status = 200, aFournir: object[] = []): void => {
    http.expectOne('/api/assurance-iard-api/documents').flush(corps, { status, statusText: 'x' });
    // Correctif US-17 : la page demande aussi les pièces à fournir.
    http.expectOne('/api/assurance-iard-api/documents/a-fournir').flush(aFournir);
    fixture.detectChanges();
  };

  it('US-18 : n’a plus son propre en-tête (le cadre commun est apporté par la route)', () => {
    repondre([]);
    expect(page.querySelector('header')).toBeNull();
    expect(page.querySelector('main')).toBeNull();
    expect(Array.from(page.querySelectorAll('a')).map((a) => a.textContent?.trim())).not.toContain('Mon espace');
  });

  const doc = (id: number, referenceDevis: string, categorie: string, nomFichier: string) => ({
    id,
    referenceDevis,
    categorie,
    typeDocument: 'x',
    nomFichier,
    typeFichier: 'pdf',
    taille: 3,
  });
  const REF_A = '7c9e6679-7425-40de-944b-e07fc1f90ae7';
  const REF_B = 'a1b2c3d4-0000-4000-8000-000000000001';

  it('liste mes documents, une ligne compacte par document avec un lien « Ouvrir »', () => {
    expect(page.textContent).toContain('Chargement de vos documents');
    repondre([doc(5, REF_A, 'identite', 'Sans titre.png')]);

    const ligne = page.querySelector('.document')!;
    expect(ligne.querySelector('.document__type')?.textContent).toBe("Pièce d'identité");
    expect(ligne.querySelector('.document__fichier')?.textContent).toBe('Sans titre.png');
    expect(ligne.querySelector('svg')?.getAttribute('aria-hidden')).toBe('true');
    const ouvrir = ligne.querySelector('a')!;
    expect(ouvrir.textContent?.trim()).toBe('Ouvrir');
    expect(ouvrir.getAttribute('href')).toBe('/espace-client/documents/5');
    expect(ouvrir.getAttribute('aria-label')).toBe("Ouvrir : Pièce d'identité, Sans titre.png");
    // Simple lien, plus de gros bouton ni de carte par document.
    expect(ouvrir.classList).not.toContain('btn');
    expect(page.querySelectorAll('.devis-ligne')).toHaveLength(0);
    expect(page.querySelectorAll('.documents')).toHaveLength(1);
  });

  describe('regroupement par souscription, titré par le contrat obtenu', () => {
    const afficherAvecContrats = (contrats: object[] | null): void => {
      TestBed.inject(ConnexionService).droitsClient.set(['CONTRATS:CONSULTER', 'DOCUMENTS:CONSULTER']);
      fixture = TestBed.createComponent(MesDocuments);
      fixture.detectChanges();
      page = fixture.nativeElement as HTMLElement;
      http.expectOne('/api/assurance-iard-api/documents').flush([
        doc(1, REF_A, 'identite', 'cni.pdf'),
        doc(2, REF_B, 'domicile', 'facture-edf.pdf'),
        doc(3, REF_A, 'domicile', 'quittance.pdf'),
      ]);
      http.expectOne('/api/assurance-iard-api/documents/a-fournir').flush([]);
      const requete = http.expectOne('/api/assurance-iard-api/contrats');
      if (contrats === null) {
        requete.flush({}, { status: 500, statusText: 'x' });
      } else {
        requete.flush(contrats);
      }
      fixture.detectChanges();
    };
    const titres = (): (string | undefined)[] =>
      Array.from(page.querySelectorAll('.documents__groupe h2')).map((t) => t.textContent?.trim());

    beforeEach(() => {
      // Le composant créé par le beforeEach général a demandé ses documents : on y répond pour repartir de zéro.
      repondre([]);
    });

    it('sans bien assuré connu, le titre reste « Contrat <numéro> »', () => {
      afficherAvecContrats([{ ...CONTRAT_HABITATION, referenceDevis: REF_A, numero: 'AE-RECETTE-1', bienAssure: null }]);

      expect(titres()[0]).toBe('Contrat AE-RECETTE-1');
    });

    it('« <bien assuré> · Contrat <numéro> » si la souscription a donné un contrat, sinon « Souscription en cours »', () => {
      afficherAvecContrats([{ ...CONTRAT_HABITATION, referenceDevis: REF_A, numero: 'AE-RECETTE-1' }, CONTRAT_AUTO]);

      expect(titres()).toEqual(['12 rue des Lilas, 94000 Créteil · Contrat AE-RECETTE-1', 'Souscription en cours']);
      const groupes = Array.from(page.querySelectorAll('.documents__groupe'));
      expect(Array.from(groupes[0].querySelectorAll('.document__fichier')).map((f) => f.textContent)).toEqual([
        'cni.pdf',
        'quittance.pdf',
      ]);
      expect(groupes[1].querySelector('.document__type')?.textContent).toBe('Justificatif de domicile');
    });

    it('aucune référence technique n’est affichée au client', () => {
      afficherAvecContrats([]);
      expect(page.textContent).not.toContain(REF_A.slice(0, 8));
      expect(page.textContent?.toUpperCase()).not.toContain('RÉF.');
    });

    it('US-23 : les avenants acceptés de mes contrats apparaissent et se téléchargent', () => {
      afficherAvecContrats([
        {
          ...CONTRAT_AUTO,
          numero: 'AE-RECETTE-A03',
          avenants: [
            {
              numero: 'AV-2026-000009',
              rang: 1,
              statut: 'ACCEPTE',
              dateEffet: '2026-11-27',
              ancienneCotisationMensuelle: 47.5,
              nouvelleCotisationMensuelle: 48.5,
              ajouts: [],
              retraits: [],
              accepteLe: '2026-11-26T14:05:00Z',
              documentId: 70,
            },
          ],
        },
      ]);

      expect(titres()).toContain('Avenants de mes contrats');
      const ligne = Array.from(page.querySelectorAll('.document')).find((d) => d.textContent?.includes('AV-2026-000009'))!;
      expect(ligne.textContent?.replace(/\s+/g, ' ')).toContain('Contrat AE-RECETTE-A03 · effet le 27/11/2026');

      ligne.querySelector<HTMLButtonElement>('button')!.click();
      http.expectOne('/api/assurance-iard-api/documents-contrat/70').flush(new Blob(), { status: 500, statusText: 'x' });
      fixture.detectChanges();
      expect(ligne.textContent).toContain("Le document n'a pas pu être téléchargé");
    });

    it('si les contrats n’ont pas pu être lus, les documents restent affichés', () => {
      afficherAvecContrats(null);
      expect(titres()).toEqual(['Souscription en cours', 'Souscription en cours']);
      expect(page.querySelectorAll('.document')).toHaveLength(3);
    });
  });

  it('sans le droit de consulter les contrats, ne les demande pas (pas de refus d’accès)', () => {
    repondre([doc(1, REF_A, 'identite', 'cni.pdf')]);
    http.expectNone('/api/assurance-iard-api/contrats');
    expect(page.querySelector('.documents__groupe h2')?.textContent?.trim()).toBe('Souscription en cours');
  });

  describe('IA-241 : justificatif perdu', () => {
    const perdu = { ...doc(7, REF_A, 'domicile', 'quittance.pdf'), statut: 'FICHIER_PERDU' };
    const ligne = (): HTMLElement => page.querySelector('.document')!;
    const choisir = (nom: string): void => {
      const choix = ligne().querySelector<HTMLInputElement>('input[type="file"]')!;
      Object.defineProperty(choix, 'files', { value: [new File(['%PDF-1'], nom)], configurable: true });
      choix.dispatchEvent(new Event('change'));
      fixture.detectChanges();
    };

    beforeEach(() => repondre([perdu]));

    it('affiche le message au client et « Déposer à nouveau » à la place de « Ouvrir »', () => {
      expect(ligne().querySelector('[role="status"]')?.textContent).toBe(
        "Ce document n'est plus disponible. Merci de le déposer à nouveau.",
      );
      expect(ligne().querySelector('a')).toBeNull();
      expect(ligne().querySelector('label')?.textContent?.trim()).toBe('Déposer à nouveau');
      const choix = ligne().querySelector<HTMLInputElement>('input[type="file"]')!;
      expect(choix.accept).toBe('.pdf,.jpg,.jpeg,.png');
      expect(choix.getAttribute('aria-label')).toBe('Déposer à nouveau : Justificatif de domicile');
      expect(page.querySelector('[role="alert"]')).toBeNull();
    });

    it('dépose le fichier choisi puis la ligne redevient un document à ouvrir', () => {
      choisir('nouvelle-quittance.pdf');
      expect(ligne().querySelector('label')?.textContent?.trim()).toBe('Envoi…');

      const requete = http.expectOne('/api/assurance-iard-api/documents/7/fichier');
      expect(requete.request.method).toBe('POST');
      requete.flush({ ...perdu, nomFichier: 'nouvelle-quittance.pdf', statut: 'DISPONIBLE' });
      fixture.detectChanges();

      expect(ligne().querySelector('.document__fichier')?.textContent).toBe('nouvelle-quittance.pdf');
      expect(ligne().querySelector('[role="status"]')).toBeNull();
      expect(ligne().querySelector('a')?.getAttribute('href')).toBe('/espace-client/documents/7');
    });

    it('un fichier refusé affiche le message du serveur et la pièce reste à fournir', () => {
      choisir('virus.exe');
      http
        .expectOne('/api/assurance-iard-api/documents/7/fichier')
        .flush({ detail: "Ce format n'est pas accepté." }, { status: 422, statusText: 'x' });
      fixture.detectChanges();

      expect(ligne().querySelector('[role="alert"]')?.textContent).toBe("Ce format n'est pas accepté.");
      expect(ligne().querySelector('label')?.textContent?.trim()).toBe('Déposer à nouveau');
    });

    it('sans fichier choisi, rien n’est envoyé', () => {
      const choix = ligne().querySelector<HTMLInputElement>('input[type="file"]')!;
      choix.dispatchEvent(new Event('change'));
      http.expectNone('/api/assurance-iard-api/documents/7/fichier');
    });
  });

  describe('Correctif US-17 : pièce attendue jamais déposée', () => {
    const piece = { referenceDevis: REF_A, numeroContrat: 'AE-RECETTE-US17-J3', categorie: 'domicile' };
    const ligneAFournir = (): HTMLElement => page.querySelector('.document--a-fournir')!;
    const choisir = (nom: string): void => {
      const choix = ligneAFournir().querySelector<HTMLInputElement>('input[type="file"]')!;
      Object.defineProperty(choix, 'files', { value: [new File(['%PDF-1'], nom)], configurable: true });
      choix.dispatchEvent(new Event('change'));
      fixture.detectChanges();
    };
    const URL_DEPOT = `/api/assurance-iard-api/documents/a-fournir/${REF_A}/domicile`;

    beforeEach(() => repondre([doc(1, REF_A, 'identite', 'cni.pdf')], 200, [piece]));

    it('affiche « Document à fournir » et un bouton « Déposer » dans le groupe du contrat', () => {
      const groupes = Array.from(page.querySelectorAll('.documents__groupe'));
      expect(groupes).toHaveLength(1);
      expect(ligneAFournir().querySelector('.document__type')?.textContent).toBe('Justificatif de domicile');
      expect(ligneAFournir().querySelector('[role="status"]')?.textContent).toBe('Document à fournir');
      expect(ligneAFournir().querySelector('label')?.textContent?.trim()).toBe('Déposer');
      expect(ligneAFournir().querySelector('a')).toBeNull();
      const choix = ligneAFournir().querySelector<HTMLInputElement>('input[type="file"]')!;
      expect(choix.accept).toBe('.pdf,.jpg,.jpeg,.png');
      expect(choix.getAttribute('aria-label')).toBe('Déposer : Justificatif de domicile');
    });

    it('dépose le fichier : la ligne passe à « Ouvrir »', () => {
      choisir('facture.pdf');
      expect(ligneAFournir().querySelector('label')?.textContent?.trim()).toBe('Envoi…');

      const requete = http.expectOne(URL_DEPOT);
      expect(requete.request.method).toBe('POST');
      expect((requete.request.body as FormData).get('fichier')).toBeInstanceOf(File);
      requete.flush({ ...doc(12, REF_A, 'domicile', 'facture.pdf'), statut: 'DISPONIBLE' });
      fixture.detectChanges();

      expect(page.querySelector('.document--a-fournir')).toBeNull();
      const lignes = Array.from(page.querySelectorAll('.document'));
      const deposee = lignes.find((l) => l.querySelector('.document__fichier')?.textContent === 'facture.pdf')!;
      expect(deposee.querySelector('a')?.textContent?.trim()).toBe('Ouvrir');
      expect(deposee.querySelector('a')?.getAttribute('href')).toBe('/espace-client/documents/12');
    });

    it('un fichier refusé affiche le message du serveur et la pièce reste à fournir', () => {
      choisir('note.txt');
      http
        .expectOne(URL_DEPOT)
        .flush({ detail: "Ce format n'est pas accepté. Déposez un fichier PDF, JPG ou PNG de 5 Mo maximum." }, {
          status: 422,
          statusText: 'x',
        });
      fixture.detectChanges();

      expect(ligneAFournir().querySelector('[role="alert"]')?.textContent).toContain('PDF, JPG ou PNG de 5 Mo maximum');
      expect(ligneAFournir().querySelector('label')?.textContent?.trim()).toBe('Déposer');
    });

    it('une erreur sans message affiche le message général', () => {
      choisir('facture.pdf');
      http.expectOne(URL_DEPOT).flush({}, { status: 500, statusText: 'x' });
      fixture.detectChanges();

      expect(ligneAFournir().querySelector('[role="alert"]')?.textContent).toBe(
        "Votre document n'a pas pu être déposé. Réessayez dans quelques instants.",
      );
    });

    it('sans fichier choisi, rien n’est envoyé', () => {
      ligneAFournir().querySelector<HTMLInputElement>('input[type="file"]')!.dispatchEvent(new Event('change'));
      http.expectNone(URL_DEPOT);
    });
  });

  it('Correctif US-17 : une pièce à fournir sans aucun document déposé, titrée par son contrat', () => {
    repondre([], 200, [{ referenceDevis: REF_B, numeroContrat: 'AE-RECETTE-US17-J20', categorie: 'domicile' }]);

    expect(page.textContent).not.toContain("Vous n'avez pas encore déposé de document.");
    expect(page.querySelector('.documents__groupe h2')?.textContent?.trim()).toBe('Contrat AE-RECETTE-US17-J20');
    expect(page.querySelector('.document--a-fournir')).not.toBeNull();
  });

  it('Correctif US-17 : si la liste des documents ne se charge pas, aucune pièce à fournir n’est affichée', () => {
    repondre({}, 500, [{ referenceDevis: REF_B, numeroContrat: 'AE-1', categorie: 'domicile' }]);
    expect(page.querySelector('.document--a-fournir')).toBeNull();
  });

  it("dit quand il n'y a aucun document", () => {
    repondre([]);
    expect(page.textContent).toContain("Vous n'avez pas encore déposé de document.");
  });

  it('affiche un message clair si le chargement échoue', () => {
    repondre({}, 500);
    expect(page.querySelector('[role="alert"]')).not.toBeNull();
  });

  describe('US-69 : justificatifs auto', () => {
    const NUM = 'AUTO-IT-2026-00042';
    const docAuto = (id: number, categorie: string, nomFichier: string) => ({
      id,
      referenceDevis: null,
      numeroContrat: NUM,
      categorie,
      typeDocument: 'espace-client',
      nomFichier,
      typeFichier: 'pdf',
      taille: 1000,
      statut: 'DISPONIBLE',
    });
    const pieceAuto = (categorie: string) => ({ referenceDevis: null, numeroContrat: NUM, categorie });
    const ligneAFournir = (): HTMLElement => page.querySelector('.document--a-fournir')!;
    const URL_DEPOT_AUTO = `/api/assurance-iard-api/documents/auto/${NUM}/permis`;

    it('AC1 : affiche les pièces attendues non déposées dans le groupe du contrat auto', () => {
      repondre([], 200, [pieceAuto('permis'), pieceAuto('carte_grise')]);

      const groupes = Array.from(page.querySelectorAll('.documents__groupe'));
      expect(groupes).toHaveLength(1);
      expect(groupes[0].querySelector('h2')?.textContent?.trim()).toBe(`Contrat ${NUM}`);
      const aFournir = Array.from(groupes[0].querySelectorAll('.document--a-fournir'));
      expect(aFournir).toHaveLength(2);
      expect(aFournir[0].querySelector('.document__type')?.textContent).toBe('Permis de conduire du conducteur principal');
      expect(aFournir[0].querySelector('[role="status"]')?.textContent).toBe('Document à fournir');
      expect(aFournir[0].querySelector('label')?.textContent?.trim()).toBe('Déposer');
    });

    it('AC2 : une pièce déposée (DISPONIBLE) affiche « Ouvrir » dans le même groupe', () => {
      repondre([docAuto(10, 'carte_grise', 'carte-grise.pdf')], 200, [pieceAuto('permis')]);

      const groupes = Array.from(page.querySelectorAll('.documents__groupe'));
      expect(groupes).toHaveLength(1);
      expect(groupes[0].querySelector('h2')?.textContent?.trim()).toBe(`Contrat ${NUM}`);
      const ouvrir = groupes[0].querySelector('.document:not(.document--a-fournir) a');
      expect(ouvrir?.textContent?.trim()).toBe('Ouvrir');
      expect(ouvrir?.getAttribute('href')).toBe('/espace-client/documents/10');
      expect(groupes[0].querySelector('.document--a-fournir')).not.toBeNull();
    });

    it('AC1 : « Déposer » appelle POST /documents/auto/{numero}/{categorie}', () => {
      repondre([], 200, [pieceAuto('permis')]);

      const choix = ligneAFournir().querySelector<HTMLInputElement>('input[type="file"]')!;
      Object.defineProperty(choix, 'files', { value: [new File(['%PDF-1'], 'permis.pdf')], configurable: true });
      choix.dispatchEvent(new Event('change'));
      fixture.detectChanges();

      const requete = http.expectOne(URL_DEPOT_AUTO);
      expect(requete.request.method).toBe('POST');
      requete.flush(docAuto(21, 'permis', 'permis.pdf'));
      fixture.detectChanges();

      expect(page.querySelector('.document--a-fournir')).toBeNull();
      expect(page.querySelector('.document a')?.getAttribute('href')).toBe('/espace-client/documents/21');
    });

    it('AC3 : un fichier refusé affiche le message du serveur', () => {
      repondre([], 200, [pieceAuto('permis')]);

      const choix = ligneAFournir().querySelector<HTMLInputElement>('input[type="file"]')!;
      Object.defineProperty(choix, 'files', { value: [new File(['texte'], 'virus.txt')], configurable: true });
      choix.dispatchEvent(new Event('change'));
      fixture.detectChanges();

      http.expectOne(URL_DEPOT_AUTO).flush(
        { detail: 'Ce format n\'est pas accepté. Déposez un fichier PDF, JPG ou PNG de 5 Mo maximum.' },
        { status: 422, statusText: 'x' },
      );
      fixture.detectChanges();

      expect(ligneAFournir().querySelector('[role="alert"]')?.textContent).toContain('PDF, JPG ou PNG de 5 Mo maximum');
      expect(ligneAFournir().querySelector('label')?.textContent?.trim()).toBe('Déposer');
    });

    it('AC3 : un fichier trop grand affiche le message du serveur', () => {
      repondre([], 200, [pieceAuto('permis')]);

      const choix = ligneAFournir().querySelector<HTMLInputElement>('input[type="file"]')!;
      Object.defineProperty(choix, 'files', { value: [new File(['%PDF-1'], 'gros.pdf')], configurable: true });
      choix.dispatchEvent(new Event('change'));
      fixture.detectChanges();

      http.expectOne(URL_DEPOT_AUTO).flush(
        { detail: 'Ce fichier dépasse 5 Mo.' },
        { status: 422, statusText: 'x' },
      );
      fixture.detectChanges();

      expect(ligneAFournir().querySelector('[role="alert"]')?.textContent).toBe('Ce fichier dépasse 5 Mo.');
    });
  });

  describe('refonte : recherche', () => {
    const saisir = (valeur: string): void => {
      const champ = page.querySelector<HTMLInputElement>('.recherche__champ')!;
      champ.value = valeur;
      champ.dispatchEvent(new Event('input'));
      fixture.detectChanges();
    };

    it('filtre par type de document ou nom de fichier, sans accent ni majuscule', () => {
      repondre([doc(1, REF_A, 'identite', 'passeport.png'), doc(2, REF_A, 'domicile', 'facture-edf.pdf')]);
      expect(page.querySelectorAll('.document')).toHaveLength(2);
      saisir('IDENTITE');
      expect(page.querySelectorAll('.document')).toHaveLength(1);
      saisir('edf');
      expect(page.querySelectorAll('.document')).toHaveLength(1);
      expect(page.querySelector('.document__fichier')?.textContent).toBe('facture-edf.pdf');
    });

    it('affiche un message quand rien ne correspond', () => {
      repondre([doc(1, REF_A, 'identite', 'passeport.png')]);
      saisir('zzz');
      expect(page.textContent).toContain('Aucun document ne correspond');
      expect(page.querySelectorAll('.document')).toHaveLength(0);
    });

    it('garde les actions existantes : « Ouvrir » avec une cible d’au moins 44 px prévue par la classe', () => {
      repondre([doc(1, REF_A, 'identite', 'passeport.png')]);
      expect(page.querySelector('a.document__ouvrir')?.textContent?.trim()).toBe('Ouvrir');
    });
  });


  it('refonte : une pièce à fournir porte une pastille « À fournir » à côté de « Déposer », sur fond blanc', () => {
    repondre([], 200, [{ categorie: 'identite', referenceDevis: REF_A, numeroContrat: 'AE-1' }]);
    const ligne = page.querySelector('.document--a-fournir')!;
    expect(ligne.querySelector('.document__pastille')?.textContent?.trim()).toBe('À fournir');
    expect(ligne.querySelector('.document__deposer')?.textContent).toContain('Déposer');
    const html = ligne.querySelector('.document__pastille')!;
    expect(html.nextElementSibling?.classList.contains('document__deposer')).toBe(true);
  });

});
