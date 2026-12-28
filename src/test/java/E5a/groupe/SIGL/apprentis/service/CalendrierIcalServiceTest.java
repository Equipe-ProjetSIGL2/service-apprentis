package E5a.groupe.SIGL.apprentis.service;

import E5a.groupe.SIGL.apprentis.model.TypeEvenement;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class CalendrierIcalServiceTest {

    private final CalendrierIcalService service = new CalendrierIcalService();

    @Test
    void convertitLaFinExclusivePourUnExamenDUneJournee() throws Exception {
        var analyse = service.analyser(evenement("""
                DTSTART;VALUE=DATE:20270112
                DTEND;VALUE=DATE:20270113
                CATEGORIES:EXAMEN
                SUMMARY:Examen de Java
                """), null);

        assertThat(analyse.erreurs()).isEmpty();
        assertThat(analyse.periodes()).singleElement().satisfies(periode -> {
            assertThat(periode.ligne()).isEqualTo(4);
            assertThat(periode.type()).isEqualTo(TypeEvenement.EXAMEN);
            assertThat(periode.dateDebut()).isEqualTo(LocalDate.of(2027, 1, 12));
            assertThat(periode.dateFin()).isEqualTo(LocalDate.of(2027, 1, 12));
        });
    }

    @Test
    void convertitUneFinUtcQuiTombeAMinuitEnFrance() throws Exception {
        var analyse = service.analyser(evenement("""
                DTSTART:20270112T210000Z
                DTEND:20270112T230000Z
                SUMMARY:Cours du soir
                """), TypeEvenement.COURS);

        assertThat(analyse.erreurs()).isEmpty();
        assertThat(analyse.periodes()).singleElement().satisfies(periode -> {
            assertThat(periode.type()).isEqualTo(TypeEvenement.COURS);
            assertThat(periode.dateDebut()).isEqualTo(LocalDate.of(2027, 1, 12));
            assertThat(periode.dateFin()).isEqualTo(LocalDate.of(2027, 1, 12));
        });
    }

    @Test
    void signaleLaLigneQuandLeTypeEstInconnu() throws Exception {
        var analyse = service.analyser(evenement("""
                DTSTART;VALUE=DATE:20270112
                CATEGORIES:FORMATION
                """), null);

        assertThat(analyse.periodes()).isEmpty();
        assertThat(analyse.erreurs()).singleElement().satisfies(erreur -> {
            assertThat(erreur.ligne()).isEqualTo(4);
            assertThat(erreur.message()).contains("catégorie");
        });
    }

    @Test
    void signaleUneRecurrencePlutotQueDImporterUneSeuleOccurrence() throws Exception {
        var analyse = service.analyser(evenement("""
                DTSTART;VALUE=DATE:20270112
                CATEGORIES:COURS
                RRULE:FREQ=WEEKLY
                """), null);

        assertThat(analyse.periodes()).isEmpty();
        assertThat(analyse.erreurs()).singleElement().satisfies(erreur ->
                assertThat(erreur.message()).contains("occurrences individuelles"));
    }

    private static StringReader evenement(String proprietes) {
        return new StringReader("""
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//SIGL//Tests//FR
                BEGIN:VEVENT
                UID:exemple@sigl.local
                DTSTAMP:20270101T100000Z
                """ + proprietes + """
                END:VEVENT
                END:VCALENDAR
                """);
    }
}
