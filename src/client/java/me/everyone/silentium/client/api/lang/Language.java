package me.everyone.silentium.client.api.lang;

public enum Language {
    EU("eu", "EU"),
    RU("ru", "RU");

    private final String code;
    private final String label;

    Language(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String code() {
        return code;
    }

    public String label() {
        return label;
    }

    public static Language fromCode(String code) {
        if (code == null || code.isBlank()) {
            return EU;
        }
        String normalized = code.trim().toLowerCase();
        for (Language language : values()) {
            if (language.code.equals(normalized) || language.name().equalsIgnoreCase(normalized)) {
                return language;
            }
        }
        if (normalized.startsWith("en") || "eng".equals(normalized) || "english".equals(normalized)) {
            return EU;
        }
        if (normalized.startsWith("ru") || "russian".equals(normalized) || "рус".equals(normalized)) {
            return RU;
        }
        return EU;
    }
}
