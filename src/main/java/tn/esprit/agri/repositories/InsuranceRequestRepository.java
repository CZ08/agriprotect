package tn.esprit.agri.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.agri.entities.InsuranceRequest;
import tn.esprit.agri.entities.User;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import tn.esprit.agri.entities.enums.RequestStatus;

import java.util.List;
import java.util.UUID;

public interface InsuranceRequestRepository extends JpaRepository<InsuranceRequest, Long>,JpaSpecificationExecutor<InsuranceRequest> {
    List<InsuranceRequest> findByUser(User user);

    List<InsuranceRequest> findByUserAndStatus(User user, RequestStatus status);

    // Variante avec ID utilisateur (si tu préfères éviter de charger l'entité User complète)
    @Query("SELECT r FROM InsuranceRequest r WHERE r.user.id = :userId")
    List<InsuranceRequest> findByUserId(@Param("userId") String userId);

    @Query("SELECT r FROM InsuranceRequest r WHERE r.user.id = :userId AND r.status = :status")
    List<InsuranceRequest> findByUserIdAndStatus(
            @Param("userId") String userId,
            @Param("status") RequestStatus status);
    long count();
    long countByStatus(RequestStatus status);
}