package net.checkconsulting.assuranceiard.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import net.checkconsulting.assuranceiard.api.dto.MonCompteRequest;
import net.checkconsulting.assuranceiard.api.dto.MonCompteResponse;
import net.checkconsulting.assuranceiard.api.exception.SessionInvalideException;
import net.checkconsulting.assuranceiard.api.model.Compte;
import net.checkconsulting.assuranceiard.api.model.Contrat;
import net.checkconsulting.assuranceiard.api.model.SouscripteurAuto;
import net.checkconsulting.assuranceiard.api.repository.CompteRepository;
import net.checkconsulting.assuranceiard.api.repository.ContratRepository;
import net.checkconsulting.assuranceiard.api.repository.SouscripteurAutoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

class MonCompteServiceTest {

    private static final String JETON = "Bearer jeton";
    private static final String EMAIL = "camille@exemple.fr";

    private final SessionService sessions = mock(SessionService.class);
    private final CompteRepository comptes = mock(CompteRepository.class);
    private final ContratRepository contrats = mock(ContratRepository.class);
    private final SouscripteurAutoRepository souscripteurs = mock(SouscripteurAutoRepository.class);
    private final ConditionsApresChangement conditions = mock(ConditionsApresChangement.class);
    private final MonCompteService service = new MonCompteService(sessions, comptes, contrats, souscripteurs,
            conditions, TransactionOperations.withoutTransaction());

    private Compte compte;

    @BeforeEach
    void preparer() {
        compte = new Compte();
        compte.setId(7L);
        compte.setEmail(EMAIL);
        compte.setCivilite("madame");
        compte.setPrenom("Camille");
        compte.setNom("Durand");
        compte.setDateNaissance(LocalDate.of(1988, 4, 12));
        compte.setTelephone("0612345670");
        compte.setAdresse("8 allée des Tests");
        compte.setCodePostal("33000");
        compte.setVille("Bordeaux");
        when(sessions.compteConnecte(JETON)).thenReturn(compte);
        when(comptes.findByEmail(EMAIL)).thenReturn(Optional.of(compte));
        when(contrats.duClient(compte)).thenReturn(List.of());
    }

    /** La demande identique aux informations enregistrées, à adapter dans chaque test. */
    private static MonCompteRequest demande(String civilite, String prenom, String telephone, String adresse) {
        return new MonCompteRequest(civilite, prenom, "Durand", telephone, adresse, "33000", "Bordeaux");
    }

    private static MonCompteRequest nouvelleAdresse() {
        return demande("madame", "Camille", "0612345670", "2 place Neuve");
    }

    private static Contrat contrat(long id, String produit, String statut, Long devisAutoId) {
        Contrat contrat = new Contrat();
        contrat.setId(id);
        contrat.setProduit(produit);
        contrat.setStatut(statut);
        contrat.setDevisAutoId(devisAutoId);
        contrat.setAdresseLogement("3 rue du Logement");
        return contrat;
    }

    private SouscripteurAuto fiche(long devisAutoId) {
        SouscripteurAuto fiche = new SouscripteurAuto();
        fiche.setCivilite("madame");
        fiche.setPrenom("Camille");
        fiche.setNom("Durand");
        fiche.setTelephone("0612345670");
        fiche.setAdresse("1 rue Ancienne");
        fiche.setCodePostal("75001");
        fiche.setVille("Paris");
        when(souscripteurs.findByDevisAutoId(devisAutoId)).thenReturn(Optional.of(fiche));
        return fiche;
    }

    @Test
    void ac1LitLesInformationsDuCompteDeLaSession() {
        MonCompteResponse reponse = service.lire(JETON);

        assertThat(reponse).isEqualTo(new MonCompteResponse(EMAIL, LocalDate.of(1988, 4, 12), "madame", "Camille",
                "Durand", "0612345670", "8 allée des Tests", "33000", "Bordeaux"));
        verifyNoInteractions(souscripteurs);
    }

    @Test
    void unCompteSansAdresseSeVoitProposerCelleDeSaDerniereSouscriptionAutoSansLEnregistrer() {
        compte.setAdresse(null);
        compte.setCodePostal(null);
        compte.setVille(null);
        SouscripteurAuto derniere = fiche(10L);
        when(souscripteurs.findFirstByCompteIdOrderByDateModificationDescIdDesc(7L))
                .thenReturn(Optional.of(derniere));

        MonCompteResponse reponse = service.lire(JETON);

        assertThat(reponse.adresse()).isEqualTo("1 rue Ancienne");
        assertThat(reponse.codePostal()).isEqualTo("75001");
        assertThat(reponse.ville()).isEqualTo("Paris");
        assertThat(compte.getAdresse()).isNull();
        verify(comptes, never()).save(any());
    }

    @Test
    void sansAdresseNiSouscriptionAutoLesChampsSontVides() {
        compte.setAdresse(null);
        when(souscripteurs.findFirstByCompteIdOrderByDateModificationDescIdDesc(7L)).thenReturn(Optional.empty());

        assertThat(service.lire(JETON).adresse()).isNull();
    }

