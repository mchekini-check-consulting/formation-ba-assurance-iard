import { Component, computed, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { BesoinsAuto, ModeAchat, PrioriteAuto } from '../../core/model/devis-auto';
import { DevisAutoService } from '../../core/service/devis-auto.service';
import { BesoinsAutoService, besoinsVersRequete, reponseVersRecommandation } from '../../core/service/besoins-auto.service';
import { DevisAutoLayout } from '../devis-auto-layout/devis-auto-layout';

// Seuils RG1 — miroir des constantes de BesoinsAutoService.java
const SEUIL_RECENTS_ANS = 5;
const SEUIL_ANCIENS_ANS = 10;
const SEUIL_VALEUR_HAUTE = 15000;
const SEUIL_VALEUR_BASSE = 3000;

// Exportées pour être testables indépendamment (cross-check backend RG1)
export function rg1FormuleLocale(
  valeurVehicule: number,
  priorite: PrioriteAuto,
  anneeVehicule: number | null,
  modeAchat: ModeAchat | null,
): 'TOUS_RISQUES' | 'INTERMEDIAIRE' | 'TIERS' {
  const age = anneeVehicule != null ? new Date().getFullYear() - anneeVehicule : null;
  const loaOuLld = modeAchat === 'LOA' || modeAchat === 'LLD';
  if (
    priorite === 'PROTECTION_LARGE' ||
    (age != null && age < SEUIL_RECENTS_ANS) ||
    valeurVehicule > SEUIL_VALEUR_HAUTE ||
    loaOuLld
  ) {
    return 'TOUS_RISQUES';
  }
  if (priorite === 'PRIX' && ((age != null && age > SEUIL_ANCIENS_ANS) || valeurVehicule < SEUIL_VALEUR_BASSE)) {
    return 'TIERS';
  }
  return 'INTERMEDIAIRE';
}

function raisonsTousRisques(
  valeurVehicule: number,
  priorite: PrioriteAuto,
  age: number | null,
  modeAchat: ModeAchat | null,
): string[] {
  const raisons: string[] = [];
  if (age != null && age < SEUIL_RECENTS_ANS) raisons.push('Votre véhicule a moins de 5 ans');
  if (valeurVehicule > SEUIL_VALEUR_HAUTE) raisons.push('Votre véhicule vaut plus de 15 000 €');
  if (modeAchat === 'LOA' || modeAchat === 'LLD') raisons.push('Votre véhicule est en LOA ou LLD');
  if (priorite === 'PROTECTION_LARGE') raisons.push('Vous recherchez la protection la plus large');
  return raisons;
}

export function rg1RaisonsLocales(
  formule: 'TOUS_RISQUES' | 'INTERMEDIAIRE' | 'TIERS',
  valeurVehicule: number,
  priorite: PrioriteAuto,
  anneeVehicule: number | null,
  modeAchat: ModeAchat | null,
): string[] {
  const age = anneeVehicule != null ? new Date().getFullYear() - anneeVehicule : null;
  if (formule === 'TOUS_RISQUES') {
    return raisonsTousRisques(valeurVehicule, priorite, age, modeAchat);
  }
  if (formule === 'TIERS') {
    const raisons = ['Vous privilégiez le prix'];
    if (age != null && age > SEUIL_ANCIENS_ANS) raisons.push('Votre véhicule a plus de 10 ans');
    if (valeurVehicule < SEUIL_VALEUR_BASSE) raisons.push('Votre véhicule vaut moins de 3 000 €');
    return raisons;
  }
  return ["Vous recherchez l'équilibre prix / protection"];
}

const CODE_MOTEUR: Record<string, string> = {
  TOUS_RISQUES: 'TR',
  INTERMEDIAIRE: 'INTER',
  TIERS: 'TIERS',
};

export const NOM_FORMULE: Record<string, string> = {
  TOUS_RISQUES: 'Tous risques',
  INTERMEDIAIRE: 'Intermédiaire',
  TIERS: 'Tiers',
};

@Component({
  selector: 'iard-devis-auto-besoins',
  imports: [RouterLink, DevisAutoLayout],
  templateUrl: './devis-auto-besoins.html',
  styleUrl: './devis-auto-besoins.scss',
})
export class DevisAutoBesoins {
  protected readonly devisAutoService = inject(DevisAutoService);
  private readonly besoinsService = inject(BesoinsAutoService);
  private readonly router = inject(Router);

  private readonly saisieExistante = this.devisAutoService.besoins();

  protected readonly valeurVehicule = signal<number | null>(
    this.saisieExistante?.valeurVehicule ?? null,
  );
  protected readonly vehiculeIndispensable = signal<boolean | null>(
    this.saisieExistante?.vehiculeIndispensable ?? null,
  );
  // Ces 4 champs sont maintenant des boutons Oui/Non (null = pas encore répondu)
  // Une case non cochée ne permet pas de distinguer "Non" de "pas répondu" (AC1)
  protected readonly assistance0km = signal<boolean | null>(
    this.saisieExistante?.assistance0km ?? null,
  );
  protected readonly protectionConducteur = signal<boolean | null>(
    this.saisieExistante?.protectionConducteur ?? null,
  );
  protected readonly brisGlace = signal<boolean | null>(
    this.saisieExistante?.brisGlace ?? null,
  );
  protected readonly accompagnementLitige = signal<boolean | null>(
    this.saisieExistante?.accompagnementLitige ?? null,
  );
  protected readonly priorite = signal<PrioriteAuto | null>(
    this.saisieExistante?.priorite ?? null,
  );

  protected readonly tentative = signal(false);
  protected readonly envoi = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected readonly complet = computed(() =>
    this.valeurVehicule() !== null &&
    this.vehiculeIndispensable() !== null &&
    this.assistance0km() !== null &&
    this.protectionConducteur() !== null &&
    this.brisGlace() !== null &&
    this.accompagnementLitige() !== null &&
    this.priorite() !== null,
  );

  protected readonly tarifEtape1 = this.devisAutoService.tarifEtape1;

  // Encart de droite : calcul local RG1 mis à jour à chaque réponse.
  // RG1 est implémenté ici en miroir du backend (rg1FormuleLocale exportée
  // et cross-checkée dans les tests). Un endpoint de prévisualisation
  // dédié serait plus robuste mais alourdirait l'API pour un usage purement
  // affichage (aucune écriture) — question PO ouverte.
  protected readonly recommandationLocale = computed(() => {
    const valeur = this.valeurVehicule();
    const priorite = this.priorite();
    if (valeur === null || priorite === null) return null;
    return rg1FormuleLocale(
      valeur,
      priorite,
      this.devisAutoService.vehicule()?.annee ?? null,
      this.devisAutoService.achat()?.modeAchat ?? null,
    );
  });

  protected readonly raisonsLocales = computed(() => {
    const formule = this.recommandationLocale();
    const valeur = this.valeurVehicule();
    const priorite = this.priorite();
    if (!formule || valeur === null || priorite === null) return [];
    return rg1RaisonsLocales(
      formule,
      valeur,
      priorite,
      this.devisAutoService.vehicule()?.annee ?? null,
      this.devisAutoService.achat()?.modeAchat ?? null,
    );
  });

  protected readonly prixRecommande = computed(() => {
    const formule = this.recommandationLocale();
    const tarif = this.tarifEtape1();
    if (!formule || !tarif?.tarifable || tarif.prix.length === 0) return null;
    const code = CODE_MOTEUR[formule];
    return tarif.prix.find(p => p.formule === code)?.mensuel ?? null;
  });

  protected nomFormule(formule: string): string {
    return NOM_FORMULE[formule] ?? formule;
  }

  protected readonly erreurValeur = computed(() => {
    if (!this.tentative()) return null;
    return this.valeurVehicule() === null ? 'Indiquez la valeur de votre véhicule.' : null;
  });
  protected readonly erreurIndispensable = computed(() =>
    this.tentative() && this.vehiculeIndispensable() === null ? 'Répondez à cette question.' : null,
  );
  protected readonly erreurAssistance = computed(() =>
    this.tentative() && this.assistance0km() === null ? 'Répondez à cette question.' : null,
  );
  protected readonly erreurProtection = computed(() =>
    this.tentative() && this.protectionConducteur() === null ? 'Répondez à cette question.' : null,
  );
  protected readonly erreurBrisGlace = computed(() =>
    this.tentative() && this.brisGlace() === null ? 'Répondez à cette question.' : null,
  );
  protected readonly erreurLitige = computed(() =>
    this.tentative() && this.accompagnementLitige() === null ? 'Répondez à cette question.' : null,
  );
  protected readonly erreurPriorite = computed(() =>
    this.tentative() && this.priorite() === null ? 'Choisissez votre priorité.' : null,
  );

  protected saisirValeur(e: Event): void {
    const raw = (e.target as HTMLInputElement).value.replace(/\s/g, '');
    const v = parseInt(raw, 10);
    this.valeurVehicule.set(isNaN(v) ? null : v);
  }

  protected soumettre(e: Event): void {
    e.preventDefault();
    this.tentative.set(true);
    this.erreur.set(null);

    if (!this.complet()) {
      return;
    }

    const id = this.devisAutoService.devisAutoId();
    if (!id) {
      this.erreur.set("Identifiant du devis introuvable. Revenez à l'étape précédente.");
      return;
    }

    const besoins: BesoinsAuto = {
      valeurVehicule: this.valeurVehicule()!,
      vehiculeIndispensable: this.vehiculeIndispensable()!,
      assistance0km: this.assistance0km()!,
      protectionConducteur: this.protectionConducteur()!,
      brisGlace: this.brisGlace()!,
      accompagnementLitige: this.accompagnementLitige()!,
      priorite: this.priorite()!,
    };

    this.envoi.set(true);
    this.besoinsService.enregistrer(id, besoinsVersRequete(besoins)).subscribe({
      next: (rep) => {
        this.devisAutoService.enregistrerBesoinsEtRecommandation(besoins, reponseVersRecommandation(rep));
        this.envoi.set(false);
        this.router.navigate(['/devis-auto/formule']);
      },
      error: () => {
        this.envoi.set(false);
        this.erreur.set('Une erreur est survenue. Veuillez réessayer.');
      },
    });
  }

  protected formaterPrix(prix: number): string {
    return prix.toLocaleString('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  }
}
