package tn.esprit.agri.entities.enums;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Langue du certificat")
public enum Language {
    @Schema(description = "Français")
    FR("fr", "Français"),

    @Schema(description = "English")
    EN("en", "English"),

    @Schema(description = "Arabe")
    AR("ar", "Arabe");

    private final String code;
    private final String label;

    Language(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static Language fromCode(String code) {
        if (code == null) return FR;
        for (Language lang : values()) {
            if (lang.code.equalsIgnoreCase(code.trim())) {
                return lang;
            }
        }
        return FR; // fallback
    }
}