package tn.esprit.agri.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import tn.esprit.agri.entities.enums.CoverageType;
import tn.esprit.agri.entities.enums.RequestStatus;

import java.time.LocalDateTime;
import java.util.Date;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "insurance_requests")
public class InsuranceRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Double requestedAmount;

    @Enumerated(EnumType.STRING)
    private CoverageType coverageType;

    private LocalDateTime requestDate;

    @Enumerated(EnumType.STRING)
    private RequestStatus status;
    @Column(length = 500)
    private String rejectionReason;


    @OneToOne(mappedBy = "request", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore
    private Insurance insurance;  // ← lien inverse vers la police créée


    @ManyToOne
    private User user;
}