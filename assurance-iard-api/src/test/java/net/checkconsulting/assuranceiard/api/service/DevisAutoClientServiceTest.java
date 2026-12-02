package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.dto.DevisAutoDetailResponse;
import net.checkconsulting.assuranceiard.api.dto.DevisAutoResumeResponse;
import net.checkconsulting.assuranceiard.api.exception.DevisInconnuException;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Conducteur;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.DevisAuto;
import net.checkconsulting.assuranceiard.api.model.SouscripteurAuto;
import net.checkconsulting.assuranceiard.api.model.Vehicule;
import net.checkconsulting.assuranceiard.api.repository.ConducteurRepository;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.DevisAutoRepository;
import net.checkconsulting.assuranceiard.api.repository.SouscripteurAutoRepository;
import net.checkconsulting.assuranceiard.api.repository.VehiculeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DevisAutoClientServiceTest {

    private static final String JETON = "Bearer jeton";
    private static final Instant MAINTENANT = Instant.parse("2026-12-02T10:00:00Z");
    private static final long ID = 42L;
    private static final long MON_COMPTE = 1L;
    private static final long UN_AUTRE_COMPTE = 2L;
    private static final String INTER = "INTER";

    private final DevisAutoRepository devisAutos = mock(DevisAutoRepository.class);
    private final SouscripteurAutoRepository souscripteurs = mock(SouscripteurAutoRepository.class);
    private final VehiculeRepository vehicules = mock(VehiculeRepository.class);
    private final ConducteurRepository conducteurs = mock(ConducteurRepository.class);
    private final ContratRepository contrats = mock(ContratRepository.class);
    private final SessionService sessionService = mock(SessionService.class);
    private final DevisAutoClientService service = new DevisAutoClientService(devisAutos, souscripteurs, vehicules,
            conducteurs, contrats, sessionService, Clock.fixed(MAINTENANT, ZoneOffset.UTC));

    private final Compte compte = new Compte();
    private final DevisAuto devis = new DevisAuto();
    private final SouscripteurAuto souscripteur = new SouscripteurAuto();
    private final Vehicule vehicule = new Vehicule();
    private final Conducteur conducteur = new Conducteur();

    @BeforeEach
    void preparer() {
        compte.setId(MON_COMPTE);
        devis.setId(ID);
        devis.setVehiculeId(10L);
        devis.setConducteurId(20L);
        devis.setFormuleChoisie(INTER);
        devis.setOptionsChoisies("BRIS_GLACE,ASSISTANCE_0KM");
        devis.setPrixMensuelTtc(new BigDecimal("39.90"));
        devis.setPrixAnnuelTtc(new BigDecimal("478.80"));
        devis.setDateCreation(Instant.parse("2026-11-27T10:00:00Z"));
        devis.setDateFinValidite(LocalDate.of(2026, 12, 27));
        souscripteur.setDevisAutoId(ID);
        souscripteur.setCompteId(MON_COMPTE);
        souscripteur.setCivilite("madame");
        souscripteur.setPrenom("Sophie");
        souscripteur.setNom("Leroy");
        souscripteur.setDateNaissance(LocalDate.of(1990, 9, 23));
        souscripteur.setAdresse("14 rue des Tulipes");
        souscripteur.setCodePostal("69003");
        souscripteur.setVille("Lyon");
        vehicule.setMarque("Peugeot");
        vehicule.setModele("208");
        vehicule.setVersion("PureTech");
        vehicule.setImmatriculation("AB-123-CD");
        conducteur.setDatePermis(LocalDate.of(2009, 6, 15));
        conducteur.setCoefficientBonusMalus(new BigDecimal("0.80"));
        conducteur.setDateNaissance(LocalDate.of(1990, 9, 23));
        conducteur.setConducteurPrincipal("MOI_MEME");

        when(sessionService.compteConnecte(JETON)).thenReturn(compte);
        when(devisAutos.duCompte(MON_COMPTE)).thenReturn(List.of(devis));
        when(devisAutos.findById(ID)).thenReturn(Optional.of(devis));
        when(souscripteurs.findByDevisAutoId(ID)).thenReturn(Optional.of(souscripteur));
        when(vehicules.findById(10L)).thenReturn(Optional.of(vehicule));
        when(conducteurs.findById(20L)).thenReturn(Optional.of(conducteur));
        when(contrats.findByDevisAutoIdIn(List.of(ID))).thenReturn(List.of());
        when(contrats.findByDevisAutoId(ID)).thenReturn(Optional.empty());
    }

    @Test
    void ac1LaListeMontreLeVehiculeLaFormuleLePrixEtLaFinDeValidite() {
        DevisAutoResumeResponse ligne = service.lister(JETON).getFirst();

        assertThat(ligne.id()).isEqualTo(ID);
        assertThat(ligne.numero()).isEqualTo("DA-2026-000042");
        assertThat(ligne.marque()).isEqualTo("Peugeot");
        assertThat(ligne.modele()).isEqualTo("208");
        assertThat(ligne.formule()).isEqualTo("Intermédiaire");
        assertThat(ligne.prixMensuel()).isEqualByComparingTo("39.90");
        assertThat(ligne.dateFinValidite()).isEqualTo(LocalDate.of(2026, 12, 27));
        assertThat(ligne.expire()).isFalse();
        assertThat(ligne.devenuContrat()).isFalse();
    }

    @Test
    void uneListeVideNeCherchePasDeContrat() {
        when(devisAutos.duCompte(MON_COMPTE)).thenReturn(List.of());

        assertThat(service.lister(JETON)).isEmpty();
    }

    @Test
    void ac2LeJourDeFinDeValiditeEstEncoreValideLeLendemainEstExpire() {
        devis.setDateFinValidite(LocalDate.of(2026, 12, 2));
        assertThat(service.lister(JETON).getFirst().expire()).isFalse();

        devis.setDateFinValidite(LocalDate.of(2026, 12, 1));
        assertThat(service.lister(JETON).getFirst().expire()).isTrue();
    }

    @Test
    void unDevisDevenuContratPorteLeNumeroDeSonContratEtNEstJamaisExpire() {
        Contrat contrat = new Contrat();
        contrat.setDevisAutoId(ID);
        contrat.setNumero("AE-RECETTE-US68-A");
        when(contrats.findByDevisAutoIdIn(List.of(ID))).thenReturn(List.of(contrat));
        when(contrats.findByDevisAutoId(ID)).thenReturn(Optional.of(contrat));
        devis.setDateFinValidite(LocalDate.of(2026, 9, 23));

        DevisAutoResumeResponse ligne = service.lister(JETON).getFirst();
        DevisAutoDetailResponse detail = service.detail(JETON, ID);

        assertThat(ligne.devenuContrat()).isTrue();
        assertThat(ligne.numeroContrat()).isEqualTo("AE-RECETTE-US68-A");
        assertThat(ligne.expire()).as("la fin de validité est dépassée mais le devis est souscrit").isFalse();
        assertThat(detail.devenuContrat()).isTrue();
        assertThat(detail.numeroContrat()).isEqualTo("AE-RECETTE-US68-A");
        assertThat(detail.expire()).isFalse();
    }

    @Test
    void unDevisSansContratNAPasDeNumeroDeContrat() {
        assertThat(service.lister(JETON).getFirst().numeroContrat()).isNull();
        assertThat(service.detail(JETON, ID).numeroContrat()).isNull();
    }

    @Test
    void ac3LeDetailContientToutCeQueLeClientDoitVoir() {
        DevisAutoDetailResponse detail = service.detail(JETON, ID);

        assertThat(detail.numero()).isEqualTo("DA-2026-000042");
        assertThat(detail.vehicule()).isEqualTo(
                new DevisAutoDetailResponse.Vehicule("Peugeot", "208", "PureTech", "AB-123-CD"));
        assertThat(detail.conducteur().nom()).isEqualTo("Sophie Leroy");
        assertThat(detail.conducteur().datePermis()).isEqualTo(LocalDate.of(2009, 6, 15));
        assertThat(detail.conducteur().bonusMalus()).isEqualByComparingTo("0.80");
        assertThat(detail.formule()).isEqualTo("Intermédiaire");
        assertThat(detail.garanties()).contains("Responsabilité civile (obligatoire).", "Bris de glace.");
        assertThat(detail.options()).containsExactly("Bris de glace", "Assistance dès 0 km");
        assertThat(detail.prixMensuel()).isEqualByComparingTo("39.90");
        assertThat(detail.prixAnnuel()).isEqualByComparingTo("478.80");
        assertThat(detail.dateCreation()).isEqualTo(Instant.parse("2026-11-27T10:00:00Z"));
        assertThat(detail.dateFinValidite()).isEqualTo(LocalDate.of(2026, 12, 27));
    }

    @Test
    void laFranchiseVientDeLaFormuleSansLeMoteur() {
        assertThat(service.detail(JETON, ID).franchise()).isEqualTo("400 € (selon votre formule)");

        devis.setFormuleChoisie("TR");
        assertThat(service.detail(JETON, ID).franchise()).isEqualTo("500 € (selon votre formule)");

        devis.setFormuleChoisie("TIERS");
        assertThat(service.detail(JETON, ID).franchise()).contains("Aucune franchise");
    }

    @Test
    void sansOptionLaListeEstVideEtLePrixAnnuelEstCalculeSiAbsent() {
        devis.setOptionsChoisies(" ");
        devis.setPrixAnnuelTtc(null);

        DevisAutoDetailResponse detail = service.detail(JETON, ID);

        assertThat(detail.options()).isEmpty();
        assertThat(detail.prixAnnuel()).isEqualByComparingTo("478.80");
    }

    @Test
    void lePrixAnnuelResteVideSansPrixMensuel() {
        devis.setPrixAnnuelTtc(null);
        devis.setPrixMensuelTtc(null);

        assertThat(service.detail(JETON, ID).prixAnnuel()).isNull();
    }

    @Test
    void unConducteurDuFoyerNEstPasNommeCommeLeSouscripteur() {
        conducteur.setConducteurPrincipal("ENFANT");

        assertThat(service.detail(JETON, ID).conducteur().nom()).isEqualTo("Enfant du souscripteur");
    }

    @Test
    void us04UnAutreClientNeVoitPasLeDevis() {
        souscripteur.setCompteId(UN_AUTRE_COMPTE);

        assertThatThrownBy(() -> service.detail(JETON, ID)).isInstanceOf(DevisInconnuException.class);
        assertThatThrownBy(() -> service.dossier(JETON, ID)).isInstanceOf(DevisInconnuException.class);
    }

    @Test
    void unDevisSansSouscripteurOuIncompletOuSansVehiculeEstIntrouvable() {
        when(souscripteurs.findByDevisAutoId(ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.detail(JETON, ID)).isInstanceOf(DevisInconnuException.class);

        when(souscripteurs.findByDevisAutoId(ID)).thenReturn(Optional.of(souscripteur));
        devis.setDateFinValidite(null);
        assertThatThrownBy(() -> service.detail(JETON, ID)).isInstanceOf(DevisInconnuException.class);

        devis.setDateFinValidite(LocalDate.of(2026, 12, 27));
        devis.setFormuleChoisie(null);
        assertThatThrownBy(() -> service.detail(JETON, ID)).isInstanceOf(DevisInconnuException.class);

        devis.setFormuleChoisie(INTER);
        when(devisAutos.findById(ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.detail(JETON, ID)).isInstanceOf(DevisInconnuException.class);

        when(devisAutos.findById(ID)).thenReturn(Optional.of(devis));
        when(vehicules.findById(10L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.detail(JETON, ID)).isInstanceOf(DevisInconnuException.class);

        when(vehicules.findById(10L)).thenReturn(Optional.of(vehicule));
        when(conducteurs.findById(20L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.detail(JETON, ID)).isInstanceOf(DevisInconnuException.class);
    }
}
