import { Component, ElementRef, computed, inject, signal, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterOutlet } from '@angular/router';
import { filter, map } from 'rxjs';
import { adresseSiLivree, navigationClient, navigationInterne } from '../../core/config/raccourcis';
import { formaterNomPropre, initiales } from '../../core/model/identite';
import { AnnonceService } from '../../core/service/annonce.service';
import { ConnexionService } from '../../core/service/connexion.service';
import { EspaceClientService } from '../../core/service/espace-client.service';

/** Tracés (viewBox 24) des icônes de la barre latérale, par adresse de page. */
const ICONES: Record<string, string> = {
  '/espace-client': 'M3 3h7v9H3z M14 3h7v5h-7z M14 12h7v9h-7z M3 16h7v5H3z',
  '/espace-client/contrats': 'M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z',
  '/espace-client/devis': 'M6 3h9l4 4v14H6z M14 3v5h5 M9 13h6 M9 17h6',
  '/espace-client/documents': 'M3 6h6l2 2h10v11H3z',
  '/espace-client/factures': 'M6 3h12v18l-3-2-3 2-3-2-3 2z M9 8h6 M9 12h6',
  '/espace-client/sinistres': 'M12 4l9 16H3z M12 10v4 M12 17h.01',
  '/espace-client/mon-compte': 'M12 12a4 4 0 100-8 4 4 0 000 8z M4 21c0-4 4-6 8-6s8 2 8 6',
};
const ICONE_PAR_DEFAUT = 'M5 12h14';

/**
 * US-18 : cadre des pages de l'espace client. En-tête (logo ; initiales, prénom et nom, « Se déconnecter »),
 * barre latérale à gauche sur ordinateur, au-dessus du contenu sur mobile (RG5). Les liens du back-office sont dans
 * un bloc « Espace interne » séparé, pour les profils internes seulement (US-04).
 * Gabarit de route : parent de toutes les pages de /espace-client, /back-office et /admin (app.routes.ts). Une page
 * accessible depuis la barre latérale s'affiche toujours dans ce cadre (règle vérifiée par app.routes.spec.ts).
 */
@Component({
  selector: 'iard-cadre-espace',
  imports: [RouterLink, RouterOutlet],
  host: { '(document:keydown.escape)': 'fermerAvecEchap()' },
  templateUrl: './cadre-espace.html',
  styleUrl: './cadre-espace.scss',
})
export class CadreEspace {
  private readonly connexion = inject(ConnexionService);
  private readonly espaceClient = inject(EspaceClientService);
  private readonly annonce = inject(AnnonceService);
  private readonly router = inject(Router);

  protected readonly profil = this.connexion.profilClient;

  /** Petit écran : tiroir de navigation ouvert ou fermé (sans effet au-dessus de 900 px, où la barre est toujours visible). */
  protected readonly menuOuvert = signal(false);
  private readonly boutonMenu = viewChild<ElementRef<HTMLButtonElement>>('boutonMenu');

  /** Adresse de la page affichée, sans paramètres (pour mettre en évidence le lien actif). */
  private readonly adresse = toSignal(
    this.router.events.pipe(
      filter((evenement) => evenement instanceof NavigationEnd),
      map(() => this.router.url),
    ),
    { initialValue: this.router.url },
  );

  /** Identité du compte connecté seulement (jamais celle d'une session précédente). */
  private readonly identite = computed(() => {
    const identite = this.espaceClient.identite();
    return identite && identite.email === this.connexion.emailClient() ? identite : null;
  });
  protected readonly nomAffiche = computed(() => {
    const identite = this.identite();
    const nom = [formaterNomPropre(identite?.prenom), formaterNomPropre(identite?.nom)].filter(Boolean).join(' ');
    return nom || (this.connexion.emailClient() ?? '');
  });
  protected readonly initiales = computed(() => {
    const identite = this.identite();
    return identite ? initiales(identite.prenom, identite.nom) : '';
  });

  /** Bouton « Déclarer un sinistre » du bas de la barre : seulement si la fonction est livrée. */
  protected readonly adresseSinistre = computed(() => adresseSiLivree('declarerSinistre'));

  protected readonly navigation = computed(() => {
    this.connexion.droitsClient();
    const profil = this.connexion.profilClient() ?? '';
    return navigationClient().filter(
      (entree) =>
        (!entree.rubrique || this.peut(entree.rubrique)) && (!entree.profils || entree.profils.includes(profil)),
    );
  });

  /** Liens du back-office autorisés : profils internes seulement (le bloc n'est pas affiché sinon). */
  protected readonly navigationInterne = computed(() => {
    this.connexion.droitsClient();
    const profil = this.connexion.profilClient();
    return navigationInterne().filter((entree) =>
      entree.administrateur ? profil === 'ADMINISTRATEUR' : !entree.rubrique || this.peut(entree.rubrique),
    );
  });

  constructor() {
    // L'en-tête a besoin du prénom et du nom : lus avec le tableau de bord (un seul appel si la page le demande aussi).
    if (!this.identite() && this.peut('CONTRATS')) {
      this.espaceClient.tableauDeBord(this.connexion.emailClient()).subscribe();
    }
  }

  /** Lien actif : même adresse, ou une page en dessous (la fiche d'un contrat pour « Mes contrats »). */
  protected estActif(adresse: string, exacte = false): boolean {
    const courante = this.adresse().split(/[?#]/)[0];
    return courante === adresse || (!exacte && courante.startsWith(adresse + '/'));
  }

  protected peut(
    rubrique: 'CONTRATS' | 'DEVIS' | 'DOCUMENTS' | 'SINISTRES' | 'COMPTES_UTILISATEURS' | 'PROFILS',
  ): boolean {
    return this.connexion.aLeDroit(rubrique, 'CONSULTER');
  }

  protected basculerMenu(): void {
    this.menuOuvert.update((ouvert) => !ouvert);
  }

  /** Ferme le tiroir et renvoie le focus au bouton « Menu ». */
  protected fermerMenu(): void {
    if (!this.menuOuvert()) return;
    this.menuOuvert.set(false);
    this.boutonMenu()?.nativeElement.focus();
  }

  protected fermerAvecEchap(): void {
    this.fermerMenu();
  }

  /** Un clic sur un lien du tiroir (navigation, sinistre, bloc interne) le ferme. */
  protected surClicDansLaBarre(evenement: Event): void {
    if ((evenement.target as HTMLElement).closest('a')) {
      this.fermerMenu();
    }
  }

  protected icone(adresse: string): string {
    return ICONES[adresse] ?? ICONE_PAR_DEFAUT;
  }

  protected estInterne(): boolean {
    return this.connexion.estInterne();
  }

  protected seDeconnecter(): void {
    this.connexion.deconnecter().subscribe(() => {
      this.espaceClient.identite.set(null);
      this.annonce.preparer('Vous êtes bien déconnecté.');
      void this.router.navigate(['/']);
    });
  }
}
