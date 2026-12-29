package E5a.groupe.SIGL.apprentis.controller;

import E5a.groupe.SIGL.apprentis.model.EvenementCalendrier;
import E5a.groupe.SIGL.apprentis.model.TypeEvenement;
import E5a.groupe.SIGL.apprentis.service.AnalyseCalendrier;
import E5a.groupe.SIGL.apprentis.service.CalendrierCsvService;
import E5a.groupe.SIGL.apprentis.service.CalendrierIcalService;
import E5a.groupe.SIGL.apprentis.service.CalendrierService;
import E5a.groupe.SIGL.apprentis.service.CalendrierService.ApprentiIntrouvableException;
import E5a.groupe.SIGL.apprentis.service.CalendrierService.ExamenEnConflitException;
import E5a.groupe.SIGL.apprentis.service.CalendrierService.ExamenIntrouvableException;
import E5a.groupe.SIGL.apprentis.service.CalendrierService.ModeImport;
import E5a.groupe.SIGL.apprentis.service.CalendrierService.PeriodeAlternanceEnConflitException;
import E5a.groupe.SIGL.apprentis.service.CalendrierService.ResultatImport;
import E5a.groupe.SIGL.apprentis.service.EmploiDuTempsService;
import E5a.groupe.SIGL.apprentis.service.EmploiDuTempsService.EmploiDuTemps;
import E5a.groupe.SIGL.apprentis.service.EmploiDuTempsService.EntreeEmploiDuTemps;
import E5a.groupe.SIGL.apprentis.service.EmploiDuTempsService.SourceEmploiDuTempsIndisponibleException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/apprentis")
public class CalendrierController {

    private final CalendrierService calendrierService;
    private final CalendrierCsvService calendrierCsvService;
    private final CalendrierIcalService calendrierIcalService;
    private final EmploiDuTempsService emploiDuTempsService;

    public CalendrierController(
            CalendrierService calendrierService,
            CalendrierCsvService calendrierCsvService,
            CalendrierIcalService calendrierIcalService,
            EmploiDuTempsService emploiDuTempsService) {
        this.calendrierService = calendrierService;
        this.calendrierCsvService = calendrierCsvService;
        this.calendrierIcalService = calendrierIcalService;
        this.emploiDuTempsService = emploiDuTempsService;
    }

    @GetMapping("/{id}/calendrier")
    public List<EvenementCalendrierResponse> listerEvenements(
            @PathVariable("id") UUID idApprenti,
            @RequestParam("debut") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate debut,
            @RequestParam("fin") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fin) {
        return lireCalendrier(idApprenti, debut, fin);
    }

    @GetMapping("/me/emploi-du-temps")
    public ResponseEntity<List<EntreeEmploiDuTemps>> monEmploiDuTemps(
            @AuthenticationPrincipal Jwt jeton,
            @RequestParam("debut") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate debut,
            @RequestParam("fin") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fin) {
        EmploiDuTemps emploiDuTemps = emploiDuTempsService.consulter(
                idApprentiConnecte(jeton), debut, fin, jeton.getTokenValue());
        ResponseEntity.BodyBuilder reponse = ResponseEntity.ok();
        if (!emploiDuTemps.sourcesNonConfigurees().isEmpty()) {
            reponse.header("X-Emploi-Du-Temps-Incomplet", String.join(",", emploiDuTemps.sourcesNonConfigurees()));
        }
        return reponse.body(emploiDuTemps.entrees());
    }

