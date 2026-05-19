package tn.esprit.stage.nextstep.services;

import org.springframework.security.oauth2.jwt.Jwt;
import tn.esprit.stage.nextstep.entities.User;

public interface IKeycloakService {
    User syncUser(Jwt jwt);
}
