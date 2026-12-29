import { DevisService } from '../../core/service/devis.service';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { tarifEstime } from '../../core/model/tarif.exemples';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { codePostalValide, colocatairesValides, surfaceValide } from '../../core/model/devis';
import { DevisLogement } from './devis-logement';

describe('DevisLogement', () => {
  let fixture: ComponentFixture<DevisLogement>;
  let page: HTMLElement;
  let router: Router;

  const bouton = (texte: string): HTMLButtonElement => {
    // Une carte « Vous êtes » est reconnue par son titre (elle contient aussi une phrase d'explication)
    const trouve = Array.from(page.querySelectorAll<HTMLButtonElement>('button')).find(
      (b) => (b.querySelector('.carte-statut__titre') ?? b).textContent?.trim() === texte,
    );
    if (!trouve) throw new Error(`Bouton introuvable : ${texte}`);
    return trouve;
  };

  const cliquer = (texte: string): void => {
    bouton(texte).click();
    fixture.detectChanges();
  };

  const saisir = (selecteur: string, valeur: string): HTMLInputElement => {
    const champ = page.querySelector<HTMLInputElement>(selecteur)!;
    champ.value = valeur;
    champ.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    return champ;
  };

  const selectionner = (selecteur: string, valeur: string): HTMLSelectElement => {
    const champ = page.querySelector<HTMLSelectElement>(selecteur)!;
    champ.value = valeur;
    champ.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    return champ;
  };

  /** Bouton d'un choix segmenté, cherché par son texte dans le groupe (identifié par son id). */
  const reponse = (groupe: string, libelle: string): HTMLButtonElement => {
    const trouve = Array.from(page.querySelectorAll<HTMLButtonElement>(`${groupe} button`)).find(
      (b) => b.textContent?.trim() === libelle,
    );
    if (!trouve) throw new Error(`Réponse introuvable : ${groupe} ${libelle}`);
    return trouve;
  };

  const choisir = (groupe: string, libelle: string): void => {
    reponse(groupe, libelle).click();
    fixture.detectChanges();
  };

  const remplirFormulaire = (): void => {
    cliquer('Locataire');
    cliquer('Bail individuel');
    choisir('#residence', 'Résidence principale');
    choisir('#type-logement', 'Appartement');
    choisir('#nombre-pieces', '3');
    saisir('#surface', '50');
    saisir('#adresse', '12 rue de la Paix');
    saisir('#code-postal', '75001');
    saisir('#ville', 'Paris');
    selectionner('#etage', 'intermediaire');
    choisir('#sinistres', 'Aucun');
    choisir('#resilie-contrat', 'Non');
    choisir('#antecedent-assurance', 'Non, je ne suis pas assuré(e)');
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fixture = TestBed.createComponent(DevisLogement);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
  });

  it('affiche le formulaire de etape 1', () => {
    expect(page.querySelector('h1')?.textContent).toContain('Mon logement et ma situation');
    expect(page.querySelector('[aria-current="step"]')?.textContent).toContain('Mon logement');
    expect(page.querySelector('[role="alert"]')).toBeNull();
  });

  it('reprend les reponses deja donnees au retour de etape 2', () => {
    remplirFormulaire();
    bouton('Continuer vers mes besoins').click();
    TestBed.inject(HttpTestingController).expectOne('/api/assurance-iard-api/devis/tarifs').flush(tarifEstime());

    fixture = TestBed.createComponent(DevisLogement);
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;

    expect(page.querySelector<HTMLInputElement>('#surface')?.value).toBe('50');
    expect(reponse('#resilie-contrat', 'Non').getAttribute('aria-pressed')).toBe('true');
    expect(reponse('#antecedent-assurance', 'Non, je ne suis pas assuré(e)').getAttribute('aria-pressed')).toBe('true');
    expect(reponse('#nombre-pieces', '3').getAttribute('aria-pressed')).toBe('true');
    expect(bouton('Bail individuel').getAttribute('aria-pressed')).toBe('true');

    vi.mocked(router.navigate).mockClear();
    bouton('Continuer vers mes besoins').click();
    TestBed.inject(HttpTestingController).expectOne('/api/assurance-iard-api/devis/tarifs').flush(tarifEstime());
    expect(router.navigate).toHaveBeenCalledWith(['/devis/besoins']);
  });

  it('affiche le rappel sur les fausses declarations (RG5)', () => {
    expect(page.textContent).toContain('L113-8');
    expect(page.textContent).toContain('L113-9');
  });

  describe('AC1 — champs et navigation', () => {
    it('navigue vers /devis/besoins quand le formulaire est complet et valide', () => {
      remplirFormulaire();
      bouton('Continuer vers mes besoins').click();
      fixture.detectChanges();
      TestBed.inject(HttpTestingController).expectOne('/api/assurance-iard-api/devis/tarifs').flush(tarifEstime());
      expect(router.navigate).toHaveBeenCalledWith(['/devis/besoins']);
    });

    it('ne navigue pas si des champs obligatoires sont vides', () => {
      bouton('Continuer vers mes besoins').click();
      fixture.detectChanges();
      expect(router.navigate).not.toHaveBeenCalled();
    });
  });

  describe('AC2 — questions conditionnelles', () => {
    it("affiche l'etage uniquement si appartement selectionne", () => {
      expect(page.querySelector('#etage')).toBeNull();
      choisir('#type-logement', 'Appartement');
      expect(page.querySelector('#etage')).not.toBeNull();
    });

    it("masque l'etage si on bascule vers maison", () => {
      choisir('#type-logement', 'Appartement');
      choisir('#type-logement', 'Maison');
      expect(page.querySelector('#etage')).toBeNull();
    });

    it('affiche les dependances uniquement si maison selectionnee', () => {
      expect(page.textContent).not.toContain('pendances');
      choisir('#type-logement', 'Maison');
      expect(page.textContent).toContain('pendances');
    });

    it('affiche le nombre de colocataires uniquement si colocation', () => {
      expect(page.querySelector('#colocataires')).toBeNull();
      cliquer('Locataire');
      cliquer('Colocation');
      expect(page.querySelector('#colocataires')).not.toBeNull();
    });

    it("affiche l'assureur actuel si assure depuis plus d'un an", () => {
      expect(page.querySelector('#assureur-actuel')).toBeNull();
      choisir('#resilie-contrat', 'Non');
      choisir('#antecedent-assurance', "Oui, depuis plus d'un an");
      expect(page.querySelector('#assureur-actuel')).not.toBeNull();
    });

    it("masque l'assureur actuel si on change l'antecedent", () => {
      choisir('#resilie-contrat', 'Non');
      choisir('#antecedent-assurance', "Oui, depuis plus d'un an");
      choisir('#antecedent-assurance', 'Non, je ne suis pas assuré(e)');
      expect(page.querySelector('#assureur-actuel')).toBeNull();
    });

    it("affiche l'info loi Hamon quand assure depuis plus d'un an (RG3)", () => {
      expect(page.querySelector('.info-hamon')).toBeNull();
      choisir('#resilie-contrat', 'Non');
      choisir('#antecedent-assurance', "Oui, depuis plus d'un an");
      expect(page.querySelector('.info-hamon')).not.toBeNull();
      expect(page.querySelector('.info-hamon')?.textContent).toContain('Hamon');
    });

    it('affiche le champ sinistres dans le formulaire', () => {
      expect(page.querySelector('#sinistres')).not.toBeNull();
    });

    it('permet de choisir les dependances pour une maison', () => {
      choisir('#type-logement', 'Maison');
      selectionner('#dependances', 'piscine');
      expect(page.querySelector<HTMLSelectElement>('#dependances')?.value).toBe('piscine');
    });

    it("enregistre le nom de l'assureur actuel", () => {
      choisir('#resilie-contrat', 'Non');
      choisir('#antecedent-assurance', "Oui, depuis plus d'un an");
      const champ = saisir('#assureur-actuel', 'Maif');
      expect(champ.value).toBe('Maif');
    });
  });

  describe('AC3 — proprietaire non-occupant', () => {
    it('affiche alerte non-occupant quand ce statut est choisi', () => {
      cliquer('Propriétaire, je le loue ou il est vide');
      const alerte = page.querySelector('.alerte--info');
      expect(alerte).not.toBeNull();
      expect(alerte?.textContent).toContain('non-occupant');
    });

    it('masque le reste du formulaire pour un non-occupant', () => {
      cliquer('Propriétaire, je le loue ou il est vide');
      expect(page.querySelector('#adresse')).toBeNull();
      expect(page.querySelector('#surface')).toBeNull();
      expect(page.querySelector('button[type="submit"]')).toBeNull();
    });

    it('propose un bouton Etre rappele pour un non-occupant', () => {
      cliquer('Propriétaire, je le loue ou il est vide');
      expect(bouton('Être rappelé par un conseiller')).not.toBeNull();
    });
  });

  describe('AC4 — resiliation non-paiement', () => {
    beforeEach(() => {
      cliquer('Locataire');
      cliquer('Bail individuel');
      choisir('#residence', 'Résidence principale');
      choisir('#type-logement', 'Appartement');
      choisir('#nombre-pieces', '2');
      saisir('#surface', '40');
      saisir('#adresse', '12 rue Rivoli');
      saisir('#code-postal', '75001');
      saisir('#ville', 'Paris');
      selectionner('#etage', 'rdc');
    });

    it('affiche alerte bloquante si resiliation non-paiement', () => {
      choisir('#resilie-contrat', 'Oui, pour non-paiement');
      expect(page.querySelector('.alerte--bloquant')).not.toBeNull();
    });

    it('remplace le bouton Continuer par Etre rappele', () => {
      choisir('#resilie-contrat', 'Oui, pour non-paiement');
      expect(page.querySelector('button[type="submit"]')).toBeNull();
      expect(bouton('Être rappelé par un conseiller')).not.toBeNull();
    });

    it("ne navigue pas vers l'etape 2 en cas de blocage", () => {
      choisir('#resilie-contrat', 'Oui, pour non-paiement');
      bouton('Être rappelé par un conseiller').click();
      fixture.detectChanges();
      expect(router.navigate).not.toHaveBeenCalledWith(['/devis/besoins']);
    });
  });

  describe('AC5 — validation', () => {
    it('affiche des erreurs sur le premier envoi sans saisie', () => {
      bouton('Continuer vers mes besoins').click();
      fixture.detectChanges();
      const erreurs = Array.from(page.querySelectorAll('[role="alert"]'));
      expect(erreurs.length).toBeGreaterThan(0);
    });

    it('borde de rouge le groupe de reponses manquant et place le curseur sur sa premiere reponse', () => {
      cliquer('Locataire');
      cliquer('Bail individuel');
      bouton('Continuer vers mes besoins').click();
      fixture.detectChanges();
      expect(page.querySelector('#residence')?.classList).toContain('pills-groupe--erreur');
      expect(page.querySelector('#residence')?.getAttribute('aria-describedby')).toBe('erreur-residence');
      expect(document.activeElement).toBe(reponse('#residence', 'Résidence principale'));

      choisir('#residence', 'Résidence secondaire');
      expect(page.querySelector('#residence')?.classList).not.toContain('pills-groupe--erreur');
      expect(reponse('#residence', 'Résidence secondaire').getAttribute('aria-pressed')).toBe('true');
      expect(page.querySelector('#type-logement')?.classList).toContain('pills-groupe--erreur');
    });

    it('presente « Vous etes » en 3 cartes radio avec leur explication', () => {
      const groupe = page.querySelector('[role="radiogroup"]');
      expect(groupe?.getAttribute('aria-label')).toBe('Vous êtes');
      const cartes = page.querySelectorAll<HTMLButtonElement>('[role="radiogroup"] [role="radio"]');
      expect(cartes).toHaveLength(3);
      expect(cartes[0].textContent).toContain('Je loue le logement dans lequel je vis.');
      expect(cartes[1].textContent).toContain("Le logement m'appartient et j'y vis.");
      expect(cartes[2].textContent).toContain("Le logement m'appartient mais je n'y vis pas.");
      expect(cartes[0].getAttribute('aria-checked')).toBe('false');

      cliquer('Locataire');
      expect(bouton('Locataire').getAttribute('aria-checked')).toBe('true');
      expect(bouton('Locataire').classList).toContain('carte-statut--active');
      cliquer('Propriétaire, j\'y habite');
      expect(bouton('Locataire').getAttribute('aria-checked')).toBe('false');
      expect(bouton('Propriétaire, j\'y habite').getAttribute('aria-checked')).toBe('true');
    });

    it('borde les cartes « Vous etes » en cas d’oubli et place le curseur sur la premiere', () => {
      bouton('Continuer vers mes besoins').click();
      fixture.detectChanges();
      expect(page.querySelector('[role="radiogroup"]')?.classList).toContain('cartes-statut--erreur');
      expect(page.textContent).toContain('Indiquez votre situation.');
      expect(document.activeElement).toBe(bouton('Locataire'));
    });

    it('propose les vraies reponses de l’application en boutons segmentes', () => {
      expect(reponse('#nombre-pieces', '5+')).toBeTruthy();
      expect(page.querySelectorAll('#nombre-pieces button')).toHaveLength(5);
      expect(page.querySelectorAll('#resilie-contrat button')).toHaveLength(3);
      expect(page.querySelectorAll('#antecedent-assurance button')).toHaveLength(3);
      expect(page.querySelectorAll('#sinistres button')).toHaveLength(4);
      expect(page.querySelector('#residence select, #sinistres select')).toBeNull();
    });

    it('signale un code postal invalide', () => {
      cliquer('Locataire');
      choisir('#residence', 'Résidence principale');
      choisir('#type-logement', 'Appartement');
      const cp = saisir('#code-postal', '123');
      bouton('Continuer vers mes besoins').click();
      fixture.detectChanges();
      expect(page.querySelector('#erreur-code-postal')?.textContent).toContain('5 chiffres');
      expect(cp.getAttribute('aria-invalid')).toBe('true');
    });

    it('signale une surface invalide', () => {
      cliquer('Locataire');
      choisir('#residence', 'Résidence principale');
      choisir('#type-logement', 'Appartement');
      const s = saisir('#surface', '5');
      bouton('Continuer vers mes besoins').click();
      fixture.detectChanges();
      expect(page.querySelector('#erreur-surface')?.textContent).toContain('9');
      expect(s.getAttribute('aria-invalid')).toBe('true');
    });

    it('signale dependances non renseignees pour une maison', () => {
      cliquer('Locataire');
      cliquer('Bail individuel');
      choisir('#residence', 'Résidence principale');
      choisir('#type-logement', 'Maison');
      choisir('#nombre-pieces', '3');
      saisir('#surface', '50');
      saisir('#adresse', '12 rue de la Paix');
      saisir('#code-postal', '75001');
      saisir('#ville', 'Paris');
      choisir('#sinistres', 'Aucun');
      choisir('#resilie-contrat', 'Non');
      choisir('#antecedent-assurance', 'Non, je ne suis pas assuré(e)');
      bouton('Continuer vers mes besoins').click();
      fixture.detectChanges();
      expect(page.textContent).toContain('pendances');
      expect(router.navigate).not.toHaveBeenCalled();
    });

    it('signale un nombre de colocataires hors plage 2-10 (RG1)', () => {
      cliquer('Locataire');
      cliquer('Colocation');
      const champ = saisir('#colocataires', '1');
      bouton('Continuer vers mes besoins').click();
      fixture.detectChanges();
      expect(page.querySelector('#erreur-colocataires')?.textContent).toContain('2');
      expect(champ.getAttribute('aria-invalid')).toBe('true');
    });

    it('replace le curseur sur assureur actuel si non renseigne (traverse focusPremierChampErreur)', () => {
      cliquer('Locataire');
      cliquer('Bail individuel');
      choisir('#residence', 'Résidence principale');
      choisir('#type-logement', 'Appartement');
      choisir('#nombre-pieces', '3');
      saisir('#surface', '50');
      saisir('#adresse', '12 rue de la Paix');
      saisir('#code-postal', '75001');
      saisir('#ville', 'Paris');
      selectionner('#etage', 'intermediaire');
      choisir('#sinistres', 'Aucun');
      choisir('#resilie-contrat', 'Non');
      choisir('#antecedent-assurance', "Oui, depuis plus d'un an");
      bouton('Continuer vers mes besoins').click();
      fixture.detectChanges();
      expect(page.querySelector('#erreur-assureur')).not.toBeNull();
      expect(document.activeElement).toBe(page.querySelector<HTMLInputElement>('#assureur-actuel'));
    });

    it('signale absence de sinistres si non renseignes', () => {
      cliquer('Locataire');
      choisir('#residence', 'Résidence principale');
      choisir('#type-logement', 'Appartement');
      choisir('#nombre-pieces', '3');
      saisir('#surface', '50');
      saisir('#adresse', '12 rue de la Paix');
      saisir('#code-postal', '75001');
      saisir('#ville', 'Paris');
      selectionner('#etage', 'intermediaire');
      choisir('#resilie-contrat', 'Non');
      choisir('#antecedent-assurance', 'Non, je ne suis pas assuré(e)');
      bouton('Continuer vers mes besoins').click();
      fixture.detectChanges();
      expect(page.querySelector('#erreur-sinistres')).not.toBeNull();
      expect(router.navigate).not.toHaveBeenCalled();
    });
  });

  describe('Encart « Votre tarif » (même bloc que le parcours auto)', () => {
    const texte = (selecteur: string): string => page.querySelector(selecteur)?.textContent?.replace(/\s+/g, ' ').trim() ?? '';

    it('montre le titre, la formule et la phrase d’attente tant qu’aucun tarif n’est calculé', () => {
      expect(texte('.encart-tarif__titre')).toBe('Votre tarif');
      expect(texte('.encart-tarif__formule')).toBe('Formule Essentielle');
      expect(page.querySelector('.encart-tarif__prix')).toBeNull();
      expect(texte('.encart-tarif__attente')).toBe('Votre tarif est calculé dès que le formulaire est complet.');
    });

    const URL = '/api/assurance-iard-api/devis/tarifs';
    const attendre = (ms: number): Promise<void> => new Promise((fin) => setTimeout(fin, ms));
    const recreer = (): void => {
      fixture = TestBed.createComponent(DevisLogement);
      fixture.detectChanges();
      page = fixture.nativeElement as HTMLElement;
    };

    it('affiche « dès » et le prix mensuel quand le tarif est déjà connu (retour depuis l’étape 2)', () => {
      TestBed.inject(DevisService).tarif.set(tarifEstime());
      recreer();
      expect(texte('.encart-tarif__des')).toBe('dès');
      expect(texte('.encart-tarif__prix')).toBe('9,40 € / mois');
      expect(texte('.encart-tarif__aide')).toBe('Estimation mise à jour en temps réel');
      expect(page.querySelector('.encart-tarif__attente')).toBeNull();
    });

    it('calcule le prix pendant la saisie dès que les réponses sont complètes, comme en auto', async () => {
      const http = TestBed.inject(HttpTestingController);
      remplirFormulaire();
      // Pendant le calcul : un tiret à la place du prix
      expect(texte('.encart-tarif__prix-attente')).toBe('—');
      await attendre(350);
      const requete = http.expectOne(URL);
      expect(requete.request.body.logement.nombrePieces).toBe('3');
      requete.flush(tarifEstime());
      fixture.detectChanges();
      expect(texte('.encart-tarif__prix')).toBe('9,40 € / mois');
      // Affichage seul : le tarif du devis et la navigation restent ceux du bouton « Continuer »
      expect(TestBed.inject(DevisService).tarif()).toBeNull();
      expect(router.navigate).not.toHaveBeenCalled();
    });

    it('recalcule une seule fois après une modification et garde le dernier prix si le calcul échoue', async () => {
      const http = TestBed.inject(HttpTestingController);
      remplirFormulaire();
      await attendre(350);
      http.expectOne(URL).flush(tarifEstime());
      choisir('#nombre-pieces', '4');
      saisir('#surface', '60');
      await attendre(350);
      const requete = http.expectOne(URL);
      expect(requete.request.body.logement.surface).toBe('60');
      requete.flush(null, { status: 503, statusText: 'Indisponible' });
      fixture.detectChanges();
      expect(texte('.encart-tarif__prix')).toBe('9,40 € / mois');
    });

    it('ne demande aucun prix tant qu’une réponse manque, ni pour un contrat bloqué', async () => {
      const http = TestBed.inject(HttpTestingController);
      saisir('#surface', '60');
      await attendre(350);
      http.expectNone(URL);
      remplirFormulaire();
      choisir('#resilie-contrat', 'Oui, pour non-paiement');
      await attendre(350);
      http.expectNone(URL);
      expect(page.querySelector('.encart-tarif__attente')).not.toBeNull();
    });

    it('garde la phrase d’attente si le moteur refuse le logement', () => {
      TestBed.inject(DevisService).tarif.set({ idTarif: 'x', tarifable: false, motif: 'Refus' });
      recreer();
      expect(page.querySelector('.encart-tarif__prix')).toBeNull();
      expect(page.querySelector('.encart-tarif__attente')).not.toBeNull();
    });

    it('n’affiche plus compteur, barre, récapitulatif, garanties ni encadré d’aide', () => {
      remplirFormulaire();
      for (const ancien of ['.encadre-tarif', '.recap', '.garanties', '.encadre-aide', '.colonne-tarif']) {
        expect(page.querySelector(ancien)).toBeNull();
      }
    });

    it('affiche le libellé 5+ avec un nom complet pour les lecteurs d’écran', () => {
      expect(reponse('#nombre-pieces', '5+').getAttribute('aria-label')).toBe('5 pièces ou plus');
    });

    it('envoie 5 pour « 5+ » et montre « 5+ » pour un ancien devis de 6 à 10 pièces sans changer sa valeur', () => {
      const devis = TestBed.inject(DevisService);
      choisir('#nombre-pieces', '5+');
      expect(reponse('#nombre-pieces', '5+').getAttribute('aria-pressed')).toBe('true');

      devis.mettreAJour({ nombrePieces: '8' });
      fixture = TestBed.createComponent(DevisLogement);
      fixture.detectChanges();
      page = fixture.nativeElement as HTMLElement;
      expect(reponse('#nombre-pieces', '5+').getAttribute('aria-pressed')).toBe('true');
      expect(reponse('#nombre-pieces', '4').getAttribute('aria-pressed')).toBe('false');
      expect(page.querySelector('#nombre-pieces')?.classList).not.toContain('pills-groupe--erreur');
      expect(devis.logement().nombrePieces).toBe('8');
    });
  });

  describe('AC6 : tarif du moteur à la validation', () => {
    const URL = '/api/assurance-iard-api/devis/tarifs';
    const valider = (): void => {
      remplirFormulaire();
      bouton('Continuer vers mes besoins').click();
      fixture.detectChanges();
    };

    it('n’affiche aucun prix pendant une saisie incomplète', () => {
      saisir('#surface', '60');
      expect(page.querySelector('.encart-tarif__prix')).toBeNull();
      expect(page.querySelector('.encart-tarif__attente')).not.toBeNull();
    });

    it('envoie le logement, garde le tarif et passe aux besoins', () => {
      valider();
      const requete = TestBed.inject(HttpTestingController).expectOne(URL);
      expect(requete.request.body.logement.etage).toBe('intermediaire');
      requete.flush(tarifEstime());
      expect(TestBed.inject(DevisService).tarif()).toEqual(tarifEstime());
      expect(router.navigate).toHaveBeenCalledWith(['/devis/besoins']);
    });

    it('n’envoie pas deux fois pendant le calcul', () => {
      valider();
      bouton('Continuer vers mes besoins').click();
      TestBed.inject(HttpTestingController).expectOne(URL).flush(tarifEstime());
    });

    it('affiche le motif et le conseiller si le moteur refuse', () => {
      valider();
      TestBed.inject(HttpTestingController).expectOne(URL).flush({ idTarif: 'x', tarifable: false, motif: 'Motif de refus' });
      fixture.detectChanges();
      expect(page.textContent).toContain('Motif de refus');
      expect(page.textContent).toContain('Être rappelé par un conseiller');
      expect(router.navigate).not.toHaveBeenCalled();
    });

    it('reste sur l’écran avec un message si le calcul échoue', () => {
      valider();
      TestBed.inject(HttpTestingController).expectOne(URL).flush(null, { status: 503, statusText: 'Indisponible' });
      fixture.detectChanges();
      expect(page.textContent).toContain('n’a pas pu être calculé'.replace('’', "'"));
      expect(router.navigate).not.toHaveBeenCalled();
    });

    it('demande le type de dépendance pour une maison', () => {
      choisir('#type-logement', 'Maison');
      selectionner('#dependances', 'jardin');
      expect(page.querySelector<HTMLSelectElement>('#dependances')?.value).toBe('jardin');
    });
  });
});


describe('surfaceValide', () => {
  it.each([
    ['9', true],
    ['1000', true],
    ['65', true],
    ['8', false],
    ['1001', false],
    ['', false],
    ['abc', false],
    ['65.5', false],
  ])('%s valide -> %s', (s, attendu) => {
    expect(surfaceValide(s)).toBe(attendu);
  });
});

describe('colocatairesValides (RG1)', () => {
  it.each([
    ['2', true],
    ['10', true],
    ['5', true],
    ['1', false],
    ['11', false],
    ['', false],
    ['abc', false],
  ])('%s valide -> %s', (s, attendu) => {
    expect(colocatairesValides(s)).toBe(attendu);
  });
});

describe('codePostalValide (devis)', () => {
  it.each([
    ['75001', true],
    ['1234', false],
    ['123456', false],
    ['', false],
  ])('%s -> %s', (cp, attendu) => {
    expect(codePostalValide(cp)).toBe(attendu);
  });
});
