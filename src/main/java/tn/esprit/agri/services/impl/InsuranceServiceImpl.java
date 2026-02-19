package tn.esprit.agri.services.impl;



import com.lowagie.text.*;

import com.lowagie.text.pdf.PdfWriter;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.agri.entities.Insurance;
import tn.esprit.agri.entities.InsuranceRequest;
import tn.esprit.agri.entities.User;
import tn.esprit.agri.entities.enums.CoverageType;
import tn.esprit.agri.entities.enums.InsuranceStatus;
import tn.esprit.agri.entities.enums.Role;
import tn.esprit.agri.repositories.InsuranceRepository;
import tn.esprit.agri.services.IInsuranceService;
import com.lowagie.text.Document;               // ← encore utilisé dans OpenPDF 2.x
import com.lowagie.text.Paragraph;

import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;

import com.lowagie.text.pdf.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.common.BitMatrix;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;

@Service
@RequiredArgsConstructor
public class InsuranceServiceImpl implements IInsuranceService {

    private final InsuranceRepository insuranceRepository;
    private final JavaMailSender mailSender;

    @Override
    public List<Insurance> findActiveByUser(User user) {
        return insuranceRepository.findByUserAndStatus(user, InsuranceStatus.ACTIVE);
    }

    @Override
    public Insurance findById(Long id) {
        return insuranceRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Police d'assurance non trouvée avec l'ID : " + id));
    }
    private String getFullName(User user) {
        if (user == null) return "Non renseigné";

        String first = user.getFirstName() != null ? user.getFirstName().trim() : "";
        String last  = user.getLastName() != null ? user.getLastName().trim() : "";

        String full = (first + " " + last).trim();
        return full.isEmpty() ? "Non renseigné" : full;
    }
    @Override
    public byte[] generateInsuranceCertificatePdf(Insurance insurance, String lang) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4);
            PdfWriter writer = PdfWriter.getInstance(document, baos);

            // Activation RTL pour l'arabe
            boolean isArabic = "ar".equalsIgnoreCase(lang != null ? lang.trim() : "");
            if (isArabic) {
                writer.setRunDirection(PdfWriter.RUN_DIRECTION_RTL);
            }

            document.open();

            // -----------------------------------------------------------------
            // Chargement des polices (assure-toi que ces fichiers existent dans src/main/resources/fonts/)
            // -----------------------------------------------------------------
            BaseFont bfLatinRegular;
            BaseFont bfLatinBold;
            BaseFont bfArabicRegular;
            BaseFont bfArabicBold;

            try {
                bfLatinRegular  = BaseFont.createFont("/fonts/NotoSans-Regular.ttf",  BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
                bfLatinBold     = BaseFont.createFont("/fonts/NotoSans-Bold.ttf",     BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
                bfArabicRegular = BaseFont.createFont("/fonts/NotoNaskhArabic-Regular.ttf", BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
                bfArabicBold    = BaseFont.createFont("/fonts/NotoNaskhArabic-Bold.ttf",    BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            } catch (Exception e) {
                // Fallback en cas de problème de chargement des polices
                bfLatinRegular  = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
                bfLatinBold     = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
                bfArabicRegular = bfLatinRegular;
                bfArabicBold    = bfLatinBold;
            }

            // Sélection des polices selon la langue
            BaseFont titleBase   = isArabic ? bfArabicBold    : bfLatinBold;
            BaseFont subBase     = isArabic ? bfArabicRegular : bfLatinRegular;
            BaseFont labelBase   = isArabic ? bfArabicBold    : bfLatinBold;
            BaseFont valueBase   = isArabic ? bfArabicRegular : bfLatinRegular;
            BaseFont signBase    = isArabic ? bfArabicRegular : BaseFont.createFont(BaseFont.TIMES_ROMAN, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
            BaseFont qrTextBase  = isArabic ? bfArabicRegular : bfLatinRegular;
            BaseFont footerBase  = isArabic ? bfArabicRegular : bfLatinRegular;

            Font titleFont   = new Font(titleBase,   18, Font.BOLD);
            Font subFont     = new Font(subBase,     12, Font.NORMAL);
            Font labelFont   = new Font(labelBase,   11, Font.BOLD);
            Font valueFont   = new Font(valueBase,   11, Font.NORMAL);
            Font signFont    = new Font(signBase,    14, Font.ITALIC);
            Font qrTxtFont   = new Font(qrTextBase,   9, Font.NORMAL);
            Font footerFont  = new Font(footerBase,   8, Font.ITALIC);

            // ESPACEMENT HAUT
            document.add(new Paragraph("\n\n"));

            // TITRE
            String titleText = getLocalizedTitle(lang);
            Paragraph title = new Paragraph(titleText, titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            document.add(title);
            document.add(new Paragraph("\n"));

            // SOUS-TITRE
            String subText = getLocalizedSubTitle(lang);
            Paragraph sub = new Paragraph(subText, subFont);
            sub.setAlignment(Element.ALIGN_CENTER);
            document.add(sub);
            document.add(new Paragraph("\n"));

            // LIGNE SÉPARATION
            Paragraph sep = new Paragraph("───────────────────────────────────────────────");
            sep.setAlignment(Element.ALIGN_CENTER);
            document.add(sep);
            document.add(new Paragraph("\n"));

            // TABLEAU
            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(80);
            table.setSpacingBefore(10);
            table.setSpacingAfter(20);

            if (isArabic) {
                table.setRunDirection(PdfWriter.RUN_DIRECTION_RTL);
            }

            String[][] rows = getLocalizedRows(insurance, lang);

            for (String[] row : rows) {
                PdfPCell label = new PdfPCell(new Paragraph(row[0], labelFont));
                label.setPadding(8);
                label.setBorderWidth(0.5f);
                label.setHorizontalAlignment(isArabic ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);

                PdfPCell value = new PdfPCell(new Paragraph(row[1], valueFont));
                value.setPadding(8);
                value.setBorderWidth(0.5f);
                value.setHorizontalAlignment(Element.ALIGN_LEFT); // valeurs souvent LTR

                table.addCell(label);
                table.addCell(value);
            }
            document.add(table);

            // ESPACE
            document.add(new Paragraph("\n\n\n"));

            // SIGNATURE + QR
            PdfPTable signQr = new PdfPTable(2);
            signQr.setWidthPercentage(80);

            // Signature
            PdfPCell signCell = new PdfPCell();
            signCell.setBorder(Rectangle.NO_BORDER);
            signCell.setHorizontalAlignment(isArabic ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);

            String signName = getLocalizedSignatureName(lang);
            Paragraph signTextP = new Paragraph(signName, signFont);
            signCell.addElement(signTextP);

            Paragraph trait = new Paragraph("______________________________");
            trait.setAlignment(isArabic ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
            signCell.addElement(trait);

            signQr.addCell(signCell);

            // QR
            PdfPCell qrCell = new PdfPCell();
            qrCell.setBorder(Rectangle.NO_BORDER);
            qrCell.setHorizontalAlignment(isArabic ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);

            String verifyUrl = "http://localhost:8081/f/api/insurances/verify?policy=" + insurance.getPolicyNumber();
            QRCodeWriter qrWriter = new QRCodeWriter();
            BitMatrix matrix = qrWriter.encode(verifyUrl, BarcodeFormat.QR_CODE, 100, 100);
            BufferedImage qrImg = new BufferedImage(100, 100, BufferedImage.TYPE_BYTE_BINARY);
            for (int x = 0; x < 100; x++) {
                for (int y = 0; y < 100; y++) {
                    qrImg.setRGB(x, y, matrix.get(x, y) ? 0x000000 : 0xFFFFFF);
                }
            }
            Image qrImage = Image.getInstance(qrImg, null);
            qrImage.scaleAbsolute(80, 80);
            qrCell.addElement(qrImage);

            String qrLabel = getLocalizedQrLabel(lang);
            Paragraph qrTxt = new Paragraph(qrLabel, qrTxtFont);
            qrTxt.setAlignment(Element.ALIGN_CENTER);
            qrCell.addElement(qrTxt);

            signQr.addCell(qrCell);
            document.add(signQr);

            // PIED DE PAGE
            String footerText = getLocalizedFooter(lang);
            Paragraph footer = new Paragraph(footerText, footerFont);
            footer.setAlignment(Element.ALIGN_CENTER);
            footer.setSpacingBefore(40);
            document.add(footer);

            document.close();
            return baos.toByteArray();

        } catch (Exception e) {
            throw new RuntimeException("Erreur lors de la génération du PDF : " + e.getMessage(), e);
        }
    }

    // Helpers de traduction
    private String getLocalizedTitle(String lang) {
        if ("ar".equalsIgnoreCase(lang)) return "شهادة التأمين";
        if ("en".equalsIgnoreCase(lang)) return "INSURANCE CERTIFICATE";
        return "CERTIFICAT D'ASSURANCE";
    }

    private String getLocalizedSubTitle(String lang) {
        if ("ar".equalsIgnoreCase(lang)) return "أغري بروتكت";
        return "AGRI PROTECT";
    }

    private String getLocalizedSignatureName(String lang) {
        if ("ar".equalsIgnoreCase(lang)) return "ج. بن جنّات\nالمدير التقني";
        if ("en".equalsIgnoreCase(lang)) return "G. Ben Jannet\nTechnical Director";
        return "G. Ben Jannet\nDirecteur Technique";
    }

    private String getLocalizedQrLabel(String lang) {
        if ("ar".equalsIgnoreCase(lang)) return "امسح للتحقق";
        if ("en".equalsIgnoreCase(lang)) return "Scan to verify";
        return "Scanner pour vérification";
    }

    private String getLocalizedFooter(String lang) {
        if ("ar".equalsIgnoreCase(lang)) return "وثيقة مولدة تلقائياً بواسطة أغري بروتكت";
        if ("en".equalsIgnoreCase(lang)) return "Document automatically generated by AgriProtect";
        return "Document généré automatiquement par AgriProtect";
    }

    private String[][] getLocalizedRows(Insurance insurance, String lang) {
        boolean isAr = "ar".equalsIgnoreCase(lang);
        boolean isEn = "en".equalsIgnoreCase(lang);

        return new String[][] {
                {isAr ? "رقم الوثيقة"          : (isEn ? "Policy Number"       : "Numéro de police"), insurance.getPolicyNumber() != null ? insurance.getPolicyNumber() : "—"},
                {isAr ? "المؤمن له"            : (isEn ? "Insured"             : "Assuré"), getFullName(insurance.getUser())},
                {isAr ? "البريد الإلكتروني"    : (isEn ? "Email"              : "Email"), insurance.getUser().getEmail() != null ? insurance.getUser().getEmail() : "—"},
                {isAr ? "نوع التغطية"          : (isEn ? "Coverage Type"       : "Type de couverture"), insurance.getCoverageType() != null ? insurance.getCoverageType().name() : "—"},
                {isAr ? "المبلغ المؤمن عليه"   : (isEn ? "Insured Amount"      : "Montant assuré"), String.format("%,.2f TND", insurance.getInsuredAmount() != null ? insurance.getInsuredAmount() : 0.0)},
                {isAr ? "الاشتراك السنوي"      : (isEn ? "Annual Premium"      : "Prime annuelle"), String.format("%,.2f TND", insurance.getPremiumAmount() != null ? insurance.getPremiumAmount() : 0.0)},
                {isAr ? "تاريخ البدء"           : (isEn ? "Start Date"          : "Date de début"), insurance.getStartDate() != null ? insurance.getStartDate().toString() : "—"},
                {isAr ? "تاريخ الانتهاء"        : (isEn ? "End Date"            : "Date de fin"), insurance.getEndDate() != null ? insurance.getEndDate().toString() : "—"},
                {isAr ? "الحالة"                : (isEn ? "Status"              : "Statut"), insurance.getStatus() != null ? insurance.getStatus().name() : "—"}
        };
    }
    @Override
    public Optional<Insurance> findByPolicyNumber(String policyNumber) {
        return insuranceRepository.findByPolicyNumber(policyNumber);
    }

    @Override
    public Insurance save(Insurance insurance) {
        return insuranceRepository.save(insurance);
    }
    @Override
    public Insurance renewInsurance(Long insuranceId, User currentUser) {
        // Récupération de l'ancienne police
        Insurance oldInsurance = findById(insuranceId);

        // Vérification d'accès (même logique que dans le controller)
        if (currentUser.getRole() != Role.ADMIN &&
                !oldInsurance.getUser().getId().equals(currentUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Vous n'êtes pas autorisé à renouveler cette police");
        }

        // Vérifier si la police est encore active
        if (oldInsurance.getStatus() == InsuranceStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La police est encore active, renouvellement non nécessaire");
        }

        // Création de la nouvelle police basée sur l'ancienne
        Insurance newInsurance = new Insurance();
        newInsurance.setUser(oldInsurance.getUser());
        newInsurance.setPolicyNumber(generateNewPolicyNumber()); // méthode helper ci-dessous
        newInsurance.setCoverageType(oldInsurance.getCoverageType());
        newInsurance.setInsuredAmount(oldInsurance.getInsuredAmount());

        // Recalcul de la prime : +10% (simple multiplication avec Double)
        Double oldPremium = oldInsurance.getPremiumAmount();
        Double newPremium = (oldPremium != null) ? oldPremium * 1.10 : null;
        newInsurance.setPremiumAmount(newPremium);

        // Dates : prolongation de 1 an à partir de la fin précédente
        LocalDate newEndDate = oldInsurance.getEndDate().plusYears(1);
        newInsurance.setStartDate(oldInsurance.getEndDate().plusDays(1)); // lendemain de l'expiration
        newInsurance.setEndDate(newEndDate);
        newInsurance.setStatus(InsuranceStatus.ACTIVE);

        // Sauvegarde de la nouvelle police
        Insurance saved = insuranceRepository.save(newInsurance);

        // Optionnel : marquer l'ancienne comme "renouvelée" (si tu ajoutes ce statut dans l'enum)
        // oldInsurance.setStatus(InsuranceStatus.EXPIRED_RENEWED);
        // insuranceRepository.save(oldInsurance);

        // Envoi de l'email de confirmation
        sendRenewalConfirmationEmail(saved, currentUser);

        return saved;
    }

    private String generateNewPolicyNumber() {
        // Exemple simple : AGRI-YYYYMMDD-XXXX (XXXX = random 4 chiffres)
        return "AGRI-" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd")) + "-" +
                String.format("%04d", new Random().nextInt(10000));
    }

    private void sendRenewalConfirmationEmail(Insurance insurance, User farmer) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(farmer.getEmail());
        message.setFrom("agriprotect71@gmail.com");
        message.setSubject("Renouvellement confirmé - Police n° " + insurance.getPolicyNumber());

        String text = String.format(
                "Bonjour %s,\n\n" +
                        "Votre police d'assurance a été renouvelée avec succès !\n" +
                        "Nouveau numéro de police : %s\n" +
                        "Validité : du %s au %s\n" +
                        "Montant de la prime : %,.2f TND\n\n" +
                        "Merci de votre confiance.\nL'équipe AgriProtect",
                getFullName(farmer),
                insurance.getPolicyNumber(),
                insurance.getStartDate(),
                insurance.getEndDate(),
                insurance.getPremiumAmount()
        );

        message.setText(text);
        mailSender.send(message);  // ou injecte ton IEmailService
    }

    @Override
    public Page<Insurance> advancedSearch(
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
            Pageable pageable) {

        // Initialisation vide (corrige l'ambiguïté where)
        Specification<Insurance> spec = (root, query, cb) -> null;

        // Numéro de police (partiel, insensible à la casse)
        if (StringUtils.hasText(policyNumber)) {
            spec = spec.and((root, query, cb) ->
                    cb.like(cb.lower(root.get("policyNumber")), "%" + policyNumber.toLowerCase() + "%"));
        }

        // Statut police
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }

        // Type de couverture
        if (coverageType != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("coverageType"), coverageType));
        }

        // Montant assuré min / max
        if (insuredAmountMin != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("insuredAmount"), insuredAmountMin));
        }
        if (insuredAmountMax != null) {
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.get("insuredAmount"), insuredAmountMax));
        }

        // Recherche sur User (email, prénom, nom, téléphone)
        if (StringUtils.hasText(userEmail) || StringUtils.hasText(userFirstName) ||
                StringUtils.hasText(userLastName) || StringUtils.hasText(userPhone)) {

            spec = spec.and((root, query, cb) -> {
                Join<Insurance, User> userJoin = root.join("user");

                List<Predicate> predicates = new ArrayList<>();

                if (StringUtils.hasText(userEmail)) {
                    predicates.add(cb.like(cb.lower(userJoin.get("email")), "%" + userEmail.toLowerCase() + "%"));
                }
                if (StringUtils.hasText(userFirstName)) {
                    predicates.add(cb.like(cb.lower(userJoin.get("firstName")), "%" + userFirstName.toLowerCase() + "%"));
                }
                if (StringUtils.hasText(userLastName)) {
                    predicates.add(cb.like(cb.lower(userJoin.get("lastName")), "%" + userLastName.toLowerCase() + "%"));
                }
                if (StringUtils.hasText(userPhone)) {
                    predicates.add(cb.like(userJoin.get("phoneNumber"), "%" + userPhone + "%"));
                }

                return cb.and(predicates.toArray(new Predicate[0]));
            });
        }

        // Date de création demande
        if (requestDateFrom != null || requestDateTo != null) {
            spec = spec.and((root, query, cb) -> {
                Join<Insurance, InsuranceRequest> requestJoin = root.join("request");

                List<Predicate> predicates = new ArrayList<>();

                if (requestDateFrom != null) {
                    predicates.add(cb.greaterThanOrEqualTo(requestJoin.get("requestDate"), requestDateFrom.atStartOfDay()));
                }
                if (requestDateTo != null) {
                    predicates.add(cb.lessThanOrEqualTo(requestJoin.get("requestDate"), requestDateTo.atTime(23, 59, 59)));
                }

                return cb.and(predicates.toArray(new Predicate[0]));
            });
        }

        return insuranceRepository.findAll(spec, pageable);
    }
}
