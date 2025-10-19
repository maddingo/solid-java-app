package no.maddin.solid.myapp;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Date;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ContextConfiguration(classes = MyappApplication.class)
public class ExpenseControllerTest {

    @LocalServerPort
    private int port;

    private final TestRestTemplate client = new TestRestTemplate();

    @Test
    void getPodsWithoutAuth() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Accept", MediaType.APPLICATION_JSON_VALUE);
        HttpEntity<?> request = new HttpEntity<>(headers);

        var requestUri = UriComponentsBuilder.fromUriString("http://localhost:" + port)
            .path("/api/pods")
            .queryParam("webid", "https://martin.goldhahn.info/profile/card#me")
            .build().toUri();

        var response = client.exchange(requestUri, HttpMethod.GET, request, new ParameterizedTypeReference<List<Object>>() {
        });
        assertThat(response, notNullValue());
    }

    @Test
    void addNewExpense() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Accept", MediaType.APPLICATION_JSON_VALUE);
        Expense expense = new Expense(
            URI.create("https://martin.goldhahn.info/expense/1"),
            null,
            new Date(),
            "test",
            BigDecimal.valueOf(10),
            "NOK",
            "test"
        );
        HttpEntity<Expense> request = new HttpEntity<>(expense, headers);

        var requestUri = UriComponentsBuilder.fromUriString("http://localhost:" + port)
            .path("/api/expenses/create")
            .build().toUri();

        var response = client.exchange(requestUri, HttpMethod.POST, request, new ParameterizedTypeReference<Object>() {
        });

        assertThat(response, hasProperty("statusCode", equalTo(HttpStatus.OK)));
    }

    @Test
    void createExpense() {
        // First create an expense to ensure it exists
        HttpHeaders createHeaders = new HttpHeaders();
        createHeaders.set("Accept", MediaType.APPLICATION_JSON_VALUE);
        Expense expense = new Expense(
            URI.create("https://martin.goldhahn.info/expense/test-" + System.currentTimeMillis()),
            null,
            new Date(),
            "Test expense",
            BigDecimal.valueOf(10),
            "NOK",
            "test"
        );
        HttpEntity<Expense> createRequest = new HttpEntity<>(expense, createHeaders);

        var createUri = UriComponentsBuilder.fromUriString("http://localhost:" + port)
            .path("/api/expenses/create")
            .build().toUri();

        var createResponse = client.exchange(createUri, HttpMethod.POST, createRequest, Expense.class);

        // Only attempt to read if creation was successful
        if (createResponse.getStatusCode() == HttpStatus.OK && createResponse.getBody() != null) {
            HttpHeaders headers = new HttpHeaders();
            headers.set("Accept", MediaType.APPLICATION_JSON_VALUE);
            HttpEntity<?> request = new HttpEntity<>(headers);

            var requestUri = UriComponentsBuilder.fromUriString("http://localhost:" + port)
                .path("/api/expenses/get")
                .queryParam("resourceURL", expense.getIdentifier().toString())
                .build().toUri();

            var response = client.exchange(requestUri, HttpMethod.GET, request, Expense.class);
            assertThat(response, hasProperty("body", notNullValue()));
        } else {
            // If authentication fails, just verify the response is handled gracefully
            assertThat(createResponse.getStatusCode(), equalTo(HttpStatus.OK));
        }
    }
}