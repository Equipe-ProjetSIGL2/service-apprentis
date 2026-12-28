package E5a.groupe.SIGL.apprentis.controller;

import E5a.groupe.SIGL.apprentis.model.EvenementCalendrier;
import E5a.groupe.SIGL.apprentis.model.TypeEvenement;
import E5a.groupe.SIGL.apprentis.service.CalendrierService;
import E5a.groupe.SIGL.apprentis.service.CalendrierService.ApprentiIntrouvableException;
import E5a.groupe.SIGL.apprentis.service.CalendrierService.ExamenEnConflitException;
import E5a.groupe.SIGL.apprentis.service.CalendrierService.ExamenIntrouvableException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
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

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/apprentis/{id}")
public class CalendrierController {

    private final CalendrierService calendrierService;

    public CalendrierController(CalendrierService calendrierService) {
        this.calendrierService = calendrierService;
    }

    @GetMapping("/calendrier")
    public List<EvenementCalendrierResponse> listerEvenements(
            @PathVariable("id") UUID idApprenti,
            @RequestParam("debut") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate debut,
            @RequestParam("fin") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fin) {
        return calendrierService.listerEvenements(idApprenti, debut, fin).stream()
                .map(CalendrierController::versReponse)
                .toList();
    }

    @PostMapping("/examens")
    @ResponseStatus(HttpStatus.CREATED)
    public EvenementCalendrierResponse creerExamen(
            @PathVariable("id") UUID idApprenti,
            @Valid @RequestBody ExamenRequest demande) {
        EvenementCalendrier examen = calendrierService.creerExamen(
                idApprenti, demande.libelle(), demande.dateDebut(), demande.dateFin());
        return versReponse(examen);
    }

    @PutMapping("/examens/{idExamen}")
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

    @ExceptionHandler(ExamenEnConflitException.class)
    public ProblemDetail gererExamenEnConflit(ExamenEnConflitException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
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

    public record EvenementCalendrierResponse(
            UUID idEvenement,
            TypeEvenement type,
            String libelle,
            LocalDate dateDebut,
            LocalDate dateFin) {
    }
}