    @Test
    void ac2EtAc5EnregistreMetAJourLesFichesAutoEtRegenereLesSeulsContratsEnCours() {
        when(contrats.duClient(compte)).thenReturn(List.of(
                contrat(5L, "AUTO", "SUSPENDU", 50L),
                contrat(1L, "AUTO", "EN_ATTENTE_DE_SIGNATURE", 10L),
                contrat(2L, "AUTO", "RESILIE", 20L),
                contrat(3L, "AUTO", "RENONCE", 30L),
                contrat(4L, "HABITATION", "IMPAYE", null),
                contrat(6L, "AUTO", "AVENANT_EN_ATTENTE", 60L)));
        SouscripteurAuto suspendu = fiche(50L);
        SouscripteurAuto aSigner = fiche(10L);
        SouscripteurAuto resilie = fiche(20L);
        SouscripteurAuto renonce = fiche(30L);

        MonCompteResponse reponse = service.modifier(JETON, nouvelleAdresse());

        assertThat(reponse.adresse()).isEqualTo("2 place Neuve");
        assertThat(compte.getAdresse()).isEqualTo("2 place Neuve");
        verify(comptes).save(compte);
        for (SouscripteurAuto aJour : List.of(suspendu, aSigner)) {
            assertThat(aJour.getAdresse()).isEqualTo("2 place Neuve");
            assertThat(aJour.getCodePostal()).isEqualTo("33000");
            assertThat(aJour.getVille()).isEqualTo("Bordeaux");
            verify(souscripteurs).save(aJour);
        }
        for (SouscripteurAuto intacte : List.of(resilie, renonce)) {
            assertThat(intacte.getAdresse()).isEqualTo("1 rue Ancienne");
            verify(souscripteurs, never()).save(intacte);
        }
        // Ni le contrat en attente de signature, ni les contrats résilié et renoncé.
        verify(conditions).regenererEtEnvoyer(List.of(4L, 5L, 6L), EMAIL, "Camille");
        // RG4 : l'adresse du logement assuré ne change pas.
        verify(contrats, never()).save(any());
    }

    @Test
    void unChangementDeCiviliteSeulRegenereAussi() {
        when(contrats.duClient(compte)).thenReturn(List.of(contrat(4L, "HABITATION", "ACTIF", null)));

        service.modifier(JETON, demande("monsieur", "Camille", "0612345670", "8 allée des Tests"));

        verify(conditions).regenererEtEnvoyer(List.of(4L), EMAIL, "Camille");
    }

    @Test
    void unChangementDePrenomEnvoieLeNouveauPrenom() {
        when(contrats.duClient(compte)).thenReturn(List.of(contrat(4L, "HABITATION", "ACTIF", null)));

        service.modifier(JETON, demande("madame", "Camille-Marie", "0612345670", "8 allée des Tests"));

        verify(conditions).regenererEtEnvoyer(List.of(4L), EMAIL, "Camille-Marie");
    }

    @Test
    void unPremierEnregistrementDeLAdresseEstUnChangement() {
        compte.setAdresse(null);
        compte.setCodePostal(null);
        compte.setVille(null);
        when(contrats.duClient(compte)).thenReturn(List.of(contrat(4L, "HABITATION", "ACTIF", null)));

        service.modifier(JETON, nouvelleAdresse());

        verify(conditions).regenererEtEnvoyer(List.of(4L), EMAIL, "Camille");
    }

    @Test
    void unChangementDeTelephoneSeulNeRegenereRienEtNeToucheQueLeTelephoneDeLaFiche() {
        when(contrats.duClient(compte)).thenReturn(List.of(contrat(5L, "AUTO", "ACTIF", 50L)));
        SouscripteurAuto fiche = fiche(50L);

        service.modifier(JETON, demande("madame", "Camille", "0799999999", "8 allée des Tests"));

        assertThat(compte.getTelephone()).isEqualTo("0799999999");
        assertThat(fiche.getTelephone()).isEqualTo("0799999999");
        assertThat(fiche.getAdresse()).isEqualTo("1 rue Ancienne");
        verifyNoInteractions(conditions);
    }

    @Test
    void sansAucunChangementRienNEstEnregistreNiRegenere() {
        service.modifier(JETON, demande("madame", "Camille", "0612345670", "8 allée des Tests"));

        verify(comptes, never()).save(any());
        verifyNoInteractions(contrats, souscripteurs, conditions);
    }

    @Test
    void unProspectSansContratEnregistreSansDocumentNiEmail() {
        service.modifier(JETON, nouvelleAdresse());

        verify(comptes).save(compte);
        verifyNoInteractions(conditions);
    }

    @Test
    void unCompteDisparuEntreTempsDemandeUneNouvelleConnexion() {
        when(comptes.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.modifier(JETON, nouvelleAdresse()))
                .isInstanceOf(SessionInvalideException.class);
    }
}
