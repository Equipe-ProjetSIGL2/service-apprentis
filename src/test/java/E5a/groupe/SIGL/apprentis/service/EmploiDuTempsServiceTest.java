package E5a.groupe.SIGL.apprentis.service;

import E5a.groupe.SIGL.apprentis.model.EvenementCalendrier;
import E5a.groupe.SIGL.apprentis.model.TypeEvenement;
import E5a.groupe.SIGL.apprentis.service.EmploiDuTempsService.EntreeEmploiDuTemps;
import E5a.groupe.SIGL.apprentis.service.EmploiDuTempsService.SourceEmploiDuTempsIndisponibleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class EmploiDuTempsServiceTest {

    private static final UUID ID_APPRENTI = UUID.fromString("38c50698-3c9b-4379-8a48-79b76e2116d4");
    private static final LocalDate DEBUT = LocalDate.of(2027, 1, 11);
    private static final LocalDate FIN = LocalDate.of(2027, 1, 17);
    private static final String URL_REUNIONS = "https://reunions.example.test/api/reunions";
    private static final String URL_JALONS = "https://projets.example.test/api/projets/jalons";
    private static final String BORNES = "&debut=2027-01-11&fin=2027-01-17";
    private static final String JETON = "jeton-de-test";

    private final CalendrierService calendrierService = mock(CalendrierService.class);
    private final RestClient.Builder client = RestClient.builder();
    private final MockRestServiceServer serveur = MockRestServiceServer.bindTo(client).build();

    @BeforeEach
    void preparerUnCours() {
        EvenementCalendrier cours = mock(EvenementCalendrier.class);
        when(cours.getIdEvenement()).thenReturn(UUID.randomUUID());
        when(cours.getType()).thenReturn(TypeEvenement.COURS);
        when(cours.getLibelle()).thenReturn("Cours de Java");
        when(cours.getDateDebut()).thenReturn(DEBUT);
        when(cours.getDateFin()).thenReturn(DEBUT);
        when(calendrierService.listerEvenements(ID_APPRENTI, DEBUT, FIN)).thenReturn(List.of(cours));
    }

    @Test
    void rassembleLeCoursLaReunionEtLeJalonDeLaPeriode() {
        serveur.expect(requestTo(URL_REUNIONS + "?participantId=" + ID_APPRENTI + BORNES))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + JETON))
                .andRespond(withSuccess("""
                        [{"idReunion":"ddfa9bd6-9805-42ec-b8e8-4865b5c5a231","objet":"Suivi",
                          "debut":"2027-01-12T22:30:00Z","fin":"2027-01-12T23:00:00Z"}]
                        """, MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(URL_JALONS + "?apprentiId=" + ID_APPRENTI + BORNES))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + JETON))
                .andRespond(withSuccess("""
                        [{"idJalon":"86bd4e17-de12-4537-95b3-dcec49bf072b","libelle":"Livraison","date":"2027-01-13"},
                         {"idJalon":"edef3740-ff6d-49d5-9d29-7d326a3c19ed","libelle":"Suite","date":"2027-01-20"}]
                        """, MediaType.APPLICATION_JSON));

        var resultat = service(URL_REUNIONS, URL_JALONS).consulter(ID_APPRENTI, DEBUT, FIN, JETON);

        assertThat(resultat.sourcesNonConfigurees()).isEmpty();
        assertThat(resultat.entrees()).extracting(EntreeEmploiDuTemps::type)
                .containsExactly("COURS", "REUNION", "JALON");
        EntreeEmploiDuTemps reunion = resultat.entrees().get(1);
        assertThat(reunion.dateHeureDebut()).isEqualTo(OffsetDateTime.parse("2027-01-12T22:30:00Z"));
        assertThat(reunion.dateFin()).isEqualTo(LocalDate.of(2027, 1, 12));
        serveur.verify();
    }

    @Test
    void indiqueLesSourcesNonConfigureesEtRenvoieLeCalendrierLocal() {
        var resultat = service("", "").consulter(ID_APPRENTI, DEBUT, FIN, JETON);

        assertThat(resultat.entrees()).extracting(EntreeEmploiDuTemps::type).containsExactly("COURS");
        assertThat(resultat.sourcesNonConfigurees()).containsExactly("reunions", "jalons");
        serveur.verify();
    }

    @Test
    void signaleLIndisponibiliteDUneSourceConfiguree() {
        serveur.expect(requestTo(URL_REUNIONS + "?participantId=" + ID_APPRENTI + BORNES))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> service(URL_REUNIONS, "").consulter(ID_APPRENTI, DEBUT, FIN, JETON))
                .isInstanceOf(SourceEmploiDuTempsIndisponibleException.class)
                .hasMessageContaining("Réunions");
        serveur.verify();
    }

    private EmploiDuTempsService service(String reunions, String jalons) {
        return new EmploiDuTempsService(calendrierService, client.build(), reunions, jalons);
    }
}
