package E5a.groupe.SIGL.apprentis.repository;

import E5a.groupe.SIGL.apprentis.model.Apprenti;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ApprentiRepository extends JpaRepository<Apprenti, UUID> {

    boolean existsByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select apprenti from Apprenti apprenti where apprenti.idApprenti = :idApprenti")
    Optional<Apprenti> trouverParIdPourModification(@Param("idApprenti") UUID idApprenti);
}
