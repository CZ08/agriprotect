package tn.esprit.agri.entities.enums;

public enum InsuranceStatus {
    ACTIVE,      // police en cours
    EXPIRED,     // date de fin dépassée
    CLAIMED,     // sinistre déclaré
    PAID_OUT,    // indemnisation versée
    CANCELLED    // résiliée avant terme
}