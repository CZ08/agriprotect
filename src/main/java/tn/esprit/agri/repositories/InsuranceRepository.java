package tn.esprit.agri.repositories;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor; // ← AJOUTE CETTE LIGNE
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.agri.entities.Insurance;
import tn.esprit.agri.entities.User;
import tn.esprit.agri.entities.enums.InsuranceStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface InsuranceRepository
        extends JpaRepository<Insurance, Long>, JpaSpecificationExecutor<Insurance> {  // ← AJOUTE JpaSpecificationExecutor

    List<Insurance> findByUserAndStatus(User user, InsuranceStatus status);

    Page<Insurance> findByUserAndStatus(User user, InsuranceStatus status, Pageable pageable);

    @Query("SELECT i FROM Insurance i WHERE i.user.id = :userId AND i.status = :status")
    List<Insurance> findByUserIdAndStatus(
            @Param("userId") String userId,
            @Param("status") InsuranceStatus status);

    Optional<Insurance> findByIdAndUserId(Long id, String userId);

    Optional<Insurance> findByPolicyNumber(String policyNumber);

    @Query("SELECT i FROM Insurance i WHERE i.status = :active AND i.endDate < :today")
    List<Insurance> findExpiredActiveInsurances(
            @Param("active") InsuranceStatus active,
            @Param("today") LocalDate today
    );

    @Query("SELECT SUM(i.insuredAmount) FROM Insurance i WHERE i.status = 'ACTIVE'")
    Double getTotalInsuredAmount();

    long countByStatus(InsuranceStatus status);
}