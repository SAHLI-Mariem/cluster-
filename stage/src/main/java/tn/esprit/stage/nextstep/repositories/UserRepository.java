package tn.esprit.stage.nextstep.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.stage.nextstep.entities.User;

import java.util.Optional;

public interface UserRepository extends JpaRepository <User , Long> {
    //Optional<User> findByEmail(String email);
   // boolean existsByEmail(String email);

    Optional<User> findByKeycloakId(String keycloakId);
    boolean existsByKeycloakId(String keycloakId);

}
