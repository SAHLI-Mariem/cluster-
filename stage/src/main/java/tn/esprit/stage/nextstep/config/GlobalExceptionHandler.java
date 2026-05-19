package tn.esprit.stage.nextstep.config;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice(
        basePackages = "tn.esprit.stage.nextstep.controllers"  // ← seulement tes controllers
)
public class GlobalExceptionHandler {

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleAll(Exception ex) {
        ex.printStackTrace();
        return ResponseEntity.internalServerError()
                .body(Map.of(
                        "error",   ex.getClass().getSimpleName(),
                        "message", ex.getMessage() != null ? ex.getMessage() : "null"
                ));
    }


    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handleRuntime(
            RuntimeException ex) {
        ex.printStackTrace();

        // Compte désactivé → 403
        if (ex.getMessage() != null &&
                ex.getMessage().contains("désactivé")) {
            return ResponseEntity.status(403)
                    .body(Map.of(
                            "error", "AccountDisabled",
                            "message", "Votre compte est désactivé !"
                    ));
        }

        return ResponseEntity.internalServerError()
                .body(Map.of(
                        "error", ex.getClass().getSimpleName(),
                        "message", ex.getMessage() != null
                                ? ex.getMessage() : "Erreur interne"
                ));
    }

}