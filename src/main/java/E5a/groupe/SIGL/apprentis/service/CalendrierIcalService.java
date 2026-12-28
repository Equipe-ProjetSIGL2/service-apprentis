package E5a.groupe.SIGL.apprentis.service;

import E5a.groupe.SIGL.apprentis.model.TypeEvenement;
import E5a.groupe.SIGL.apprentis.service.AnalyseCalendrier.ErreurImport;
import E5a.groupe.SIGL.apprentis.service.AnalyseCalendrier.PeriodeImportee;
import net.fortuna.ical4j.data.CalendarBuilder;
import net.fortuna.ical4j.data.ParserException;
import net.fortuna.ical4j.model.Calendar;
import net.fortuna.ical4j.model.Component;
import net.fortuna.ical4j.model.Property;
import net.fortuna.ical4j.model.component.VEvent;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

@Service
public class CalendrierIcalService {

    private static final ZoneId FUSEAU_CALENDRIER = ZoneId.of("Europe/Paris");

    public AnalyseCalendrier analyser(Reader contenu, TypeEvenement typeParDefaut) throws IOException {
        List<String> lignes = new ArrayList<>();
        try (BufferedReader lecteur = new BufferedReader(contenu)) {
            String ligne;
            while ((ligne = lecteur.readLine()) != null) {
                if (lignes.isEmpty() && ligne.startsWith("\uFEFF")) {
                    ligne = ligne.substring(1);
                }
                lignes.add(ligne);
            }
        }

        List<Long> lignesEvenements = new ArrayList<>();
        int debutsCalendrier = 0;
        int finsCalendrier = 0;
        for (int index = 0; index < lignes.size(); index++) {
            String ligne = lignes.get(index);
            if ("BEGIN:VEVENT".equalsIgnoreCase(ligne)) {
                lignesEvenements.add(index + 1L);
            } else if ("BEGIN:VCALENDAR".equalsIgnoreCase(ligne)) {
                debutsCalendrier++;
            } else if ("END:VCALENDAR".equalsIgnoreCase(ligne)) {
                finsCalendrier++;
            }
        }

        if (debutsCalendrier != 1 || finsCalendrier != 1) {
            return erreur(1, "Le fichier doit contenir un calendrier iCal complet");
        }

        Calendar calendrier;
        try {
            calendrier = new CalendarBuilder().build(new StringReader(String.join("\r\n", lignes) + "\r\n"));
        } catch (ParserException exception) {
            return erreur(Math.max(1, exception.getLineNo()), "Structure iCal invalide");
        }

        List<VEvent> evenements = calendrier.getComponents(Component.VEVENT);
        if (evenements.size() != lignesEvenements.size()) {
            return erreur(1, "Le fichier iCal contient une structure d'événements invalide");
        }

        List<PeriodeImportee> periodes = new ArrayList<>();
        List<ErreurImport> erreurs = new ArrayList<>();
        for (int index = 0; index < evenements.size(); index++) {
            VEvent evenement = evenements.get(index);
            long ligne = lignesEvenements.get(index);
            if (evenement.getStatus() != null && "CANCELLED".equals(evenement.getStatus().getValue())) {
                continue;
            }
            try {
                periodes.add(lirePeriode(evenement, ligne, typeParDefaut));
            } catch (IllegalArgumentException exception) {
                erreurs.add(new ErreurImport(ligne, exception.getMessage()));
            } catch (DateTimeException exception) {
                erreurs.add(new ErreurImport(ligne, "Les dates ou la durée de l'événement sont invalides"));
            }
        }

        if (periodes.isEmpty() && erreurs.isEmpty()) {
            return erreur(1, "Le fichier iCal doit contenir au moins un événement à importer");
        }
        return new AnalyseCalendrier(periodes, erreurs);
    }

