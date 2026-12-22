package E5a.groupe.SIGL.apprentis.service;

import E5a.groupe.SIGL.apprentis.model.Ecole;
import E5a.groupe.SIGL.apprentis.repository.EcoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class EcoleService {

    private final EcoleRepository ecoleRepository;

    public EcoleService(EcoleRepository ecoleRepository) {
        this.ecoleRepository = ecoleRepository;
    }

    @Transactional
    public Ecole creer(String nom, String adresse) {
        // Ce contrôle donne un message métier clair. La contrainte UNIQUE
        // protège aussi la base si deux créations concurrentes utilisent le même nom.
        if (ecoleRepository.existsByNom(nom)) {
            throw new NomEcoleDejaUtiliseException();
        }

        // Une nouvelle école reçoit son identifiant de JPA à l'enregistrement.
        Ecole ecole = new Ecole(nom, adresse);
        return ecoleRepository.save(ecole);
    }

    @Transactional(readOnly = true)
    public List<Ecole> lister() {
        return ecoleRepository.findAll();
    }

    public static class NomEcoleDejaUtiliseException extends IllegalArgumentException {
        public NomEcoleDejaUtiliseException() {
            super("Une école porte déjà ce nom");
        }
    }
}
