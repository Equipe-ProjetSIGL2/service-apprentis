package E5a.groupe.SIGL.apprentis.service;

import E5a.groupe.SIGL.apprentis.model.Apprenti;
import E5a.groupe.SIGL.apprentis.model.EvenementCalendrier;
import E5a.groupe.SIGL.apprentis.model.TypeEvenement;
import E5a.groupe.SIGL.apprentis.repository.ApprentiRepository;
import E5a.groupe.SIGL.apprentis.repository.CalendrierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class CalendrierService {

    private final ApprentiRepository apprentiRepository;
    private final CalendrierRepository calendrierRepository;

    public CalendrierService(ApprentiRepository apprentiRepository, CalendrierRepository calendrierRepository) {
        this.apprentiRepository = apprentiRepository;
        this.calendrierRepository = calendrierRepository;
    }

    @Transactional(readOnly = true)
    public List<EvenementCalendrier> listerEvenements(UUID idApprenti, LocalDate debut, LocalDate fin) {
        verifierDemande(idApprenti, debut, fin);

        // Un apprenti existant peut avoir un calendrier vide sur la période demandée.
        if (!apprentiRepository.existsById(idApprenti)) {
            throw new ApprentiIntrouvableException(idApprenti);
        }

        return calendrierRepository.rechercherParPeriode(idApprenti, debut, fin);
    }

    @Transactional
    public EvenementCalendrier creerExamen(UUID idApprenti, String libelle, LocalDate debut, LocalDate fin) {
        verifierDemande(idApprenti, debut, fin);

        Apprenti apprenti = verrouillerApprenti(idApprenti);
        verifierConflitExamen(idApprenti, debut, fin, null);

        EvenementCalendrier examen = new EvenementCalendrier(apprenti, TypeEvenement.EXAMEN, libelle, debut, fin);
        return calendrierRepository.save(examen);
    }

    @Transactional
    public EvenementCalendrier modifierExamen(
            UUID idApprenti, UUID idExamen, String libelle, LocalDate debut, LocalDate fin) {
        verifierDemande(idApprenti, debut, fin);
        if (idExamen == null) {
            throw new IllegalArgumentException("L'identifiant de l'examen est obligatoire");
        }

        verrouillerApprenti(idApprenti);
        EvenementCalendrier examen = calendrierRepository
                .findByIdEvenementAndApprenti_IdApprentiAndType(idExamen, idApprenti, TypeEvenement.EXAMEN)
                .orElseThrow(() -> new ExamenIntrouvableException(idExamen));
        verifierConflitExamen(idApprenti, debut, fin, idExamen);

        examen.modifierDetails(libelle, debut, fin);
        return examen;
    }

    private Apprenti verrouillerApprenti(UUID idApprenti) {
        // La même ligne est verrouillée lors de la création et de la modification.
        return apprentiRepository.trouverParIdPourModification(idApprenti)
                .orElseThrow(() -> new ApprentiIntrouvableException(idApprenti));
    }

    private void verifierConflitExamen(UUID idApprenti, LocalDate debut, LocalDate fin, UUID idExamenActuel) {
        boolean examenEnConflit = calendrierRepository.rechercherParPeriode(idApprenti, debut, fin).stream()
                .anyMatch(evenement -> evenement.getType() == TypeEvenement.EXAMEN
                        && !evenement.getIdEvenement().equals(idExamenActuel));
        if (examenEnConflit) {
            throw new ExamenEnConflitException();
        }
    }

    private static void verifierDemande(UUID idApprenti, LocalDate debut, LocalDate fin) {
        if (idApprenti == null) {
            throw new IllegalArgumentException("L'identifiant de l'apprenti est obligatoire");
        }

        if (debut == null || fin == null || debut.isAfter(fin)) {
            throw new IllegalArgumentException(
                    "Les dates sont obligatoires et le début doit être antérieur ou égal à la fin");
        }
    }

    public static class ApprentiIntrouvableException extends RuntimeException {
        public ApprentiIntrouvableException(UUID idApprenti) {
            super("Apprenti introuvable : " + idApprenti);
        }
    }

    public static class ExamenEnConflitException extends RuntimeException {
        public ExamenEnConflitException() {
            super("Un examen existe déjà sur tout ou partie de cette période");
        }
    }

    public static class ExamenIntrouvableException extends RuntimeException {
        public ExamenIntrouvableException(UUID idExamen) {
            super("Examen introuvable pour cet apprenti : " + idExamen);
        }
    }
}
