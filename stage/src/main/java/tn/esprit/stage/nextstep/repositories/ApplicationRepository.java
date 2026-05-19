package tn.esprit.stage.nextstep.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.stage.nextstep.entities.Application;

import java.util.List;
import java.util.Optional;

public interface ApplicationRepository extends JpaRepository<Application, Long> {

    List<Application> findByOwnerId(Long userId);    Optional<Application> findByNameAndId(String appName, Long devId);
    Optional<Application> findByIdAndOwnerId(Long id, Long userId);
    List<Application> findByOwnerEmail(String email);   //admin
    long countByOwnerId(Long userId); //admin
}
