package me.everyone.silentium.client.util.font;

@dev.raiska.j2c.NativeAnnotation
public enum FontWeight {
    THIN("thin"),
    EXTRA_LIGHT("extralight"),
    LIGHT("light"),
    REGULAR("regular"),
    MEDIUM("medium"),
    SEMI_BOLD("semibold"),
    BOLD("bold"),
    EXTRA_BOLD("extrabold"),
    BLACK("black"),
    ITALIC("italic");

    private final String fileToken;

    FontWeight(String fileToken) {
        this.fileToken = fileToken;
    }

    public String getFileToken() {
        return fileToken;
    }

    public static FontWeight fromFileName(String fileName) {
        String normalized = fileName.toLowerCase();

        for (FontWeight weight : values()) {
            if (normalized.endsWith("-" + weight.fileToken) || normalized.contains("-" + weight.fileToken + "italic")) {
                return weight;
            }
        }

        return REGULAR;
    }
}
