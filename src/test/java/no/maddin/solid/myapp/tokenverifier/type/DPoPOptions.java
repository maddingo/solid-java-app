package no.maddin.solid.myapp.tokenverifier.type;

/**
 * Options for DPoP verification
 *
 * @param header DPoP header value
 * @param method HTTP request method
 * @param url Request URL
 */
public record DPoPOptions(
    String header,
    RequestMethod method,
    String url
) {}
