package tn.esprit.agri.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import tn.esprit.agri.entities.Insurance;
import tn.esprit.agri.entities.User;
import tn.esprit.agri.entities.enums.CoverageType;
import tn.esprit.agri.entities.enums.InsuranceStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface IInsuranceService {
    List<Insurance> findActiveByUser(User user);
    Insurance findById(Long id);
    byte[] generateInsuranceCertificatePdf(Insurance insurance, String lang);
    Optional<Insurance> findByPolicyNumber(String policyNumber);
    Insurance save(Insurance insurance);
    Insurance renewInsurance(Long insuranceId, User currentUser);
    Page<Insurance> advancedSearch(
            String policyNumber,
            InsuranceStatus status,
            CoverageType coverageType,
            Double insuredAmountMin,
            Double insuredAmountMax,
            String userEmail,
            String userFirstName,
            String userLastName,
            String userPhone,
            LocalDate requestDateFrom,
            LocalDate requestDateTo,
            Pageable pageable);
}
