package tn.esprit.stage.nextstep.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.stage.nextstep.entities.Deployment;
import tn.esprit.stage.nextstep.entities.DeploymentStatus;

import java.util.List;
import java.util.Optional;

public interface DeploymentRepository extends JpaRepository<Deployment, Long > {
    List<Deployment> findByApplicationIdOrderByStartedAtDesc(Long appId);
    Optional<Deployment> findTopByApplicationIdOrderByStartedAtDesc(Long appId);

    List<Deployment> findByStatus(DeploymentStatus status);
    long countByStatus(DeploymentStatus status);

}
