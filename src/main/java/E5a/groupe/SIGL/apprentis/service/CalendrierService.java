package E5a.groupe.SIGL.apprentis.service;

import E5a.groupe.SIGL.apprentis.model.Apprenti;
import E5a.groupe.SIGL.apprentis.model.EvenementCalendrier;
import E5a.groupe.SIGL.apprentis.model.TypeEvenement;
import E5a.groupe.SIGL.apprentis.repository.ApprentiRepository;
import E5a.groupe.SIGL.apprentis.repository.CalendrierRepository;
import E5a.groupe.SIGL.apprentis.service.AnalyseCalendrier.ErreurImport;
import E5a.groupe.SIGL.apprentis.service.AnalyseCalendrier.PeriodeImportee;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
        verifierApprentiExiste(idApprenti);

        return calendrierRepository.rechercherParPeriode(idApprenti, debut, fin);
    }

    @Transactional(readOnly = true)
    public AnalyseCalendrier previsualiserImport(UUID idApprenti, AnalyseCalendrier analyse) {
        verifierIdentifiant(idApprenti);
        verifierApprentiExiste(idApprenti);
        return verifierPeriodesDuFichier(analyse);
    }

    @Transactional
    public ResultatImport importerCalendrier(UUID idApprenti, AnalyseCalendrier analyse, ModeImport mode) {
        verifierIdentifiant(idApprenti);
        if (mode == null) {
            throw new IllegalArgumentException("Le mode d'import est obligatoire");
        }

        Apprenti apprenti = verrouillerApprenti(idApprenti);
        AnalyseCalendrier analyseVerifiee = verifierPeriodesDuFichier(analyse);
        if (!analyseVerifiee.erreurs().isEmpty()) {
            return new ResultatImport(0, 0, analyseVerifiee.erreurs());
        }

        Map<ContenuPeriode, PeriodeImportee> aAjouter = new LinkedHashMap<>();
        for (PeriodeImportee periode : analyseVerifiee.periodes()) {
            aAjouter.putIfAbsent(ContenuPeriode.depuis(periode), periode);
        }

        List<EvenementCalendrier> existants =
                calendrierRepository.findByApprenti_IdApprentiOrderByDateDebutAscIdEvenementAsc(idApprenti);
        List<EvenementCalendrier> aSupprimer = new ArrayList<>();
        for (EvenementCalendrier evenement : existants) {
            // Une période identique conserve sa ligne et son UUID, même lors d'un remplacement.
            PeriodeImportee periodeIdentique = aAjouter.remove(ContenuPeriode.depuis(evenement));
            if (periodeIdentique == null && mode == ModeImport.REMPLACER) {
                aSupprimer.add(evenement);
            }
        }

        if (mode == ModeImport.FUSIONNER) {
            List<ErreurImport> conflits = chercherConflitsAvecCalendrier(aAjouter.values(), existants);
            if (!conflits.isEmpty()) {
                return new ResultatImport(0, 0, conflits);
            }
        }

        List<EvenementCalendrier> nouveauxEvenements = aAjouter.values().stream()
                .map(periode -> new EvenementCalendrier(
                        apprenti, periode.type(), periode.libelle(), periode.dateDebut(), periode.dateFin()))
                .toList();
        calendrierRepository.deleteAll(aSupprimer);
        calendrierRepository.saveAll(nouveauxEvenements);
        return new ResultatImport(nouveauxEvenements.size(), aSupprimer.size(), List.of());
    }

    private static AnalyseCalendrier verifierPeriodesDuFichier(AnalyseCalendrier analyse) {
        List<ErreurImport> erreurs = new ArrayList<>(analyse.erreurs());
        if (analyse.periodes().isEmpty() && erreurs.isEmpty()) {
            erreurs.add(new ErreurImport(1, "Le fichier doit contenir au moins une période"));
        }

        List<PeriodeImportee> periodesTriees = analyse.periodes().stream()
                .sorted(Comparator.comparing(PeriodeImportee::dateDebut).thenComparingLong(PeriodeImportee::ligne))
                .toList();

        // Après le tri par début, la fin la plus tardive de chaque type suffit pour détecter un conflit.
        EnumMap<TypeEvenement, PeriodeImportee> finsParType = new EnumMap<>(TypeEvenement.class);
        for (PeriodeImportee periode : periodesTriees) {
            PeriodeImportee autre = finsParType.get(typeIncompatible(periode.type()));
            if (autre != null && !autre.dateFin().isBefore(periode.dateDebut())) {
                erreurs.add(new ErreurImport(periode.ligne(), "Chevauchement avec la ligne %d (%s au %s)"
                        .formatted(autre.ligne(), autre.dateDebut(), autre.dateFin())));
            }
            finsParType.merge(periode.type(), periode,
                    (precedente, nouvelle) -> nouvelle.dateFin().isAfter(precedente.dateFin()) ? nouvelle : precedente);
        }

        erreurs.sort(Comparator.comparingLong(ErreurImport::ligne));
        return new AnalyseCalendrier(analyse.periodes(), erreurs);
    }

    private static List<ErreurImport> chercherConflitsAvecCalendrier(
            Collection<PeriodeImportee> periodes, List<EvenementCalendrier> existants) {
        List<ErreurImport> erreurs = new ArrayList<>();
        for (PeriodeImportee periode : periodes) {
            TypeEvenement typeEnConflit = typeIncompatible(periode.type());
            existants.stream()
                    .filter(evenement -> evenement.getType() == typeEnConflit
                            && !evenement.getDateDebut().isAfter(periode.dateFin())
                            && !evenement.getDateFin().isBefore(periode.dateDebut()))
                    .findFirst()
                    .ifPresent(evenement -> erreurs.add(new ErreurImport(periode.ligne(),
                            "Chevauchement avec une période existante de type %s (%s au %s)"
                                    .formatted(evenement.getType(), evenement.getDateDebut(), evenement.getDateFin()))));
        }
        return erreurs;
    }

    private static TypeEvenement typeIncompatible(TypeEvenement type) {
        return switch (type) {
            case COURS -> TypeEvenement.PERIODE_ENTREPRISE;
            case PERIODE_ENTREPRISE -> TypeEvenement.COURS;
            case EXAMEN -> TypeEvenement.EXAMEN;
        };
    }

    @Transactional
    public EvenementCalendrier creerPeriodeAlternance(
            UUID idApprenti, TypeEvenement type, String libelle, LocalDate debut, LocalDate fin) {
        verifierDemande(idApprenti, debut, fin);
        if (type == null || type == TypeEvenement.EXAMEN) {
            throw new IllegalArgumentException("Le type doit être COURS ou PERIODE_ENTREPRISE");
        }

        Apprenti apprenti = verrouillerApprenti(idApprenti);
        String libelleNormalise = libelle == null || libelle.isBlank() ? null : libelle.strip();
        ContenuPeriode contenu = new ContenuPeriode(type, libelleNormalise, debut, fin);
        TypeEvenement typeEnConflit = typeIncompatible(type);

        for (EvenementCalendrier evenement : calendrierRepository.rechercherParPeriode(idApprenti, debut, fin)) {
            if (evenement.getType() == typeEnConflit) {
                throw new PeriodeAlternanceEnConflitException(
                        "Cette période chevauche une période de type %s (%s au %s)"
                                .formatted(evenement.getType(), evenement.getDateDebut(), evenement.getDateFin()));
            }
            if (ContenuPeriode.depuis(evenement).equals(contenu)) {
                throw new PeriodeAlternanceEnConflitException("Cette période est déjà enregistrée");
            }
        }

        EvenementCalendrier periode = new EvenementCalendrier(apprenti, type, libelleNormalise, debut, fin);
        return calendrierRepository.save(periode);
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
        // Les écritures du calendrier utilisent toutes le même verrou pour cet apprenti.
        return apprentiRepository.trouverParIdPourModification(idApprenti)
                .orElseThrow(() -> new ApprentiIntrouvableException(idApprenti));
    }

    private void verifierApprentiExiste(UUID idApprenti) {
        if (!apprentiRepository.existsById(idApprenti)) {
            throw new ApprentiIntrouvableException(idApprenti);
        }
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
        verifierIdentifiant(idApprenti);

        if (debut == null || fin == null || debut.isAfter(fin)) {
            throw new IllegalArgumentException(
                    "Les dates sont obligatoires et le début doit être antérieur ou égal à la fin");
        }
    }

    private static void verifierIdentifiant(UUID idApprenti) {
        if (idApprenti == null) {
            throw new IllegalArgumentException("L'identifiant de l'apprenti est obligatoire");
        }
    }

    public enum ModeImport {
        FUSIONNER,
        REMPLACER
    }

    public record ResultatImport(int periodesAjoutees, int periodesSupprimees, List<ErreurImport> erreurs) {
        public ResultatImport {
            erreurs = List.copyOf(erreurs);
        }
    }

    private record ContenuPeriode(TypeEvenement type, String libelle, LocalDate dateDebut, LocalDate dateFin) {
        private static ContenuPeriode depuis(PeriodeImportee periode) {
            return new ContenuPeriode(periode.type(), periode.libelle(), periode.dateDebut(), periode.dateFin());
        }

        private static ContenuPeriode depuis(EvenementCalendrier evenement) {
            return new ContenuPeriode(
                    evenement.getType(), evenement.getLibelle(), evenement.getDateDebut(), evenement.getDateFin());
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

    public static class PeriodeAlternanceEnConflitException extends RuntimeException {
        public PeriodeAlternanceEnConflitException(String message) {
            super(message);
        }
    }

    public static class ExamenIntrouvableException extends RuntimeException {
        public ExamenIntrouvableException(UUID idExamen) {
            super("Examen introuvable pour cet apprenti : " + idExamen);
        }
    }
}
