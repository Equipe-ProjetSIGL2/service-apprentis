package E5a.groupe.SIGL.apprentis.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "evenement_calendrier")
public class EvenementCalendrier {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID idEvenement;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_apprenti", nullable = false)
    private Apprenti apprenti;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TypeEvenement type;

    private String libelle;

    @Column(nullable = false)
    private LocalDate dateDebut;

    @Column(nullable = false)
    private LocalDate dateFin;

    protected EvenementCalendrier() {
    }

    public EvenementCalendrier(
            Apprenti apprenti,
            TypeEvenement type,
            String libelle,
            LocalDate dateDebut,
            LocalDate dateFin) {
        this.apprenti = Objects.requireNonNull(apprenti, "L'apprenti est obligatoire");
        this.type = Objects.requireNonNull(type, "Le type d'événement est obligatoire");
        modifierDetails(libelle, dateDebut, dateFin);
    }

    public void modifierDetails(String libelle, LocalDate dateDebut, LocalDate dateFin) {
        // Un événement d'une seule journée a la même date de début et de fin.
        if (dateDebut == null || dateFin == null || dateDebut.isAfter(dateFin)) {
            throw new IllegalArgumentException(
                    "Les dates sont obligatoires et le début doit être antérieur ou égal à la fin");
        }

        this.libelle = libelle;
        this.dateDebut = dateDebut;
        this.dateFin = dateFin;
    }

    public UUID getIdEvenement() {
        return idEvenement;
    }

    public Apprenti getApprenti() {
        return apprenti;
    }

    public TypeEvenement getType() {
        return type;
    }

    public String getLibelle() {
        return libelle;
    }

    public LocalDate getDateDebut() {
        return dateDebut;
    }

    public LocalDate getDateFin() {
        return dateFin;
    }
}
