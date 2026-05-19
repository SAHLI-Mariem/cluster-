package tn.esprit.stage.nextstep.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import tn.esprit.stage.nextstep.entities.Application;
import tn.esprit.stage.nextstep.entities.AppType;

@Data
public class AppRequest {
    @NotBlank(message = "Nom obligatoire")
    private String name;

    @NotBlank(message = "URL GitHub obligatoire")
    //@Pattern(
            //regexp = "https://hub\\.docker\\.com/r/.+/.+",
           // message = "URL Docker Hub invalide"
    //)
    @NotBlank(message = "Image Docker obligatoire")
    private String dockerImage;

    private String description;
    private String branch;

    @Pattern(regexp = "^([0-9]{1,5})?$", message = "Port invalide")
    private String port;

    private String envVariables;
    @NotNull(message = "Type d'application obligatoire")
    private AppType type;

    /////////////
    private String kafkaTopic;

}
