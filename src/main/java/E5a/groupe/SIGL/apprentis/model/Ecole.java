package E5a.groupe.SIGL.apprentis.model;


import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Entity
@Table(name = "ecole")
public class Ecole {

    // JPA génère l'UUID lorsque l'école est enregistrée.
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID idEcole;

    // Bean Validation contrôle le nom et la base garantit son unicité.
    @NotBlank
    @Size(max = 150)
    @Column(nullable = false, unique = true, length = 150)
    private String nom;

    private String adresse;

    // JPA utilise ce constructeur pour instancier l'entité.
    protected Ecole() {
    }

    public Ecole(String nom, String adresse) {
        this.nom = nom;
        this.adresse = adresse;
    }

    public UUID getIdEcole() {
        return idEcole;
    }

    public void setIdEcole(UUID idEcole) {
        this.idEcole = idEcole;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getAdresse() {
        return adresse;
    }

    public void setAdresse(String adresse) {
        this.adresse = adresse;
    }
}
