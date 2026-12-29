package E5a.groupe.SIGL.apprentis.model;

import E5a.groupe.SIGL.apprentis.repository.ApprentiRepository;
import E5a.groupe.SIGL.apprentis.repository.CalendrierRepository;
import E5a.groupe.SIGL.apprentis.repository.EcoleRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CalendrierApiTest {

    private static final String EXAMENS = "/api/apprentis/{id}/examens";
    private static final String EXAMEN = EXAMENS + "/{idExamen}";
    private static final String MON_EMPLOI_DU_TEMPS = "/api/apprentis/me/emploi-du-temps";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ApprentiRepository apprentiRepository;

    @Autowired
    private EcoleRepository ecoleRepository;

    @Autowired
    private CalendrierRepository calendrierRepository;

    @MockitoBean
    private JwtDecoder decodeurJwt;

    private UUID idApprenti;

    @BeforeEach
    void preparerApprentiEtIdentites() {
        idApprenti = enregistrerApprenti();
        simulerJeton("rh", UUID.randomUUID(), "RH");
        simulerJeton("apprenti", idApprenti, "APPRENTI");
    }

    @Test
    void exigeUneIdentiteEtLeRoleRhPourSaisirUnExamen() throws Exception {
        String contenu = examen("Examen", "2027-01-12", "2027-01-12");
        mvc.perform(post(EXAMENS, idApprenti).contentType(MediaType.APPLICATION_JSON).content(contenu))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(EXAMENS, idApprenti).header(HttpHeaders.AUTHORIZATION, "Bearer apprenti")
                        .contentType(MediaType.APPLICATION_JSON).content(contenu))
                .andExpect(status().isForbidden());
        mvc.perform(put(EXAMEN, idApprenti, UUID.randomUUID())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer apprenti")
                        .contentType(MediaType.APPLICATION_JSON).content(contenu))
                .andExpect(status().isForbidden());
    }

    @Test
    void creePuisModifieUnExamenEnGardantSonIdentifiant() throws Exception {
        UUID idExamen = creerExamen("Examen initial", "2027-01-12", "2027-01-12");

        mvc.perform(put(EXAMEN, idApprenti, idExamen).header(HttpHeaders.AUTHORIZATION, "Bearer rh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(examen("Examen corrigé", "2027-01-12", "2027-01-12")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idEvenement").value(idExamen.toString()))
                .andExpect(jsonPath("$.libelle").value("Examen corrigé"));

        assertThat(calendrierRepository.findById(idExamen)).get()
                .extracting(EvenementCalendrier::getLibelle)
                .isEqualTo("Examen corrigé");
    }

    @Test
    void refuseLeChevauchementEtConserveLaPeriodeInitiale() throws Exception {
        UUID idExamen = creerExamen("Examen à déplacer", "2027-01-10", "2027-01-10");
        creerExamen("Autre examen", "2027-01-12", "2027-01-13");

        mvc.perform(put(EXAMEN, idApprenti, idExamen).header(HttpHeaders.AUTHORIZATION, "Bearer rh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(examen("Examen déplacé", "2027-01-11", "2027-01-12")))
                .andExpect(status().isConflict());
        assertThat(calendrierRepository.findById(idExamen)).get()
                .extracting(EvenementCalendrier::getDateDebut)
                .isEqualTo(LocalDate.of(2027, 1, 10));
    }

    @Test
    void refuseLesDatesInverseesEtUnExamenDUnAutreApprenti() throws Exception {
        UUID idExamen = creerExamen("Examen", "2027-01-12", "2027-01-12");
        UUID autreApprenti = enregistrerApprenti();
        mvc.perform(post(EXAMENS, idApprenti).header(HttpHeaders.AUTHORIZATION, "Bearer rh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(examen("Dates inversées", "2027-01-15", "2027-01-12")))
                .andExpect(status().isBadRequest());
        mvc.perform(put(EXAMEN, autreApprenti, idExamen).header(HttpHeaders.AUTHORIZATION, "Bearer rh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(examen("Mauvais apprenti", "2027-01-12", "2027-01-12")))
                .andExpect(status().isNotFound());
    }

    @Test
    void consulteUniquementLesEvenementsDuCompteConnecteSurLaPeriode() throws Exception {
        UUID examenAttendu = creerExamen("Mon examen", "2027-01-11", "2027-01-12");
        creerExamen("Mon examen suivant", "2027-01-20", "2027-01-20");
        UUID autreApprenti = enregistrerApprenti();
        creerExamen(autreApprenti, "Examen d'un autre apprenti", "2027-01-12", "2027-01-12");

        mvc.perform(get(MON_EMPLOI_DU_TEMPS).header(HttpHeaders.AUTHORIZATION, "Bearer apprenti")
                        .param("debut", "2027-01-12").param("fin", "2027-01-15")
                        .param("idApprenti", autreApprenti.toString()))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Emploi-Du-Temps-Incomplet", "reunions,jalons"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].idEvenement").value(examenAttendu.toString()))
                .andExpect(jsonPath("$[0].libelle").value("Mon examen"));
    }

    @Test
    void exigeLeRoleApprentiPourConsulterSonEmploiDuTemps() throws Exception {
        mvc.perform(get(MON_EMPLOI_DU_TEMPS).param("debut", "2027-01-12").param("fin", "2027-01-15"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(MON_EMPLOI_DU_TEMPS).header(HttpHeaders.AUTHORIZATION, "Bearer rh")
                        .param("debut", "2027-01-12").param("fin", "2027-01-15"))
                .andExpect(status().isForbidden());
    }

    private UUID creerExamen(String libelle, String debut, String fin) throws Exception {
        return creerExamen(idApprenti, libelle, debut, fin);
    }

    private UUID creerExamen(UUID id, String libelle, String debut, String fin) throws Exception {
        String reponse = mvc.perform(post(EXAMENS, id).header(HttpHeaders.AUTHORIZATION, "Bearer rh")
                        .contentType(MediaType.APPLICATION_JSON).content(examen(libelle, debut, fin)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("EXAMEN"))
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(reponse, "$.idEvenement"));
    }

    private UUID enregistrerApprenti() {
        UUID id = UUID.randomUUID();
        Ecole ecole = ecoleRepository.save(new Ecole("École " + id, null));
        Apprenti apprenti = new Apprenti();
        apprenti.setIdApprenti(id);
        apprenti.setNom("Martin");
        apprenti.setPrenom("Camille");
        apprenti.setEmail(id + "@sigl.local");
        apprenti.setFormation("SIGL");
        apprenti.setEcole(ecole);
        apprenti.setDateDebutContrat(LocalDate.of(2026, 9, 1));
        apprenti.setDateFinContrat(LocalDate.of(2027, 8, 31));
        apprentiRepository.saveAndFlush(apprenti);
        return id;
    }

    private void simulerJeton(String valeur, UUID sujet, String role) {
        Jwt jeton = Jwt.withTokenValue(valeur)
                .header("alg", "RS256")
                .subject(sujet.toString())
                .claim("realm_access", Map.of("roles", List.of(role)))
                .build();
        when(decodeurJwt.decode(valeur)).thenReturn(jeton);
    }

    private static String examen(String libelle, String debut, String fin) {
        return """
                {"libelle":"%s", "dateDebut":"%s", "dateFin":"%s"}
                """.formatted(libelle, debut, fin);
    }
}
