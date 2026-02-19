package tn.esprit.agri.controlleurs;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.agri.entities.Crop;
import tn.esprit.agri.entities.InsuranceRequest;
import tn.esprit.agri.entities.User;
import tn.esprit.agri.entities.enums.CoverageType;
import tn.esprit.agri.entities.enums.RequestStatus;
import tn.esprit.agri.repositories.CropRepository;
import tn.esprit.agri.services.IInsuranceRequestService;
import tn.esprit.agri.services.IInsuranceService;


import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/insurance-requests")
@RequiredArgsConstructor
@Tag(name = "Insurance Requests", description = "Gestion des demandes d'assurance")
public class InsuranceRequestController {
    private final IInsuranceService insuranceService;
    private final IInsuranceRequestService requestService;
    private final CropRepository cropRepository; // si tu en as besoin plus tard

    @PostMapping
    @PreAuthorize("authentication.principal.role == T(tn.esprit.agri.entities.enums.Role).FARMER")
    public ResponseEntity<InsuranceRequest> createRequest(
            @RequestBody InsuranceRequest request,
            @AuthenticationPrincipal User currentUser) {

        if (currentUser == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Utilisateur non authentifié");
        }
        System.out.println(">>> PreAuthorize bypassed - Current user role: " + currentUser.getRole());
        request.setUser(currentUser);
        InsuranceRequest saved = requestService.createInsuranceRequest(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier une demande d'assurance en attente (seulement par son propriétaire)")
    @PreAuthorize("authentication.principal.role == T(tn.esprit.agri.entities.enums.Role).FARMER")
    public ResponseEntity<InsuranceRequest> updateRequest(
            @PathVariable Long id,
            @RequestBody @Valid InsuranceRequest incomingRequest,
            @AuthenticationPrincipal User currentUser) {

        // 1. Récupérer la demande existante
        InsuranceRequest existing = requestService.findById(id);

        // 2. Vérifier que c'est bien SON demande
        if (!existing.getUser().getId().equals(currentUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Vous n'êtes pas le propriétaire de cette demande");
        }

        // 3. Vérifier que le statut permet la modification
        if (existing.getStatus() != RequestStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Seules les demandes en statut PENDING peuvent être modifiées");
        }

        // 4. Appliquer uniquement les champs autorisés à être modifiés
        //    → on ignore user, status, requestDate, rejectionReason, id, etc.
        if (incomingRequest.getRequestedAmount() != null) {
            existing.setRequestedAmount(incomingRequest.getRequestedAmount());
        }

        if (incomingRequest.getCoverageType() != null) {
            existing.setCoverageType(incomingRequest.getCoverageType());
        }

        // Optionnel : si tu veux permettre de changer la raison (rare)
        // if (incomingRequest.getRejectionReason() != null) {
        //     existing.setRejectionReason(incomingRequest.getRejectionReason());
        // }

        // 5. Sauvegarder
        InsuranceRequest updated = requestService.update(existing);

        return ResponseEntity.ok(updated);
    }
    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer (annuler) une demande d'assurance en attente")
    @PreAuthorize("authentication.principal.role == T(tn.esprit.agri.entities.enums.Role).FARMER")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRequest(
            @PathVariable Long id,
            @AuthenticationPrincipal User currentUser) {

        InsuranceRequest request = requestService.findById(id);

        if (!request.getUser().getId().equals(currentUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Vous n'êtes pas le propriétaire de cette demande");
        }

        if (request.getStatus() != RequestStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Seules les demandes en statut PENDING peuvent être supprimées");
        }

        requestService.deleteById(id);
    }
    @PatchMapping("/{id}/cancel")
    @Operation(summary = "Annuler une demande d'assurance en attente (propriétaire uniquement)")
    @PreAuthorize("authentication.principal.role == T(tn.esprit.agri.entities.enums.Role).FARMER")
    public ResponseEntity<InsuranceRequest> cancelRequest(
            @PathVariable Long id,
            @AuthenticationPrincipal User currentUser) {

        // Récupérer la demande
        InsuranceRequest request = requestService.findById(id);

        // Vérifier propriétaire
        if (!request.getUser().getId().equals(currentUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Vous n'êtes pas le propriétaire de cette demande");
        }

        // Vérifier que c'est annulable
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Seules les demandes en statut PENDING peuvent être annulées");
        }

        // Annuler
        request.setStatus(RequestStatus.CANCELLED);
        // Optionnel : ajouter une raison si tu veux (via body ou non)
        // request.setRejectionReason("Annulée par l'utilisateur");

        InsuranceRequest cancelled = requestService.update(request);

        return ResponseEntity.ok(cancelled);
    }

    @GetMapping("/my-requests")
    @Operation(summary = "Récupérer toutes les demandes d'assurance de l'utilisateur connecté")
    @PreAuthorize("authentication.principal.role == T(tn.esprit.agri.entities.enums.Role).FARMER")
    public ResponseEntity<List<InsuranceRequest>> getMyRequests(
            @AuthenticationPrincipal User currentUser,
            @RequestParam(required = false) RequestStatus status) {  // filtre optionnel par statut

        List<InsuranceRequest> requests;

        if (status != null) {
            // Filtrer par statut + par utilisateur
            requests = requestService.findByUserAndStatus(currentUser, status);
        } else {
            // Toutes les demandes de cet utilisateur
            requests = requestService.findByUser(currentUser);
        }

        // Optionnel : tri par date descendante
        requests.sort(Comparator.comparing(InsuranceRequest::getRequestDate).reversed());

        return ResponseEntity.ok(requests);
    }

}
