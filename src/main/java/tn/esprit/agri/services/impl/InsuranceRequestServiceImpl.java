package tn.esprit.agri.services.impl;

import jakarta.transaction.Transactional;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.agri.entities.Insurance;
import tn.esprit.agri.entities.InsuranceRequest;
import tn.esprit.agri.entities.enums.CoverageType;
import tn.esprit.agri.entities.enums.InsuranceStatus;
import tn.esprit.agri.entities.enums.RequestStatus;
import tn.esprit.agri.repositories.InsuranceRepository;
import tn.esprit.agri.repositories.InsuranceRequestRepository;
import tn.esprit.agri.services.IInsuranceRequestService;
import tn.esprit.agri.entities.User;
import tn.esprit.agri.repositories.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class InsuranceRequestServiceImpl implements IInsuranceRequestService {

    private final InsuranceRequestRepository requestRepository;
    private final InsuranceRepository insuranceRepository;
    private final JavaMailSender mailSender;



    @Override
    public InsuranceRequest createInsuranceRequest(InsuranceRequest request) {
        if (request.getUser() == null) {
            throw new IllegalArgumentException("L'utilisateur doit être défini pour créer une demande");
        }

        request.setRequestDate(LocalDateTime.now());
        request.setStatus(RequestStatus.PENDING);
        // request.setRejectionReason(null); // déjà null par défaut

        return requestRepository.save(request);
    }
    @Override
    public InsuranceRequest findById(Long id) {
        return requestRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Demande non trouvée avec id: " + id));
    }

    @Override
    public InsuranceRequest update(InsuranceRequest request) {
        // Ici tu peux ajouter des logs ou des vérifications supplémentaires si besoin
        return requestRepository.save(request);
    }
    @Override
    public void deleteById(Long id) {
        if (!requestRepository.existsById(id)) {
            throw new EntityNotFoundException("Demande non trouvée");
        }
        requestRepository.deleteById(id);
    }
    @Override
    public List<InsuranceRequest> findByUser(User user) {
        return requestRepository.findByUser(user);
    }

    @Override
    public List<InsuranceRequest> findByUserAndStatus(User user, RequestStatus status) {
        return requestRepository.findByUserAndStatus(user, status);
    }

    @Override
    public Page<InsuranceRequest> findPendingRequests(
            LocalDate startDate, LocalDate endDate,
            Double minAmount, Double maxAmount,
            String coverageType,
            String region,
            String userEmail,
            Pageable pageable) {

        Specification<InsuranceRequest> spec = (root, query, cb) -> cb.equal(root.get("status"), RequestStatus.PENDING);

        if (startDate != null) {
            spec = spec.and((root, query, cb) ->
                    cb.greaterThanOrEqualTo(root.get("requestDate"), startDate.atStartOfDay()));
        }

        if (endDate != null) {
            spec = spec.and((root, query, cb) ->
                    cb.lessThanOrEqualTo(root.get("requestDate"), endDate.atTime(23, 59, 59)));
        }

        if (minAmount != null) {
            spec = spec.and((root, query, cb) ->
                    cb.greaterThanOrEqualTo(root.get("requestedAmount"), minAmount));
        }

        if (maxAmount != null) {
            spec = spec.and((root, query, cb) ->
                    cb.lessThanOrEqualTo(root.get("requestedAmount"), maxAmount));
        }

        if (coverageType != null && !coverageType.isBlank()) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get("coverageType"), CoverageType.valueOf(coverageType.toUpperCase())));
        }

        if (region != null && !region.isBlank()) {
            spec = spec.and((root, query, cb) ->
                    cb.like(cb.lower(root.get("user").get("address")), "%" + region.toLowerCase() + "%"));
        }

        if (userEmail != null && !userEmail.isBlank()) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get("user").get("email"), userEmail));
        }

        return requestRepository.findAll(spec, pageable);
    }
    @Transactional
    @Override
    public Insurance acceptRequest(Long requestId, User admin) {

        // 1. Récupérer la demande
        InsuranceRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Demande non trouvée : " + requestId));

        if (request.getStatus() != RequestStatus.PENDING) {
            throw new IllegalStateException("Seules les demandes PENDING peuvent être acceptées");
        }

        // 2. Créer la police d'assurance
        Insurance insurance = Insurance.builder()
                .request(request)                           // lien vers la demande
                .user(request.getUser())
                .policyNumber("POL-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                .coverageType(request.getCoverageType())
                .insuredAmount(request.getRequestedAmount()) // ou une logique de calcul ici
                .premiumAmount(request.getRequestedAmount() * 0.05) // exemple : 5% (à personnaliser)
                .startDate(LocalDate.now())
                .endDate(LocalDate.now().plusYears(1))
                .status(InsuranceStatus.ACTIVE)
                .build();

        insurance = insuranceRepository.save(insurance);

        // 3. Mettre à jour la demande
        request.setStatus(RequestStatus.APPROVED);
        request.setInsurance(insurance); // lien inverse
        requestRepository.save(request);

        // 4. Envoyer l'email au farmer
        sendAcceptanceEmail(request.getUser(), insurance);

        return insurance;
    }

    private void sendAcceptanceEmail(User farmer, Insurance insurance) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(farmer.getEmail());
        message.setSubject("Votre police d'assurance a été approuvée !");
        message.setText(
                "Bonjour " + (farmer.getFirstName() != null ? farmer.getFirstName() : "Cher client") + ",\n\n" +
                        "Votre demande d'assurance a été acceptée par notre équipe.\n\n" +
                        "Voici les détails de votre police :\n" +
                        "- Numéro de police : " + insurance.getPolicyNumber() + "\n" +
                        "- Montant assuré : " + insurance.getInsuredAmount() + " TND\n" +
                        "- Prime annuelle : " + insurance.getPremiumAmount() + " TND\n" +
                        "- Type de couverture : " + insurance.getCoverageType() + "\n" +
                        "- Date de début : " + insurance.getStartDate() + "\n" +
                        "- Date de fin : " + insurance.getEndDate() + "\n\n" +
                        "Vous pouvez consulter les détails dans votre espace personnel.\n\n" +
                        "Cordialement,\nL'équipe AgriProtect"
        );

        mailSender.send(message);
    }
    @Transactional
    @Override
    public InsuranceRequest rejectRequest(Long requestId, String rejectionReason, User admin) {

        InsuranceRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Demande non trouvée : " + requestId));

        if (request.getStatus() != RequestStatus.PENDING) {
            throw new IllegalStateException("Seules les demandes PENDING peuvent être rejetées");
        }

        // Appliquer le rejet
        request.setStatus(RequestStatus.REJECTED);
        request.setRejectionReason(rejectionReason);

        // Sauvegarde
        request = requestRepository.save(request);

        // Notification email
        sendRejectionEmail(request.getUser(), request);

        return request;
    }

    private void sendRejectionEmail(User farmer, InsuranceRequest request) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(farmer.getEmail());
        message.setSubject("Votre demande d'assurance a été rejetée");
        message.setText(
                "Bonjour " + (farmer.getFirstName() != null ? farmer.getFirstName() : "Cher client") + ",\n\n" +
                        "Nous avons le regret de vous informer que votre demande d'assurance (ID : " + request.getId() + ") " +
                        "a été rejetée par notre équipe.\n\n" +
                        "Motif du rejet :\n" +
                        request.getRejectionReason() + "\n\n" +
                        "Vous pouvez soumettre une nouvelle demande après avoir corrigé les points mentionnés.\n\n" +
                        "Pour toute question, contactez-nous.\n\n" +
                        "Cordialement,\nL'équipe AgriProtect"
        );

        mailSender.send(message);
    }

    @Transactional
    @Override
    public InsuranceRequest requestAdditionalInfo(Long requestId, String comment, User admin) {

        // 1. Récupérer la demande
        InsuranceRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Demande non trouvée : " + requestId));

        // 2. Vérifier qu'elle est encore en attente
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new IllegalStateException(
                    "Seules les demandes PENDING peuvent faire l'objet d'une demande de pièces complémentaires");
        }

        // 3. Mettre à jour le statut
        request.setStatus(RequestStatus.ADDITIONAL_INFO_NEEDED);

        // 4. Stocker le commentaire (réutilisation de rejectionReason ou nouveau champ)
        if (comment != null && !comment.trim().isEmpty()) {
            String existingReason = request.getRejectionReason();
            request.setRejectionReason(
                    (existingReason != null ? existingReason + "\n" : "") +
                            "Demande de pièces complémentaires (" + LocalDateTime.now() + ") : " +
                            comment.trim()
            );
        }

        // 5. Sauvegarde
        request = requestRepository.save(request);

        // 6. Notification email au farmer
        sendAdditionalInfoEmail(request.getUser(), request, comment);

        return request;
    }

    private void sendAdditionalInfoEmail(User farmer, InsuranceRequest request, String comment) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(farmer.getEmail());
        message.setSubject("Pièces complémentaires requises pour votre demande d'assurance");
        message.setText(
                "Bonjour " + (farmer.getFirstName() != null ? farmer.getFirstName() : "Cher client") + ",\n\n" +
                        "Votre demande d'assurance (ID : " + request.getId() + ") nécessite des pièces complémentaires pour pouvoir être traitée.\n\n" +
                        (comment != null && !comment.isBlank()
                                ? "Commentaire de l'administrateur :\n" + comment + "\n\n"
                                : "Veuillez contacter l'administrateur pour connaître les pièces demandées.\n\n") +
                        "Merci de nous les transmettre via votre espace personnel dans les plus brefs délais.\n" +
                        "Sans ces documents, nous ne pourrons pas finaliser l'étude de votre dossier.\n\n" +
                        "Cordialement,\nL'équipe AgriProtect"
        );

        mailSender.send(message);
    }
    @Transactional
    @Override
    public InsuranceRequest adjustRequest(
            Long requestId,
            Double newRequestedAmount,
            Double newPremiumAmount,
            String adjustmentReason,
            User admin) {

        InsuranceRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Demande non trouvée : " + requestId));

        if (request.getStatus() != RequestStatus.PENDING) {
            throw new IllegalStateException("Seules les demandes PENDING peuvent être ajustées");
        }

        // Appliquer les ajustements
        StringBuilder reasonBuilder = new StringBuilder();
        if (request.getRejectionReason() != null) {
            reasonBuilder.append(request.getRejectionReason()).append("\n");
        }

        if (newRequestedAmount != null) {
            request.setRequestedAmount(newRequestedAmount);
            reasonBuilder.append("Montant ajusté à ").append(newRequestedAmount).append(" TND par admin\n");
        }

        if (newPremiumAmount != null) {
            // Note : si tu veux stocker la prime dans InsuranceRequest (temporairement)
            // Sinon, tu peux la stocker dans un champ dédié ou attendre la création de Insurance
            request.setRejectionReason(reasonBuilder.toString() + "Prime ajustée à " + newPremiumAmount + " TND\n");
            // Tu peux aussi ajouter un champ temporaire : request.setSuggestedPremium(newPremiumAmount);
        }

        if (adjustmentReason != null && !adjustmentReason.isBlank()) {
            reasonBuilder.append("Motif admin : ").append(adjustmentReason).append("\n");
        }

        request.setRejectionReason(reasonBuilder.toString().trim());

        // Sauvegarde
        request = requestRepository.save(request);

        // Notification au farmer
        sendAdjustmentEmail(request.getUser(), request, newRequestedAmount, newPremiumAmount, adjustmentReason);

        return request;
    }

    private void sendAdjustmentEmail(User farmer, InsuranceRequest request, Double newAmount, Double newPremium, String reason) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(farmer.getEmail());
        message.setSubject("Ajustement de votre demande d'assurance");
        message.setText(
                "Bonjour " + (farmer.getFirstName() != null ? farmer.getFirstName() : "Cher client") + ",\n\n" +
                        "Votre demande d'assurance (ID : " + request.getId() + ") a fait l’objet d’un ajustement par notre équipe.\n\n" +
                        (newAmount != null ? "- Nouveau montant assuré proposé : " + newAmount + " TND\n" : "") +
                        (newPremium != null ? "- Prime annuelle estimée : " + newPremium + " TND\n" : "") +
                        (reason != null && !reason.isBlank() ? "Motif de l’ajustement :\n" + reason + "\n\n" : "") +
                        "Veuillez vérifier ces modifications dans votre espace personnel.\n" +
                        "Si vous êtes d’accord, confirmez ou contactez-nous pour toute question.\n\n" +
                        "Cordialement,\nL'équipe AgriProtect"
        );

        mailSender.send(message);
    }
    @Override
    public long getTotalRequests() {
        return requestRepository.count();
    }

    // Nombre de demandes acceptées
    @Override
    public long getAcceptedRequests() {
        return requestRepository.countByStatus(RequestStatus.APPROVED);
    }

    // Nombre de demandes rejetées
    @Override
    public long getRejectedRequests() {
        return requestRepository.countByStatus(RequestStatus.REJECTED);
    }

    // Taux d'acceptation (%)
    @Override
    public double getAcceptanceRate() {
        long total = getTotalRequests();
        return total > 0 ? (double) getAcceptedRequests() / total * 100 : 0.0;
    }

    // Taux de rejet (%)
    @Override
    public double getRejectionRate() {
        long total = getTotalRequests();
        return total > 0 ? (double) getRejectedRequests() / total * 100 : 0.0;
    }

    // Montant total assuré (polices actives)
    @Override
    public double getTotalInsuredAmount() {
        Double total = insuranceRepository.getTotalInsuredAmount();
        return total != null ? total : 0.0;
    }

    // Méthode tout-en-un pour le dashboard admin (renvoie un Map simple)
    @Override
    public Map<String, Object> getAdminDashboardStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("totalRequests", getTotalRequests());
        stats.put("acceptedRequests", getAcceptedRequests());
        stats.put("rejectedRequests", getRejectedRequests());
        stats.put("acceptanceRate", getAcceptanceRate());
        stats.put("rejectionRate", getRejectionRate());
        stats.put("totalInsuredAmount", getTotalInsuredAmount());
        return stats;
    }

}

