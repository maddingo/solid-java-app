package no.maddin.solid.myapp.tokenverifier.algorithm;

import no.maddin.solid.myapp.tokenverifier.cache.WebIDIssuersCache;
import no.maddin.solid.myapp.tokenverifier.type.SolidTokenVerificationException;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

/**
 * Retrieves trusted OIDC issuers from a WebID profile
 */
public class WebIDIssuerRetriever {
    private static final String SOLID_OIDC_ISSUER_PREDICATE = "http://www.w3.org/ns/solid/terms#oidcIssuer";

    private final WebIDIssuersCache cache;
    private final HttpClient httpClient;

    public WebIDIssuerRetriever(WebIDIssuersCache cache) {
        this.cache = cache;
        this.httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .build();
    }

    /**
     * Retrieve trusted OIDC issuers for a WebID
     *
     * @param webid WebID URI
     * @return List of trusted issuer URIs
     * @throws SolidTokenVerificationException if retrieval fails
     */
    public List<String> retrieveIssuers(String webid) throws SolidTokenVerificationException {
        // Check cache first
        List<String> cached = cache.get(webid);
        if (cached != null) {
            return cached;
        }

        // Fetch WebID profile and extract issuers
        List<String> issuers = fetchIssuersFromWebID(webid);

        // Cache the result
        cache.put(webid, issuers);

        return issuers;
    }

    /**
     * Fetch and parse WebID profile to extract OIDC issuers
     */
    private List<String> fetchIssuersFromWebID(String webid) throws SolidTokenVerificationException {
        try {
            // Fetch the WebID profile
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(webid))
                .header("Accept", "text/turtle, application/ld+json, application/rdf+xml")
                .GET()
                .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                throw new SolidTokenVerificationException(
                    "Failed to fetch WebID profile: HTTP " + response.statusCode()
                );
            }

            // Parse RDF and extract issuer URIs
            return parseIssuersFromRDF(webid, response.body(), getContentType(response));

        } catch (IOException | InterruptedException e) {
            throw new SolidTokenVerificationException("Failed to retrieve WebID profile", e);
        }
    }

    /**
     * Parse RDF content and extract OIDC issuer URIs
     */
    private List<String> parseIssuersFromRDF(String webid, String rdfContent, String contentType)
            throws SolidTokenVerificationException {
        try {
            Model model = ModelFactory.createDefaultModel();

            // Determine RDF format
            String lang = getRDFLanguage(contentType);
            model.read(new java.io.StringReader(rdfContent), webid, lang);

            // Extract issuer URIs
            List<String> issuers = new ArrayList<>();
            Resource webidResource = model.getResource(webid);

            var issuerProperty = model.getProperty(SOLID_OIDC_ISSUER_PREDICATE);
            var statements = webidResource.listProperties(issuerProperty);

            while (statements.hasNext()) {
                RDFNode node = statements.next().getObject();
                if (node.isURIResource()) {
                    issuers.add(node.asResource().getURI());
                }
            }

            if (issuers.isEmpty()) {
                throw new SolidTokenVerificationException(
                    "No OIDC issuers found in WebID profile: " + webid
                );
            }

            return issuers;

        } catch (Exception e) {
            throw new SolidTokenVerificationException("Failed to parse WebID RDF profile", e);
        }
    }

    /**
     * Get content type from HTTP response
     */
    private String getContentType(HttpResponse<String> response) {
        return response.headers()
            .firstValue("Content-Type")
            .orElse("text/turtle");
    }

    /**
     * Map content type to Jena RDF language string
     */
    private String getRDFLanguage(String contentType) {
        if (contentType.contains("turtle")) {
            return "TURTLE";
        } else if (contentType.contains("rdf+xml")) {
            return "RDF/XML";
        } else if (contentType.contains("ld+json")) {
            return "JSON-LD";
        } else if (contentType.contains("n3")) {
            return "N3";
        }
        return "TURTLE"; // default
    }
}
