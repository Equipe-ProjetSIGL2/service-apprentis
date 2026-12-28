package E5a.groupe.SIGL.apprentis.repository;

import E5a.groupe.SIGL.apprentis.model.EvenementCalendrier;
import E5a.groupe.SIGL.apprentis.model.TypeEvenement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CalendrierRepository extends JpaRepository<EvenementCalendrier, UUID> {

    // Les bornes sont inclusives, y compris pour un événement situé sur un seul jour.
    @Query("""
            select evenement
            from EvenementCalendrier evenement
            where evenement.apprenti.idApprenti = :idApprenti
              and evenement.dateDebut <= :fin
              and evenement.dateFin >= :debut
            order by evenement.dateDebut, evenement.dateFin, evenement.idEvenement
            """)
    List<EvenementCalendrier> rechercherParPeriode(
            @Param("idApprenti") UUID idApprenti,
            @Param("debut") LocalDate debut,
            @Param("fin") LocalDate fin);

    Optional<EvenementCalendrier> findByIdEvenementAndApprenti_IdApprentiAndType(
            UUID idEvenement, UUID idApprenti, TypeEvenement type);

    List<EvenementCalendrier> findByApprenti_IdApprentiOrderByDateDebutAscIdEvenementAsc(UUID idApprenti);
}
