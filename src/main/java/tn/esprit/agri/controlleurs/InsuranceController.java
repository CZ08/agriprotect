package tn.esprit.agri.controlleurs;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.agri.entities.Insurance;
import tn.esprit.agri.entities.User;
import tn.esprit.agri.entities.enums.InsuranceStatus;
import tn.esprit.agri.entities.enums.Language;
import tn.esprit.agri.entities.enums.Role;
import tn.esprit.agri.schedulers.InsuranceExpirationScheduler;
import tn.esprit.agri.services.IInsuranceRequestService;
import tn.esprit.agri.services.IInsuranceService;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/insurances")   // ou le chemin que tu veux
@RequiredArgsConstructor
public class InsuranceController {

    private final IInsuranceRequestService insuranceRequestService;
    private final InsuranceExpirationScheduler scheduler;// ← ce champ est injecté automatiquement
    private final IInsuranceService insuranceService;

    @GetMapping("/my-insurances")
    @PreAuthorize("hasRole('FARMER')")
    public ResponseEntity<List<Insurance>> getMyActiveInsurances(
            @AuthenticationPrincipal User currentUser) {

        List<Insurance> insurances = insuranceService.findActiveByUser(currentUser);

        return ResponseEntity.ok(insurances);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('FARMER') or hasRole('ADMIN')")
    @Operation(summary = "Consulter les détails d'une police d'assurance")
    public ResponseEntity<Insurance> getInsuranceById(
            @PathVariable Long id,
            @AuthenticationPrincipal User currentUser) {

        Insurance insurance = insuranceService.findById(id);

        // Les admins voient tout
        if (currentUser.getRole() == Role.ADMIN) {
            return ResponseEntity.ok(insurance);
        }

        // Les farmers ne voient que leurs polices
        if (!insurance.getUser().getId().equals(currentUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Vous n'êtes pas autorisé à consulter cette police");
        }

        return ResponseEntity.ok(insurance);
    }

    @GetMapping("/{id}/certificate.pdf")
    @PreAuthorize("hasRole('FARMER') or hasRole('ADMIN')")
    @Operation(summary = "Télécharger le certificat d'assurance (PDF)")
    public ResponseEntity<byte[]> downloadCertificate(
            @PathVariable Long id,
            @AuthenticationPrincipal User currentUser,

            @Parameter(description = "Langue du certificat (fr, en, ar)")
            @RequestParam(defaultValue = "FR") Language lang) {  // ← enum ici !

        Insurance insurance = insuranceService.findById(id);

        // Vérif accès...
        if (currentUser.getRole() == Role.FARMER && !insurance.getUser().getId().equals(currentUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cette police ne vous appartient pas");
        }

        byte[] pdfBytes = insuranceService.generateInsuranceCertificatePdf(insurance, lang.getCode());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        String fileName = "certificat_" + insurance.getPolicyNumber() + "_" + lang.getCode().toUpperCase() + ".pdf";
        headers.setContentDisposition(ContentDisposition.attachment().filename(fileName).build());

        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }

    private String getFullName(User user) {
        if (user == null) return "Non renseigné";

        String first = user.getFirstName() != null ? user.getFirstName().trim() : "";
        String last  = user.getLastName() != null ? user.getLastName().trim() : "";

        String full = (first + " " + last).trim();
        return full.isEmpty() ? "Non renseigné" : full;
    }
    @GetMapping("/verify")
    public ResponseEntity<String> verifyPolicy(@RequestParam("policy") String policyNumber) {
        // Recherche dans la base
        Insurance insurance = insuranceService.findByPolicyNumber(policyNumber)
                .orElse(null);

        if (insurance == null || insurance.getStatus() != InsuranceStatus.ACTIVE) {
            return ResponseEntity.ok("<h1>Certificat non valide ou introuvable</h1>");
        }

        // Page HTML simple de vérification (ou Thymeleaf / React)
        String html = "<html><body style='font-family:Arial; text-align:center; padding:50px;'>" +
                "<h1>Vérification Certificat AgriProtect</h1>" +
                "<p><b>Numéro de police :</b> " + insurance.getPolicyNumber() + "</p>" +
                "<p><b>Statut :</b> ACTIVE</p>" +
                "<p><b>Assuré :</b> " + getFullName(insurance.getUser()) + "</p>" +
                "<p><b>Validité :</b> du " + insurance.getStartDate() + " au " + insurance.getEndDate() + "</p>" +
                "<p style='color:green; font-weight:bold;'>CERTIFICAT AUTHENTIQUE</p>" +
                "<p>Vérifié le " + LocalDateTime.now() + "</p>" +
                "</body></html>";

        return ResponseEntity.ok(html);
    }
    @Profile("dev")
    @PostMapping("/run-expiration-check")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lancer manuellement le job de vérification d'expiration (DEV seulement)")
    public ResponseEntity<String> triggerExpirationCheck() {
        scheduler.checkExpiredInsurances();
        return ResponseEntity.ok("Job d'expiration lancé manuellement avec succès ! Vérifiez les logs.");
    }
    @PostMapping("/{id}/renew")
    @Profile("dev")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Renouveler une police d'assurance ")
    public ResponseEntity<Insurance> renewInsurance(
            @PathVariable Long id,
            @AuthenticationPrincipal User currentUser) {

        Insurance renewed = insuranceService.renewInsurance(id, currentUser);
        return ResponseEntity.ok(renewed);
    }
}