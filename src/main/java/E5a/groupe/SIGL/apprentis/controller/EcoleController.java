package E5a.groupe.SIGL.apprentis.controller;

import E5a.groupe.SIGL.apprentis.model.Ecole;
import E5a.groupe.SIGL.apprentis.service.EcoleService;
import E5a.groupe.SIGL.apprentis.service.EcoleService.NomEcoleDejaUtiliseException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/ecoles")
public class EcoleController {

    private final EcoleService ecoleService;

    public EcoleController(EcoleService ecoleService) {
        this.ecoleService = ecoleService;
    }

    @GetMapping
    public List<EcoleResponse> lister() {
        return ecoleService.lister().stream()
                .map(EcoleController::versReponse)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EcoleResponse creer(@Valid @RequestBody EcoleCreationRequest demande) {
        Ecole ecole = ecoleService.creer(demande.nom(), demande.adresse());
        return versReponse(ecole);
    }

    @ExceptionHandler(NomEcoleDejaUtiliseException.class)
    public ProblemDetail gererNomDejaUtilise(NomEcoleDejaUtiliseException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail gererErreurIntegrite(DataIntegrityViolationException exception) {
        // En cas de créations concurrentes, PostgreSQL peut signaler le doublon à l'insertion.
        if (exception.getMostSpecificCause() instanceof SQLException cause
                && "23505".equals(cause.getSQLState())) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Une école avec ces données existe déjà");
        }
        throw exception;
    }

    private static EcoleResponse versReponse(Ecole ecole) {
        return new EcoleResponse(ecole.getIdEcole(), ecole.getNom(), ecole.getAdresse());
    }

    public record EcoleCreationRequest(@NotBlank @Size(max = 150) String nom, @Size(max = 255) String adresse) {
    }

    // Ce type définit les champs exposés dans la réponse HTTP.
    public record EcoleResponse(UUID idEcole, String nom, String adresse) {
    }
}
