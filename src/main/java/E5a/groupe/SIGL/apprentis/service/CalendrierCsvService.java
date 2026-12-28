package E5a.groupe.SIGL.apprentis.service;

import E5a.groupe.SIGL.apprentis.model.TypeEvenement;
import E5a.groupe.SIGL.apprentis.service.AnalyseCalendrier.ErreurImport;
import E5a.groupe.SIGL.apprentis.service.AnalyseCalendrier.PeriodeImportee;
import org.apache.commons.csv.CSVException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Service
public class CalendrierCsvService {

    private static final List<String> ENTETE = List.of("type", "libelle", "dateDebut", "dateFin");
    private static final int LONGUEUR_MAX_LIBELLE = 255;
    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setDelimiter(';')
            .setTrim(true)
            .get();

    // L'analyse prépare l'aperçu. L'enregistrement relève de la confirmation de l'import.
    public AnalyseCalendrier analyser(Reader contenu) throws IOException {
        List<PeriodeImportee> periodes = new ArrayList<>();
        List<ErreurImport> erreurs = new ArrayList<>();

        try (BufferedReader lecteur = new BufferedReader(contenu)) {
            // Certains tableurs ajoutent un marqueur UTF-8 au début du fichier.
            lecteur.mark(1);
            if (lecteur.read() != '\uFEFF') {
                lecteur.reset();
            }

            try (CSVParser csv = FORMAT.parse(lecteur)) {
                Iterator<CSVRecord> lignes = csv.iterator();
                try {
                    if (!lignes.hasNext() || !lignes.next().toList().equals(ENTETE)) {
                        long numero = Math.max(1, csv.getCurrentLineNumber());
                        return new AnalyseCalendrier(List.of(), List.of(
                                new ErreurImport(numero, "En-tête attendu : " + String.join(";", ENTETE))));
                    }

                    while (lignes.hasNext()) {
                        CSVRecord ligne = lignes.next();
                        long numero = csv.getCurrentLineNumber();
                        try {
                            periodes.add(lirePeriode(ligne, numero));
                        } catch (IllegalArgumentException exception) {
                            erreurs.add(new ErreurImport(numero, exception.getMessage()));
                        }
                    }
                } catch (UncheckedIOException exception) {
                    if (!(exception.getCause() instanceof CSVException)) {
                        throw exception.getCause();
                    }
                    long numero = Math.max(1, csv.getCurrentLineNumber());
                    erreurs.add(new ErreurImport(numero, "Structure CSV invalide"));
                }
            }
        }

        if (periodes.isEmpty() && erreurs.isEmpty()) {
            erreurs.add(new ErreurImport(1, "Le CSV doit contenir au moins une période"));
        }
        return new AnalyseCalendrier(periodes, erreurs);
    }

    private static PeriodeImportee lirePeriode(CSVRecord ligne, long numero) {
        if (ligne.size() != ENTETE.size()) {
            throw new IllegalArgumentException("La ligne doit contenir quatre colonnes");
        }

        TypeEvenement type;
        try {
            type = TypeEvenement.valueOf(ligne.get(0));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Le type doit être COURS, EXAMEN ou PERIODE_ENTREPRISE", exception);
        }

        String libelle = ligne.get(1);
        if (libelle.length() > LONGUEUR_MAX_LIBELLE) {
            throw new IllegalArgumentException("Le libellé est limité à 255 caractères");
        }

        LocalDate debut;
        LocalDate fin;
        try {
            debut = LocalDate.parse(ligne.get(2));
            fin = LocalDate.parse(ligne.get(3));
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Les dates doivent être valides et au format AAAA-MM-JJ", exception);
        }

        if (debut.isAfter(fin)) {
            throw new IllegalArgumentException("Le début doit être antérieur ou égal à la fin");
        }

        return new PeriodeImportee(numero, type, libelle.isEmpty() ? null : libelle, debut, fin);
    }
}