    private static PeriodeImportee lirePeriode(VEvent evenement, long ligne, TypeEvenement typeParDefaut) {
        if (!evenement.getProperties(Property.RRULE, Property.RDATE, Property.EXDATE, Property.RECURRENCE_ID)
                .isEmpty()) {
            throw new IllegalArgumentException("Exporte les événements récurrents en occurrences individuelles");
        }

        var dateDebut = evenement.getDateTimeStart();
        if (dateDebut == null || dateDebut.getDate() == null) {
            throw new IllegalArgumentException("La propriété DTSTART est obligatoire");
        }

        Temporal debut = dateDebut.getDate();
        var dateFin = evenement.getDateTimeEnd();
        var duree = evenement.getDuration();
        if (dateFin != null && duree != null) {
            throw new IllegalArgumentException("L'événement doit utiliser soit DTEND, soit DURATION");
        }
        Temporal finExclusive = dateFin == null ? null : dateFin.getDate();
        if (duree != null) {
            finExclusive = debut.plus(duree.getDuration());
        }

        Bornes bornes = convertirBornes(debut, finExclusive);
        TypeEvenement type = lireType(evenement, typeParDefaut);
        var resume = evenement.getSummary();
        String libelle = resume == null ? null : resume.getValue().strip();
        if (libelle != null && libelle.length() > 255) {
            throw new IllegalArgumentException("Le libellé est limité à 255 caractères");
        }

        return new PeriodeImportee(ligne, type, libelle == null || libelle.isEmpty() ? null : libelle,
                bornes.debut(), bornes.fin());
    }

    private static TypeEvenement lireType(VEvent evenement, TypeEvenement typeParDefaut) {
        EnumSet<TypeEvenement> types = EnumSet.noneOf(TypeEvenement.class);
        for (var categories : evenement.getCategories()) {
            for (String categorie : categories.getCategories().getTexts()) {
                String code = categorie.strip().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
                for (TypeEvenement type : TypeEvenement.values()) {
                    if (type.name().equals(code)) {
                        types.add(type);
                    }
                }
            }
        }

        if (types.size() > 1) {
            throw new IllegalArgumentException("L'événement porte plusieurs catégories de calendrier incompatibles");
        }
        if (!types.isEmpty()) {
            return types.iterator().next();
        }
        if (typeParDefaut != null) {
            return typeParDefaut;
        }
        throw new IllegalArgumentException("Indique une catégorie COURS, EXAMEN ou PERIODE_ENTREPRISE, ou un type par défaut");
    }

    private static Bornes convertirBornes(Temporal debut, Temporal finExclusive) {
        if (debut instanceof LocalDate jourDebut) {
            if (finExclusive == null) {
                return new Bornes(jourDebut, jourDebut);
            }
            if (!(finExclusive instanceof LocalDate jourFin) || !jourFin.isAfter(jourDebut)) {
                throw new IllegalArgumentException("La fin d'un événement sur la journée doit être une date postérieure");
            }
            // iCal exclut le jour DTEND, alors que le calendrier SIGL inclut sa date de fin.
            return new Bornes(jourDebut, jourFin.minusDays(1));
        }

        ZonedDateTime debutLocal = dansFuseauCalendrier(debut);
        if (finExclusive == null) {
            return new Bornes(debutLocal.toLocalDate(), debutLocal.toLocalDate());
        }
        ZonedDateTime finLocale = dansFuseauCalendrier(finExclusive);
        if (!finLocale.isAfter(debutLocal)) {
            throw new IllegalArgumentException("La fin de l'événement doit être postérieure au début");
        }
        return new Bornes(debutLocal.toLocalDate(), finLocale.minusNanos(1).toLocalDate());
    }

    private static ZonedDateTime dansFuseauCalendrier(Temporal date) {
        return switch (date) {
            case ZonedDateTime valeur -> valeur.withZoneSameInstant(FUSEAU_CALENDRIER);
            case OffsetDateTime valeur -> valeur.atZoneSameInstant(FUSEAU_CALENDRIER);
            case Instant valeur -> valeur.atZone(FUSEAU_CALENDRIER);
            case LocalDateTime valeur -> valeur.atZone(FUSEAU_CALENDRIER);
            default -> throw new IllegalArgumentException("Le début et la fin doivent utiliser le même type de date");
        };
    }

    private static AnalyseCalendrier erreur(long ligne, String message) {
        return new AnalyseCalendrier(List.of(), List.of(new ErreurImport(ligne, message)));
    }

    private record Bornes(LocalDate debut, LocalDate fin) {
    }
}
