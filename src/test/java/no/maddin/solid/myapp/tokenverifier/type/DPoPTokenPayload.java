package no.maddin.solid.myapp.tokenverifier.type;

/**
 * Represents the payload of a DPoP (Demonstration of Proof-of-Possession) token
 *
 * @param htm HTTP request method
 * @param htu HTTP URI
 * @param iat Issued-at timestamp (Unix timestamp)
 * @param jti JWT ID for unique token identification
 * @param ath Optional access token hash for binding proof to access token
 */
public record DPoPTokenPayload(
    String htm,
    String htu,
    long iat,
    String jti,
    String ath
) {
    public DPoPTokenPayload(String htm, String htu, long iat, String jti) {
        this(htm, htu, iat, jti, null);
    }
}