    @PostMapping(path = "/{id}/calendrier/import/apercu", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AnalyseCalendrier> previsualiserImport(
            @PathVariable("id") UUID idApprenti,
            @RequestParam("fichier") MultipartFile fichier,
            @RequestParam(name = "typeParDefaut", required = false) TypeEvenement typeParDefaut) {
        AnalyseCalendrier apercu = calendrierService.previsualiserImport(
                idApprenti, lireFichier(fichier, typeParDefaut));
        if (!apercu.erreurs().isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(apercu);
        }
        return ResponseEntity.ok(apercu);
    }

    @PostMapping(path = "/{id}/calendrier/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResultatImport> importerCalendrier(
            @PathVariable("id") UUID idApprenti,
            @RequestParam("fichier") MultipartFile fichier,
            @RequestParam("mode") ModeImport mode,
            @RequestParam(name = "typeParDefaut", required = false) TypeEvenement typeParDefaut) {
        ResultatImport resultat = calendrierService.importerCalendrier(
                idApprenti, lireFichier(fichier, typeParDefaut), mode);
        if (!resultat.erreurs().isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(resultat);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(resultat);
    }

    private AnalyseCalendrier lireFichier(MultipartFile fichier, TypeEvenement typeParDefaut) {
        if (fichier.isEmpty()) {
            throw new IllegalArgumentException("Le fichier de calendrier est vide");
        }

        String nom = fichier.getOriginalFilename();
        boolean iCal = (nom != null && nom.toLowerCase(Locale.ROOT).endsWith(".ics"))
                || "text/calendar".equalsIgnoreCase(fichier.getContentType());
        try (InputStreamReader lecteur = new InputStreamReader(
                fichier.getInputStream(), StandardCharsets.UTF_8.newDecoder())) {
            if (iCal) {
                return calendrierIcalService.analyser(lecteur, typeParDefaut);
            }
            return calendrierCsvService.analyser(lecteur);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Le fichier de calendrier doit être lisible et encodé en UTF-8", exception);
        }
    }

    @PostMapping("/{id}/calendrier/periodes")
    @ResponseStatus(HttpStatus.CREATED)
    public EvenementCalendrierResponse creerPeriodeAlternance(
            @PathVariable("id") UUID idApprenti,
            @Valid @RequestBody PeriodeAlternanceRequest demande) {
        EvenementCalendrier periode = calendrierService.creerPeriodeAlternance(
                idApprenti, demande.type(), demande.libelle(), demande.dateDebut(), demande.dateFin());
        return versReponse(periode);
    }

    @PostMapping("/{id}/examens")
    @ResponseStatus(HttpStatus.CREATED)
    public EvenementCalendrierResponse creerExamen(
            @PathVariable("id") UUID idApprenti,
            @Valid @RequestBody ExamenRequest demande) {
        EvenementCalendrier examen = calendrierService.creerExamen(
                idApprenti, demande.libelle(), demande.dateDebut(), demande.dateFin());
        return versReponse(examen);
    }

    @PutMapping("/{id}/examens/{idExamen}")
    public EvenementCalendrierResponse modifierExamen(
            @PathVariable("id") UUID idApprenti,
            @PathVariable("idExamen") UUID idExamen,
            @Valid @RequestBody ExamenRequest demande) {
        EvenementCalendrier examen = calendrierService.modifierExamen(
                idApprenti, idExamen, demande.libelle(), demande.dateDebut(), demande.dateFin());
        return versReponse(examen);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail gererDemandeInvalide(IllegalArgumentException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler({ApprentiIntrouvableException.class, ExamenIntrouvableException.class})
    public ProblemDetail gererRessourceIntrouvable(RuntimeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler({ExamenEnConflitException.class, PeriodeAlternanceEnConflitException.class})
    public ProblemDetail gererConflitCalendrier(RuntimeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(SourceEmploiDuTempsIndisponibleException.class)
    public ProblemDetail gererEmploiDuTempsIndisponible(SourceEmploiDuTempsIndisponibleException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
    }

    private List<EvenementCalendrierResponse> lireCalendrier(UUID idApprenti, LocalDate debut, LocalDate fin) {
        return calendrierService.listerEvenements(idApprenti, debut, fin).stream()
                .map(CalendrierController::versReponse)
                .toList();
    }

    private static UUID idApprentiConnecte(Jwt jeton) {
        if (jeton == null || jeton.getSubject() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "L'identité de l'apprenti est requise");
        }

        try {
            return UUID.fromString(jeton.getSubject());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "L'identité de l'apprenti doit être un UUID", exception);
        }
    }

    private static EvenementCalendrierResponse versReponse(EvenementCalendrier evenement) {
        return new EvenementCalendrierResponse(
                evenement.getIdEvenement(),
                evenement.getType(),
                evenement.getLibelle(),
                evenement.getDateDebut(),
                evenement.getDateFin());
    }

    public record ExamenRequest(
            @Size(max = 255) String libelle,
            @NotNull LocalDate dateDebut,
            @NotNull LocalDate dateFin) {
    }

    public record PeriodeAlternanceRequest(
            @NotNull TypeEvenement type,
            @Size(max = 255) String libelle,
            @NotNull LocalDate dateDebut,
            @NotNull LocalDate dateFin) {
    }

    public record EvenementCalendrierResponse(
            UUID idEvenement,
            TypeEvenement type,
            String libelle,
            LocalDate dateDebut,
            LocalDate dateFin) {
    }
}
