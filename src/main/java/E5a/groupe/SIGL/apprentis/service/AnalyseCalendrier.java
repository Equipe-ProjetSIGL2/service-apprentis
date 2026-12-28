package E5a.groupe.SIGL.apprentis.service;

import E5a.groupe.SIGL.apprentis.model.TypeEvenement;

import java.time.LocalDate;
import java.util.List;

public record AnalyseCalendrier(List<PeriodeImportee> periodes, List<ErreurImport> erreurs) {
    public AnalyseCalendrier {
        periodes = List.copyOf(periodes);
        erreurs = List.copyOf(erreurs);
    }

    public record PeriodeImportee(
            long ligne, TypeEvenement type, String libelle, LocalDate dateDebut, LocalDate dateFin) {
    }

    public record ErreurImport(long ligne, String message) {
    }
}
