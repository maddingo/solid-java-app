package no.maddin.solid.myapp.tokenverifier.type;

/**
 * Solid authentication schemes
 */
public enum SolidAuthenticationScheme {
    BEARER("Bearer"),
    DPOP("DPoP");

    private final String value;

    SolidAuthenticationScheme(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static SolidAuthenticationScheme fromString(String value) {
        for (SolidAuthenticationScheme scheme : values()) {
            if (scheme.value.equalsIgnoreCase(value)) {
                return scheme;
            }
        }
        throw new IllegalArgumentException("Unknown authentication scheme: " + value);
    }
}
