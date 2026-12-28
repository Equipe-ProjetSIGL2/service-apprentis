package E5a.groupe.SIGL.apprentis.model;

import E5a.groupe.SIGL.apprentis.repository.ApprentiRepository;
import E5a.groupe.SIGL.apprentis.repository.CalendrierRepository;
import E5a.groupe.SIGL.apprentis.repository.EcoleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CalendrierImportTest {

    private static final String IMPORT = "/api/apprentis/{id}/calendrier/import";
    private static final String ENTETE_CSV = "type;libelle;dateDebut;dateFin\n";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ApprentiRepository apprentiRepository;

    @Autowired
    private EcoleRepository ecoleRepository;

    @Autowired
    private CalendrierRepository calendrierRepository;

    private UUID idApprenti;

    @BeforeEach
    void enregistrerUnApprenti() {
        idApprenti = UUID.randomUUID();
        Ecole ecole = ecoleRepository.save(new Ecole("École " + idApprenti, null));
        Apprenti apprenti = new Apprenti();
        apprenti.setIdApprenti(idApprenti);
        apprenti.setNom("Martin");
        apprenti.setPrenom("Camille");
        apprenti.setEmail(idApprenti + "@sigl.local");
        apprenti.setFormation("SIGL");
        apprenti.setEcole(ecole);
        apprenti.setDateDebutContrat(LocalDate.of(2026, 9, 1));
        apprenti.setDateFinContrat(LocalDate.of(2027, 8, 31));
        apprentiRepository.saveAndFlush(apprenti);
    }

    @Test
    void previsualisePuisFusionneUnIcalSansDoublon() throws Exception {
        MockMultipartFile fichier = fichier("examens.ics", "text/calendar", """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//SIGL//Tests//FR
                BEGIN:VEVENT
                UID:examen@sigl.local
                DTSTAMP:20270101T100000Z
                DTSTART;VALUE=DATE:20270112
                DTEND;VALUE=DATE:20270113
                CATEGORIES:EXAMEN
                SUMMARY:Examen de Java
                END:VEVENT
                END:VCALENDAR
                """);

        mvc.perform(multipart(IMPORT + "/apercu", idApprenti).file(fichier))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodes[0].dateFin").value("2027-01-12"));
        assertThat(calendrierRepository.findByApprenti_IdApprentiOrderByDateDebutAscIdEvenementAsc(idApprenti))
                .isEmpty();

        mvc.perform(multipart(IMPORT, idApprenti).file(fichier).param("mode", "FUSIONNER"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.periodesAjoutees").value(1));
        mvc.perform(multipart(IMPORT, idApprenti).file(fichier).param("mode", "FUSIONNER"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.periodesAjoutees").value(0));
        assertThat(calendrierRepository.findByApprenti_IdApprentiOrderByDateDebutAscIdEvenementAsc(idApprenti))
                .singleElement().satisfies(evenement ->
                        assertThat(evenement.getDateFin()).isEqualTo(LocalDate.of(2027, 1, 12)));
    }

    @Test
    void refuseTouteLaFusionQuandUnePeriodeChevaucheLeCalendrier() throws Exception {
        mvc.perform(multipart(IMPORT, idApprenti)
                        .file(csv("COURS;Cours;2027-01-04;2027-01-08\n")).param("mode", "FUSIONNER"))
                .andExpect(status().isCreated());

        mvc.perform(multipart(IMPORT, idApprenti)
                        .file(csv("""
                                PERIODE_ENTREPRISE;Entreprise;2027-01-08;2027-01-15
                                EXAMEN;Examen;2027-01-20;2027-01-20
                                """)).param("mode", "FUSIONNER"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.erreurs[0].ligne").value(2));
        assertThat(calendrierRepository.findByApprenti_IdApprentiOrderByDateDebutAscIdEvenementAsc(idApprenti))
                .extracting(EvenementCalendrier::getLibelle)
                .containsExactly("Cours");
    }

    @Test
    void remplaceLeCalendrierEnConservantLIdentifiantDeLaPeriodeIdentique() throws Exception {
        String cours = "COURS;Cours;2027-01-04;2027-01-08\n";
        mvc.perform(multipart(IMPORT, idApprenti)
                        .file(csv(cours + "EXAMEN;Examen;2027-01-20;2027-01-20\n")).param("mode", "FUSIONNER"))
                .andExpect(status().isCreated());
        UUID idCours = calendrierRepository
                .findByApprenti_IdApprentiOrderByDateDebutAscIdEvenementAsc(idApprenti).getFirst().getIdEvenement();

        mvc.perform(multipart(IMPORT, idApprenti)
                        .file(csv(cours + "PERIODE_ENTREPRISE;Entreprise;2027-01-11;2027-01-15\n"))
                        .param("mode", "REMPLACER"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.periodesAjoutees").value(1))
                .andExpect(jsonPath("$.periodesSupprimees").value(1));
        assertThat(calendrierRepository.findByApprenti_IdApprentiOrderByDateDebutAscIdEvenementAsc(idApprenti))
                .satisfiesExactly(
                        evenement -> assertThat(evenement.getIdEvenement()).isEqualTo(idCours),
                        evenement -> assertThat(evenement.getLibelle()).isEqualTo("Entreprise"));
    }

    @Test
    void refuseLeChevauchementLorsDUneSaisieManuelle() throws Exception {
        String url = "/api/apprentis/{id}/calendrier/periodes";
        mvc.perform(post(url, idApprenti).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"COURS", "dateDebut":"2027-01-04", "dateFin":"2027-01-08"}
                                """))
                .andExpect(status().isCreated());
        mvc.perform(post(url, idApprenti).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"PERIODE_ENTREPRISE", "dateDebut":"2027-01-08", "dateFin":"2027-01-15"}
                                """))
                .andExpect(status().isConflict());
    }

    private static MockMultipartFile csv(String periodes) {
        return fichier("calendrier.csv", "text/csv", ENTETE_CSV + periodes);
    }

    private static MockMultipartFile fichier(String nom, String mime, String contenu) {
        return new MockMultipartFile("fichier", nom, mime, contenu.getBytes(StandardCharsets.UTF_8));
    }
}
