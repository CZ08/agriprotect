package tn.esprit.agri.services;


import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import tn.esprit.agri.entities.Insurance;
import tn.esprit.agri.entities.InsuranceRequest;
import tn.esprit.agri.entities.User;
import tn.esprit.agri.entities.enums.RequestStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface IInsuranceRequestService {

    InsuranceRequest createInsuranceRequest(InsuranceRequest request);
    InsuranceRequest findById(Long id);
    InsuranceRequest update(InsuranceRequest request);
    void deleteById(Long id);
    List<InsuranceRequest> findByUser(User user);
    List<InsuranceRequest> findByUserAndStatus(User user, RequestStatus status);
    Page<InsuranceRequest> findPendingRequests(
            LocalDate startDate, LocalDate endDate,
            Double minAmount, Double maxAmount,
            String coverageType,
            String region,
            String userEmail,
            Pageable pageable);
    Insurance acceptRequest(Long requestId, User admin);
    InsuranceRequest rejectRequest(Long requestId, String rejectionReason, User admin);
    InsuranceRequest requestAdditionalInfo(Long requestId, String comment, User admin);
    InsuranceRequest adjustRequest(
            Long requestId,
            Double newRequestedAmount,
            Double newPremiumAmount,
            String adjustmentReason,
            User admin
    );
    long getTotalRequests();

    long getAcceptedRequests();

    long getRejectedRequests();

    double getAcceptanceRate();

    double getRejectionRate();

    double getTotalInsuredAmount();
    Map<String, Object> getAdminDashboardStats();

}