package no.maddin.solid.myapp.tokenverifier.type;

/**
 * Exception thrown when token verification fails
 */
public class SolidTokenVerificationException extends Exception {

    public SolidTokenVerificationException(String message) {
        super(message);
    }

    public SolidTokenVerificationException(String message, Throwable cause) {
        super(message, cause);
    }
}
