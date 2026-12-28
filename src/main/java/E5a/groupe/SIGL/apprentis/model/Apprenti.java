package E5a.groupe.SIGL.apprentis.model;
import java.time.LocalDate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;




// JPA associe chaque instance de cette entité à une ligne de la table Apprenti.
@Entity
@Table(name = "apprenti")

public class Apprenti {
    // Cet identifiant UUID sert de clé primaire.
    @Id
    private UUID idApprenti;

    @Column(nullable =  false, length = 100)
    private String nom;

    @Column(nullable =  false, length = 100)
    private String prenom;

     // La validation exige une adresse non vide et bien formée.
     // La contrainte d'unicité empêche deux lignes de partager la même adresse.
    @NotBlank
    @Email
    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(nullable =  false, length = 255)
    private String formation;

    // Plusieurs apprentis peuvent partager la même école.
    // La table apprenti stocke l'identifiant de l'école dans id_ecole.
    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_ecole", nullable = false)
    private Ecole ecole;

    // Les dates du contrat sont stockées sans heure.
    @NotNull
    @Column(nullable = false)
    private LocalDate dateDebutContrat;

    @NotNull
    @Column(nullable = false)
    private LocalDate dateFinContrat;

    @Column(nullable = false)
    private boolean archive = false;

    // JPA utilise ce constructeur sans argument pour instancier l'entité.
    protected Apprenti(){

    }

    // Les getters renvoient les valeurs actuelles des attributs.
    public UUID getIdApprenti() {
        return idApprenti;
    }

    // Les setters remplacent la valeur de l'attribut sur l'instance courante.
    public void setIdApprenti(UUID idApprenti) {
        this.idApprenti = idApprenti;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getPrenom() {
        return prenom;
    }

    public void setPrenom(String prenom) {
        this.prenom = prenom;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getFormation() {
        return formation;
    }

    public void setFormation(String formation) {
        this.formation = formation;
    }

    public Ecole getEcole() {
        return ecole;
    }

    public void setEcole(Ecole ecole) {
        this.ecole = ecole;
    }

    public LocalDate getDateDebutContrat() {
        return dateDebutContrat;
    }

    public void setDateDebutContrat(LocalDate dateDebutContrat) {
        this.dateDebutContrat = dateDebutContrat;
    }

    public LocalDate getDateFinContrat() {
        return dateFinContrat;
    }

    public void setDateFinContrat(LocalDate dateFinContrat) {
        this.dateFinContrat = dateFinContrat;
    }

    // Par convention JavaBeans, un getter booléen peut commencer par « is ».
    public boolean isArchive() {
        return archive;
    }

    public void setArchive(boolean archive) {
        this.archive = archive;
    }
}
