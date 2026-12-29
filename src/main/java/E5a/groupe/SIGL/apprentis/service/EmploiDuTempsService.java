package E5a.groupe.SIGL.apprentis.service;

import E5a.groupe.SIGL.apprentis.model.EvenementCalendrier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class EmploiDuTempsService {

    private static final ZoneId FUSEAU_CALENDRIER = ZoneId.of("Europe/Paris");
    private static final ParameterizedTypeReference<List<ReunionDistante>> TYPE_REUNIONS =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<JalonDistant>> TYPE_JALONS =
            new ParameterizedTypeReference<>() {};

    private final CalendrierService calendrierService;
    private final RestClient client;
    private final URI urlReunions;
    private final URI urlJalons;

    @Autowired
    public EmploiDuTempsService(
            CalendrierService calendrierService,
            @Value("${sigl.emploi.reunions.url:}") String urlReunions,
            @Value("${sigl.emploi.jalons.url:}") String urlJalons) {
        this(calendrierService, creerClient(), urlReunions, urlJalons);
    }

    EmploiDuTempsService(CalendrierService calendrierService, RestClient client, String urlReunions, String urlJalons) {
        this.calendrierService = calendrierService;
        this.client = client;
        this.urlReunions = lireAdresse(urlReunions);
        this.urlJalons = lireAdresse(urlJalons);
    }

    public EmploiDuTemps consulter(UUID idApprenti, LocalDate debut, LocalDate fin, String jeton) {
        List<EntreeEmploiDuTemps> entrees = new ArrayList<>();
        for (EvenementCalendrier evenement : calendrierService.listerEvenements(idApprenti, debut, fin)) {
            entrees.add(new EntreeEmploiDuTemps(
                    evenement.getIdEvenement(), evenement.getType().name(), evenement.getLibelle(),
                    evenement.getDateDebut(), evenement.getDateFin(), null, null));
        }

        List<String> sourcesNonConfigurees = new ArrayList<>();
        if (urlReunions == null) {
            sourcesNonConfigurees.add("reunions");
        } else {
            URI adresse = adressePourPeriode(urlReunions, "participantId", idApprenti, debut, fin);
            charger(adresse, jeton, TYPE_REUNIONS, "Réunions").stream()
                    .map(ReunionDistante::versEntree)
                    .filter(entree -> entree.toucheLaPeriode(debut, fin))
                    .forEach(entrees::add);
        }

        if (urlJalons == null) {
            sourcesNonConfigurees.add("jalons");
        } else {
            URI adresse = adressePourPeriode(urlJalons, "apprentiId", idApprenti, debut, fin);
            charger(adresse, jeton, TYPE_JALONS, "Projets").stream()
                    .map(JalonDistant::versEntree)
                    .filter(entree -> entree.toucheLaPeriode(debut, fin))
                    .forEach(entrees::add);
        }

        entrees.sort(Comparator.comparing(EntreeEmploiDuTemps::dateDebut)
                .thenComparing(EntreeEmploiDuTemps::dateHeureDebut, Comparator.nullsFirst(
                        Comparator.comparing(OffsetDateTime::toInstant)))
                .thenComparing(EntreeEmploiDuTemps::idEvenement));
        return new EmploiDuTemps(List.copyOf(entrees), List.copyOf(sourcesNonConfigurees));
    }

    private <T> List<T> charger(URI adresse, String jeton, ParameterizedTypeReference<List<T>> type, String service) {
        List<T> donnees;
        try {
            donnees = client.get()
                    .uri(adresse)
                    .accept(MediaType.APPLICATION_JSON)
                    .headers(entetes -> entetes.setBearerAuth(jeton))
                    .retrieve()
                    .body(type);
        } catch (RestClientException exception) {
            throw new SourceEmploiDuTempsIndisponibleException(service, exception);
        }
        if (donnees == null || donnees.stream().anyMatch(Objects::isNull)) {
            throw new SourceEmploiDuTempsIndisponibleException(service, null);
        }
        return donnees;
    }

    private static URI adressePourPeriode(URI base, String parametre, UUID id, LocalDate debut, LocalDate fin) {
        return UriComponentsBuilder.fromUri(base)
                .queryParam(parametre, id)
                .queryParam("debut", debut)
                .queryParam("fin", fin)
                .build()
                .toUri();
    }

    private static URI lireAdresse(String valeur) {
        if (valeur.isBlank()) {
            return null;
        }

        URI adresse = URI.create(valeur.strip());
        if (adresse.getHost() == null
                || !("http".equalsIgnoreCase(adresse.getScheme()) || "https".equalsIgnoreCase(adresse.getScheme()))
                || adresse.getUserInfo() != null || adresse.getFragment() != null || adresse.getQuery() != null) {
            throw new IllegalArgumentException("L'adresse du service doit être une URL HTTP ou HTTPS sans paramètres");
        }
        return adresse;
    }

    private static RestClient creerClient() {
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory requetes = new JdkClientHttpRequestFactory(http);
        requetes.setReadTimeout(Duration.ofSeconds(2));
        return RestClient.builder().requestFactory(requetes).build();
    }

    public record EmploiDuTemps(List<EntreeEmploiDuTemps> entrees, List<String> sourcesNonConfigurees) {
    }

    public record EntreeEmploiDuTemps(
            UUID idEvenement, String type, String libelle, LocalDate dateDebut, LocalDate dateFin,
            OffsetDateTime dateHeureDebut, OffsetDateTime dateHeureFin) {
        private boolean toucheLaPeriode(LocalDate debut, LocalDate fin) {
            return !dateDebut.isAfter(fin) && !dateFin.isBefore(debut);
        }
    }

    private record ReunionDistante(UUID idReunion, String objet, OffsetDateTime debut, OffsetDateTime fin) {
        private ReunionDistante {
            Objects.requireNonNull(idReunion);
            Objects.requireNonNull(debut);
            if (fin == null || !fin.isAfter(debut)) {
                throw new IllegalArgumentException("Les horaires de la réunion sont invalides");
            }
        }

        private EntreeEmploiDuTemps versEntree() {
            return new EntreeEmploiDuTemps(idReunion, "REUNION", objet,
                    debut.atZoneSameInstant(FUSEAU_CALENDRIER).toLocalDate(),
                    fin.minusNanos(1).atZoneSameInstant(FUSEAU_CALENDRIER).toLocalDate(),
                    debut, fin);
        }
    }

    private record JalonDistant(UUID idJalon, String libelle, LocalDate date) {
        private JalonDistant {
            Objects.requireNonNull(idJalon);
            Objects.requireNonNull(date);
        }

        private EntreeEmploiDuTemps versEntree() {
            return new EntreeEmploiDuTemps(idJalon, "JALON", libelle, date, date, null, null);
        }
    }

    public static class SourceEmploiDuTempsIndisponibleException extends RuntimeException {
        private SourceEmploiDuTempsIndisponibleException(String service, Throwable cause) {
            super("Le service " + service + " ne fournit pas son calendrier actuellement", cause);
        }
    }
}
