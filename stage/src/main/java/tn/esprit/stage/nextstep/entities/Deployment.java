package tn.esprit.stage.nextstep.entities;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;


@Setter
@Getter
@Data
@Entity
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Deployment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
   private Long id;


    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "app_id")
    private Application application;

    @Enumerated(EnumType.STRING)
    private DeploymentStatus status;
    private String deployedUrl;
    private String logs;
    private String podName;

    @CreationTimestamp
    private LocalDateTime startedAt;

    private LocalDateTime finishedAt;


}
