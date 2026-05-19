package tn.esprit.stage.nextstep.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateUserRequest {
    private String fullName;

    @Email(message = "Email invalide")
    private String email;

    @Size(min = 8, message = "Minimum 8 caractères")
    private String password;
}
