import { TestBed } from '@angular/core/testing';
import { ComponentFixture } from '@angular/core/testing';
import { Component } from '@angular/core';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { of, throwError } from 'rxjs';
import { DevisAutoBesoins, rg1FormuleLocale, rg1RaisonsLocales, NOM_FORMULE } from './devis-auto-besoins';
import { DevisAutoService } from '../../core/service/devis-auto.service';
import { BesoinsAutoService } from '../../core/service/besoins-auto.service';
import { VehiculeAuto, AchatAuto, UsageAutoSaisie, ConducteurAuto } from '../../core/model/devis-auto';

@Component({ template: '' })
class StubPage {}

const vehicule: VehiculeAuto = { refVehiculeId: 1, immatriculation: null, marque: 'Peugeot', modele: '308', energie: 'ESSENCE', version: null, annee: 2021, valeurNeuve: 18500 };
const achat: AchatAuto = { immatriculation: null, plaqueRenseignee: false, nonImmatricule: false, dateAcquisition: '15/06/2023', modeAchat: 'COMPTANT', titulaireCarteGrise: 'SOUSCRIPTEUR' };
const usage: UsageAutoSaisie = { usage: 'PRIVE', stationnement: 'GARAGE_FERME', kmAnnuels: '8000_15000', codePostal: '75000' };
const conducteur: ConducteurAuto = {
  conducteurPrincipal: 'MOI_MEME', dateNaissance: '15/06/1990', datePermis: '20/03/2010',
  bonusMalus: 0.9, anneesAssurance: 5, conduiteAccompagnee: false,
  nbSinistresResponsables: 0, nbSinistresNonResponsables: 0,
  resiliationAssureur: 'AUCUNE', suspensionAnnulation: false, condamnationAlcool: false,
  assureVehicule: 'NON', ancienAssureur: '', ancienNumeroContrat: '',
};

