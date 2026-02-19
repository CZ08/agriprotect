package tn.esprit.agri.schedulers;  // ou tn.esprit.agri.services.impl

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.agri.entities.Insurance;
import tn.esprit.agri.entities.User;
import tn.esprit.agri.entities.enums.InsuranceStatus;
import tn.esprit.agri.repositories.InsuranceRepository;
import tn.esprit.agri.services.IEmailService;
import tn.esprit.agri.services.IInsuranceService;

import java.time.LocalDate;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class InsuranceExpirationScheduler {

    private final InsuranceRepository insuranceRepository;
    private final IInsuranceService insuranceService;
    private final IEmailService emailService;

    /**
     * Job quotidien : vérifie les polices expirées et les met à jour + notifie les farmers
     * Exécuté tous les jours à 00:05 (minuit + 5 min)
     * Alternative : "@midnight" si Spring >= 5.3
     */
    @Scheduled(cron = "0 5 0 * * *")   // 00:05 tous les jours
    // @Scheduled(cron = "@midnight")   // plus lisible si Spring récent
    @Transactional  // Assure l'intégrité (update + email dans une tx si besoin)
    public void checkExpiredInsurances() {
        log.info("Début du job quotidien d'expiration des polices d'assurance");

        LocalDate today = LocalDate.now();

        List<Insurance> expiredList = insuranceRepository.findExpiredActiveInsurances(
                InsuranceStatus.ACTIVE,
                today
        );

        if (expiredList.isEmpty()) {
            log.info("Aucune police active expirée aujourd'hui");
            return;
        }

        log.info("Trouvé {} polices expirées à traiter", expiredList.size());

        int updated = 0;
        int notified = 0;

        for (Insurance insurance : expiredList) {
            try {
                // Mise à jour statut
                insurance.setStatus(InsuranceStatus.EXPIRED);
                insuranceService.save(insurance);
                updated++;

                // Notification
                User farmer = insurance.getUser();
                if (farmer != null) {
                    emailService.sendExpirationNotification(insurance, farmer);
                    notified++;
                }

            } catch (Exception ex) {
                log.error("Erreur traitement police {} : {}", insurance.getPolicyNumber(), ex.getMessage(), ex);
                // Continue avec les suivantes (pas de rollback global)
            }
        }

        log.info("Job terminé : {} polices passées à EXPIRED, {} notifications envoyées", updated, notified);
    }
}