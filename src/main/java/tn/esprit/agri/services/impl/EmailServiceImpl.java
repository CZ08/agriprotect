package tn.esprit.agri.services.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import tn.esprit.agri.entities.Insurance;
import tn.esprit.agri.entities.User;
import tn.esprit.agri.services.IEmailService;

@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements IEmailService {

    private final JavaMailSender mailSender;

    @Override
    public void sendExpirationNotification(Insurance insurance, User farmer) {
        if (farmer == null || farmer.getEmail() == null || farmer.getEmail().isBlank()) {
            return; // Pas d'email → skip silencieusement
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(farmer.getEmail());
        message.setFrom("agriprotect@gmail.com"); // ton compte App Password
        message.setSubject("Expiration de votre police d'assurance - AgriProtect");

        String fullName = getFullName(farmer); // réutilise ta méthode existante si tu veux la déplacer

        String text = String.format(
                "Bonjour %s,\n\n" +
                        "Votre police d'assurance n° %s a expiré le %s.\n" +
                        "Pour éviter toute interruption de couverture, veuillez contacter notre équipe pour le renouvellement.\n\n" +
                        "Cordialement,\nL'équipe AgriProtect\n\n" +
                        "AgriProtect - Protection des agriculteurs tunisiens",
                fullName,
                insurance.getPolicyNumber(),
                insurance.getEndDate()
        );

        message.setText(text);
        mailSender.send(message);
    }

    // Méthode helper (tu peux la déplacer dans une classe utilitaire si tu préfères)
    private String getFullName(User user) {
        if (user == null) return "Cher agriculteur";
        String first = user.getFirstName() != null ? user.getFirstName().trim() : "";
        String last = user.getLastName() != null ? user.getLastName().trim() : "";
        String full = (first + " " + last).trim();
        return full.isEmpty() ? "Cher agriculteur" : full;
    }
}