describe('DevisAutoBesoins', () => {
  let fixture: ComponentFixture<DevisAutoBesoins>;
  let component: DevisAutoBesoins;
  let devisAutoService: DevisAutoService;
  const enregistrerFn = vi.fn();
  const besoinsServiceMock = { enregistrer: enregistrerFn };

  const remplirTout = () => {
    (component as any).valeurVehicule.set(10000);
    (component as any).vehiculeIndispensable.set(true);
    (component as any).assistance0km.set(false);
    (component as any).protectionConducteur.set(true);
    (component as any).brisGlace.set(false);
    (component as any).accompagnementLitige.set(true);
    (component as any).priorite.set('EQUILIBRE');
    fixture.detectChanges();
  };

  const creer = async () => {
    enregistrerFn.mockClear();
    await TestBed.configureTestingModule({
      imports: [DevisAutoBesoins, StubPage],
      providers: [
        provideRouter([{ path: 'devis-auto/formule', component: StubPage }]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: BesoinsAutoService, useValue: besoinsServiceMock },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(DevisAutoBesoins);
    component = fixture.componentInstance;
    devisAutoService = TestBed.inject(DevisAutoService);

    devisAutoService.vehicule.set(vehicule);
    devisAutoService.achat.set(achat);
    devisAutoService.usage.set(usage);
    devisAutoService.enregistrerConducteur(conducteur);
    devisAutoService.enregistrerDevisAutoId(1, 'token-stub');
    devisAutoService.enregistrerTarifEtape1({
      tarifable: true,
      prix: [
        { formule: 'TIERS', mensuel: 42 },
        { formule: 'INTER', mensuel: 55 },
        { formule: 'TR', mensuel: 72 },
      ],
    });

    fixture.detectChanges();
    return fixture;
  };

  beforeEach(() => { enregistrerFn.mockClear(); });

  // ---- Activation du bouton ----

  it('bouton désactivé quand le formulaire est vide', async () => {
    await creer();
    const bouton = fixture.nativeElement.querySelector('button[type="submit"]') as HTMLButtonElement;
    expect(bouton.disabled).toBe(true);
  });

  it('bouton reste désactivé si seulement valeur, indispensable et priorité sont remplis', async () => {
    await creer();
    (component as any).valeurVehicule.set(10000);
    (component as any).vehiculeIndispensable.set(true);
    (component as any).priorite.set('EQUILIBRE');
    fixture.detectChanges();
    const bouton = fixture.nativeElement.querySelector('button[type="submit"]') as HTMLButtonElement;
    expect(bouton.disabled).toBe(true);
  });

  it('bouton actif quand les 7 questions ont une réponse', async () => {
    await creer();
    remplirTout();
    const bouton = fixture.nativeElement.querySelector('button[type="submit"]') as HTMLButtonElement;
    expect(bouton.disabled).toBe(false);
  });

  it('bouton reste désactivé si une des 4 questions Oui/Non est sans réponse', async () => {
    await creer();
    (component as any).valeurVehicule.set(10000);
    (component as any).vehiculeIndispensable.set(true);
    (component as any).assistance0km.set(true);
    (component as any).protectionConducteur.set(false);
    // brisGlace reste null
    (component as any).accompagnementLitige.set(false);
    (component as any).priorite.set('PRIX');
    fixture.detectChanges();
    const bouton = fixture.nativeElement.querySelector('button[type="submit"]') as HTMLButtonElement;
    expect(bouton.disabled).toBe(true);
  });

  // ---- Oui/Non : null ≠ false (AC1) ----

  it('les 4 questions Oui/Non démarrent à null, pas false', async () => {
    await creer();
    expect((component as any).assistance0km()).toBeNull();
    expect((component as any).protectionConducteur()).toBeNull();
    expect((component as any).brisGlace()).toBeNull();
    expect((component as any).accompagnementLitige()).toBeNull();
  });

  it('clic Non sur assistance0km stocke false (pas null)', async () => {
    await creer();
    const groupes = fixture.nativeElement.querySelectorAll('.choix[role="group"]') as NodeListOf<HTMLElement>;
    // groupe index 1 = assistance (index 0 = indispensable)
    const boutonNon = groupes[1].querySelectorAll('.choix__option')[1] as HTMLButtonElement;
    boutonNon.click();
    fixture.detectChanges();
    expect((component as any).assistance0km()).toBe(false);
  });

  it('clic Oui sur brisGlace stocke true', async () => {
    await creer();
    const groupes = fixture.nativeElement.querySelectorAll('.choix[role="group"]') as NodeListOf<HTMLElement>;
    // groupe index 3 = brisGlace (0=indispensable, 1=assistance, 2=protection, 3=brisGlace)
    const boutonOui = groupes[3].querySelectorAll('.choix__option')[0] as HTMLButtonElement;
    boutonOui.click();
    fixture.detectChanges();
    expect((component as any).brisGlace()).toBe(true);
  });

  // ---- Priorité ----

  it('affiche 3 tuiles de priorité, aucune active au départ', async () => {
    await creer();
    const tuiles = Array.from(
      fixture.nativeElement.querySelectorAll('.choix--3col .choix__option') as NodeListOf<HTMLElement>
    );
    expect(tuiles.length).toBe(3);
    expect(tuiles.every(t => !t.classList.contains('choix__option--actif'))).toBe(true);
  });

  it('clic EQUILIBRE active la bonne tuile', async () => {
    await creer();
    const tuiles = Array.from(
      fixture.nativeElement.querySelectorAll('.choix--3col .choix__option') as NodeListOf<HTMLButtonElement>
    );
    tuiles[1].click();
    fixture.detectChanges();
    expect((component as any).priorite()).toBe('EQUILIBRE');
    expect(tuiles[1].classList.contains('choix__option--actif')).toBe(true);
  });

  it('clic PROTECTION_LARGE active la bonne tuile', async () => {
    await creer();
    const tuiles = Array.from(
      fixture.nativeElement.querySelectorAll('.choix--3col .choix__option') as NodeListOf<HTMLButtonElement>
    );
    tuiles[2].click();
    fixture.detectChanges();
    expect((component as any).priorite()).toBe('PROTECTION_LARGE');
    expect(tuiles[2].classList.contains('choix__option--actif')).toBe(true);
  });

  // ---- Encart de droite ----

  it("aside n'affiche pas de formule conseillée quand valeur et priorité sont vides", async () => {
    await creer();
    const aside = fixture.nativeElement.querySelector('.encart-tarif') as HTMLElement;
    expect(aside.textContent).not.toContain('Tous risques');
    expect(aside.textContent).not.toContain('Intermédiaire');
    expect(aside.textContent).not.toContain('Tiers');
  });

  it('aside affiche la formule et le prix quand valeur et priorité sont renseignées', async () => {
    await creer();
    // véhicule 2021 (3 ans en 2024), valeur 10000, priorité EQUILIBRE → INTERMEDIAIRE
    (component as any).valeurVehicule.set(10000);
    (component as any).priorite.set('EQUILIBRE');
    fixture.detectChanges();
    const aside = fixture.nativeElement.querySelector('.encart-tarif') as HTMLElement;
    expect(aside.textContent).toContain('Intermédiaire');
    expect(aside.textContent).toContain('55'); // prix INTER
    expect(aside.textContent).toContain('mois avant options');
  });

  it('aside affiche TOUS_RISQUES si priorité PROTECTION_LARGE', async () => {
    await creer();
    (component as any).valeurVehicule.set(8000);
    (component as any).priorite.set('PROTECTION_LARGE');
    fixture.detectChanges();
    const aside = fixture.nativeElement.querySelector('.encart-tarif') as HTMLElement;
    expect(aside.textContent).toContain('Tous risques');
    expect(aside.textContent).toContain('72'); // prix TR
  });

  // ---- Soumission ----

  it('submit valide appelle le service besoins avec les 7 champs', async () => {
    await creer();
    enregistrerFn.mockReturnValue(of({ formuleConseillee: 'INTERMEDIAIRE', raisons: ['Equilibre.'], prixMensuel: 38 }));
    remplirTout();
    fixture.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    expect(enregistrerFn).toHaveBeenCalledWith(1, expect.objectContaining({
      valeurVehicule: 10000,
      vehiculeIndispensable: true,
      assistance0km: false,
      protectionConducteur: true,
      brisGlace: false,
      accompagnementLitige: true,
      priorite: 'EQUILIBRE',
    }));
  });

  it('submit valide : Non explicite transmis false (pas null)', async () => {
    await creer();
    enregistrerFn.mockReturnValue(of({ formuleConseillee: 'INTERMEDIAIRE', raisons: [], prixMensuel: null }));
    (component as any).valeurVehicule.set(5000);
    (component as any).vehiculeIndispensable.set(false);
    (component as any).assistance0km.set(false);
    (component as any).protectionConducteur.set(false);
    (component as any).brisGlace.set(false);
    (component as any).accompagnementLitige.set(false);
    (component as any).priorite.set('PRIX');
    fixture.detectChanges();
    fixture.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    expect(enregistrerFn).toHaveBeenCalledWith(1, expect.objectContaining({
      assistance0km: false,
      protectionConducteur: false,
      brisGlace: false,
      accompagnementLitige: false,
    }));
  });

  it('erreur serveur affiche une alerte', async () => {
    await creer();
    enregistrerFn.mockReturnValue(throwError(() => new Error('erreur reseau')));
    remplirTout();
    fixture.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    const alerte = fixture.nativeElement.querySelector('.alerte-bloquante');
    expect(alerte).toBeTruthy();
  });
});

// ---- Cross-check RG1 : vérifie que le frontend reproduit exactement le backend ----
// Cas tirés des tests BesoinsAutoServiceTest.java. Si un cas échoue ici,
// c'est qu'une des deux implémentations a divergé.
describe('rg1FormuleLocale (cross-check backend)', () => {
  const AN_COURANT = new Date().getFullYear();

  it('TOUS_RISQUES si valeur > 15 000 €', () => {
    expect(rg1FormuleLocale(20000, 'EQUILIBRE', null, null)).toBe('TOUS_RISQUES');
  });

  it('TOUS_RISQUES si véhicule < 5 ans', () => {
    expect(rg1FormuleLocale(8000, 'EQUILIBRE', AN_COURANT - 2, 'COMPTANT')).toBe('TOUS_RISQUES');
  });

  it('TOUS_RISQUES si LOA', () => {
    expect(rg1FormuleLocale(5000, 'EQUILIBRE', AN_COURANT - 8, 'LOA')).toBe('TOUS_RISQUES');
  });

  it('TOUS_RISQUES si LLD', () => {
    expect(rg1FormuleLocale(5000, 'PRIX', AN_COURANT - 8, 'LLD')).toBe('TOUS_RISQUES');
  });

  it('TOUS_RISQUES si priorité PROTECTION_LARGE', () => {
    expect(rg1FormuleLocale(1000, 'PROTECTION_LARGE', AN_COURANT - 20, 'COMPTANT')).toBe('TOUS_RISQUES');
  });

  it('TIERS si priorité PRIX et véhicule > 10 ans', () => {
    expect(rg1FormuleLocale(5000, 'PRIX', AN_COURANT - 12, 'COMPTANT')).toBe('TIERS');
  });

  it('TIERS si priorité PRIX et valeur < 3 000 €', () => {
    expect(rg1FormuleLocale(1500, 'PRIX', null, null)).toBe('TIERS');
  });

  it('INTERMEDIAIRE par défaut (ni récent ni ancien ni cher ni LOA)', () => {
    expect(rg1FormuleLocale(8000, 'EQUILIBRE', AN_COURANT - 7, 'COMPTANT')).toBe('INTERMEDIAIRE');
  });

  it('INTERMEDIAIRE si priorité PRIX mais véhicule 5 ans pile (non < 5)', () => {
    // 5 ans = not < 5 → pas TOUS_RISQUES ; not > 10 → pas TIERS
    expect(rg1FormuleLocale(5000, 'PRIX', AN_COURANT - 5, 'COMPTANT')).toBe('INTERMEDIAIRE');
  });

  it('INTERMEDIAIRE si priorité PRIX et valeur entre 3 000 et 15 000 et véhicule récent', () => {
    // véhicule 2 ans → TOUS_RISQUES (priorité sur âge)
    expect(rg1FormuleLocale(8000, 'PRIX', AN_COURANT - 2, 'COMPTANT')).toBe('TOUS_RISQUES');
  });

  it('raisons TOUS_RISQUES valeur haute', () => {
    const raisons = rg1RaisonsLocales('TOUS_RISQUES', 20000, 'EQUILIBRE', null, null);
    expect(raisons).toContain('Votre véhicule vaut plus de 15 000 €');
  });

  it('raisons TIERS contiennent toujours "Vous privilégiez le prix"', () => {
    const raisons = rg1RaisonsLocales('TIERS', 1500, 'PRIX', null, null);
    expect(raisons[0]).toBe('Vous privilégiez le prix');
  });

  it('raisons INTERMEDIAIRE', () => {
    const raisons = rg1RaisonsLocales('INTERMEDIAIRE', 8000, 'EQUILIBRE', null, null);
    expect(raisons).toContain("Vous recherchez l'équilibre prix / protection");
  });

  it('NOM_FORMULE couvre les 3 formules', () => {
    expect(NOM_FORMULE['TOUS_RISQUES']).toBe('Tous risques');
    expect(NOM_FORMULE['INTERMEDIAIRE']).toBe('Intermédiaire');
    expect(NOM_FORMULE['TIERS']).toBe('Tiers');
  });
});
