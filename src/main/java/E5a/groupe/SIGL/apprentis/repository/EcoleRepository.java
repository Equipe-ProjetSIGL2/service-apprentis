package E5a.groupe.SIGL.apprentis.repository;

import E5a.groupe.SIGL.apprentis.model.Ecole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface EcoleRepository extends JpaRepository<Ecole, UUID> {

    boolean existsByNom(String nom);
}
