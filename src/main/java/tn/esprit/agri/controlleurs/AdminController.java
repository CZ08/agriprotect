package tn.esprit.agri.controlleurs;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.agri.entities.Insurance;
import tn.esprit.agri.entities.InsuranceRequest;
import tn.esprit.agri.entities.User;
import tn.esprit.agri.entities.enums.CoverageType;
import tn.esprit.agri.entities.enums.InsuranceStatus;
import tn.esprit.agri.entities.enums.RequestStatus;
import tn.esprit.agri.entities.enums.Role;
import tn.esprit.agri.services.IInsuranceRequestService;
import tn.esprit.agri.services.IInsuranceService;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/insurance-requests")
@RequiredArgsConstructor
@Tag(name = "Admin - Insurance Requests", description = "Endpoints réservés aux administrateurs")
@PreAuthorize("hasRole('ADMIN')")  // Sécurité globale sur le controller
public class AdminController {

    private final IInsuranceRequestService requestService;
    private final IInsuranceService insuranceService;
    @GetMapping("/pending")
    @Operation(summary = "Liste paginée des demandes d'assurance en attente (PENDING)")
    public ResponseEntity<Page<InsuranceRequest>> getPendingRequests(
            // Filtres optionnels
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(required = false) Double minAmount,
            @RequestParam(required = false) Double maxAmount,
            @RequestParam(required = false) String coverageType,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) String userEmail,
            // Pagination & tri
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "requestDate,desc") String sort) {

        Pageable pageable = PageRequest.of(page, size, Sort.by(sort.split(",")[0]).descending());

        Page<InsuranceRequest> pendingRequests = requestService.findPendingRequests(
                startDate, endDate,
                minAmount, maxAmount,
                coverageType,
                region,
                userEmail,
                pageable
        );

        return ResponseEntity.ok(pendingRequests);
    }
    @PostMapping("/pending/{id}/accept")
    @Operation(summary = "Accepter une demande en attente et créer la police d'assurance (ADMIN)")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Insurance> acceptPendingRequest(
            @PathVariable Long id,
            @AuthenticationPrincipal User admin) {

        Insurance createdPolicy = requestService.acceptRequest(id, admin);

        return ResponseEntity.status(HttpStatus.CREATED).body(createdPolicy);
    }
    @PostMapping("/pending/{id}/reject")
    @Operation(summary = "Rejeter une demande en attente avec motif obligatoire (ADMIN)")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<InsuranceRequest> rejectInsuranceRequest(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,  // motif dans le body JSON
            @AuthenticationPrincipal User admin) {

        // Extraire le motif (obligatoire)
        String rejectionReason = body.get("rejectionReason");

        if (rejectionReason == null || rejectionReason.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le motif de rejet est obligatoire");
        }

        if (rejectionReason.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le motif ne doit pas dépasser 500 caractères");
        }

        InsuranceRequest rejected = requestService.rejectRequest(id, rejectionReason.trim(), admin);

        return ResponseEntity.ok(rejected);
    }
    @PatchMapping("/{id}/request-more-info")
    @Operation(summary = "Demander des pièces complémentaires à un farmer (ADMIN)")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<InsuranceRequest> requestAdditionalInfo(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,  // motif/commentaire optionnel
            @AuthenticationPrincipal User admin) {

        String comment = body.get("comment");

        // Commentaire facultatif (tu peux le rendre obligatoire avec une validation)
        if (comment != null && comment.trim().isEmpty()) {
            comment = null;
        }

        InsuranceRequest updated = requestService.requestAdditionalInfo(id, comment, admin);

        return ResponseEntity.ok(updated);
    }
    @PatchMapping("/{id}/adjust")
    @Operation(summary = "Ajuster le montant assuré ou la prime d'une demande en attente (ADMIN)")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<InsuranceRequest> adjustRequest(
            @PathVariable Long id,
            @RequestBody Map<String, Object> adjustments,  // JSON flexible : montant + prime + motif
            @AuthenticationPrincipal User admin) {

        InsuranceRequest request = requestService.findById(id);

        // Vérification statut
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Seules les demandes PENDING peuvent être ajustées");
        }

        // Extraction des valeurs (flexible, champs optionnels)
        Double newRequestedAmount = null;
        Double newPremiumAmount = null;
        String adjustmentReason = null;

        if (adjustments.containsKey("requestedAmount")) {
            Object val = adjustments.get("requestedAmount");
            if (val instanceof Number) {
                newRequestedAmount = ((Number) val).doubleValue();
            }
        }

        if (adjustments.containsKey("premiumAmount")) {
            Object val = adjustments.get("premiumAmount");
            if (val instanceof Number) {
                newPremiumAmount = ((Number) val).doubleValue();
            }
        }

        if (adjustments.containsKey("adjustmentReason")) {
            adjustmentReason = (String) adjustments.get("adjustmentReason");
            if (adjustmentReason != null) {
                adjustmentReason = adjustmentReason.trim();
                if (adjustmentReason.isEmpty()) adjustmentReason = null;
            }
        }

        // Au moins un ajustement doit être fourni
        if (newRequestedAmount == null && newPremiumAmount == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Au moins un champ (requestedAmount ou premiumAmount) doit être fourni");
        }

        // Appel au service
        InsuranceRequest adjusted = requestService.adjustRequest(id, newRequestedAmount, newPremiumAmount, adjustmentReason, admin);

        return ResponseEntity.ok(adjusted);
    }
    @GetMapping("/admin/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Tableau de bord global pour admin (stats demandes + montant assuré)")
    public ResponseEntity<Map<String, Object>> getAdminDashboard() {
        Map<String, Object> stats = requestService.getAdminDashboardStats();
        return ResponseEntity.ok(stats);
    }
    @GetMapping("/admin/search")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Recherche avancée des polices (admin)")
    public ResponseEntity<Page<Insurance>> advancedSearch(
            @RequestParam(required = false) String policyNumber,
            @RequestParam(required = false) InsuranceStatus status,
            @RequestParam(required = false) CoverageType coverageType,
            @RequestParam(required = false) Double insuredAmountMin,
            @RequestParam(required = false) Double insuredAmountMax,
            @RequestParam(required = false) String userEmail,
            @RequestParam(required = false) String userFirstName,
            @RequestParam(required = false) String userLastName,
            @RequestParam(required = false) String userPhone,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate requestDateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate requestDateTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "startDate,desc") String sort) {

        // Correction ici : utiliser Sort.parse directement


        Pageable pageable = PageRequest.of(page, size);

        Page<Insurance> result = insuranceService.advancedSearch(
                policyNumber, status, coverageType, insuredAmountMin, insuredAmountMax,
                userEmail, userFirstName, userLastName, userPhone,
                requestDateFrom, requestDateTo, pageable);

        return ResponseEntity.ok(result);
    }
}