package no.maddin.solid.myapp;

import com.inrupt.client.Resource;
import com.inrupt.client.auth.Session;
import com.inrupt.client.solid.ForbiddenException;
import com.inrupt.client.solid.NotFoundException;
import com.inrupt.client.solid.SolidContainer;
import com.inrupt.client.solid.SolidSyncClient;
import com.inrupt.client.webid.WebIdProfile;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.rdf.api.RDFSyntax;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.web.bind.annotation.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@RequestMapping("/api")
@RestController
@Slf4j
@RequiredArgsConstructor(onConstructor_ = {@Autowired, @Lazy})
public class ExpenseController {

    private final SolidConfiguration.SessionFactory sessionFactory;

    /**
     * Note 3: SolidSyncClient.read()
     * Using the SolidSyncClient client.read() method, reads the user's WebID Profile document and returns the Pod URI(s).
     */
    @GetMapping("/pods")
    public Set<URI> getPods(@RequestParam(value = "webid", defaultValue = "") String webID) {
        log.debug("ExpenseController:: getPods");

        var id = sessionFactory.getSession().getId();
        log.debug("Session id: {}", id);
//        sessionFactory.getSession().getPrincipal()
//            .ifPresentOrElse(uri -> log.debug("User: {}", uri), () -> log.debug("No user"));
        try (final var container = client().read(URI.create(webID), SolidContainer.class)) {
            return container.getResources().stream()
                .map(Resource::getIdentifier)
                .map(Objects::toString)
                .map(URI::create)
                .collect(Collectors.toSet());
        }
    }
    /**
     * Note 4: SolidSyncClient.create()
     * Using the SolidSyncClient client.create() method,
     * - Saves the Expense as an RDF resource to the location specified in the Expense.identifier field.
     */
    @PostMapping(path = "/expenses/create")
    public Expense createExpense(@RequestBody Expense newExpense) {
        log.debug("ExpenseController:: createExpense");
        try (var createdExpense = client().create(newExpense)) {
            printExpenseAsTurtle(createdExpense);
            return createdExpense;
        }
    }

    /**
     * Note 5: SolidSyncClient.read()
     * Using the SolidSyncClient client.read() method,
     * - Reads the RDF resource into the Expense class.
     */
    @GetMapping("/expenses/get")
    public Expense getExpense(@RequestParam(value = "resourceURL", defaultValue = "") String resourceURL) {
        log.debug("ExpenseController:: getExpense");
        try (var resource = client().read(URI.create(resourceURL), Expense.class)) {
            return resource;
        } catch (NotFoundException e1) {
            // Errors if resource is not found
            log.debug(String.format("[%s] com.inrupt.client.solid.NotFoundException:: %s", e1.getStatusCode(), e1.getMessage()));
        } catch(ForbiddenException e2) {
            // Errors if user does not have access to read
            log.debug(String.format("[%s] com.inrupt.client.solid.ForbiddenException:: %s", e2.getStatusCode(), e2.getMessage()));
        } catch(Exception e) {
            log.error("read expense", e);
        }
        return null;
    }
    /**
     * Note 6: SolidSyncClient.update()
     * Using the SolidSyncClient client.update() method,
     * - Updates the Expense resource.
     */
    @PutMapping("/expenses/update")
    public Expense updateExpense(@RequestBody Expense expense) {
        log.debug("ExpenseController:: updateExpense");
        try(var updatedExpense = client().update(expense)) {
            printExpenseAsTurtle(updatedExpense);
            return updatedExpense;
        } catch (NotFoundException e1) {
            // Errors if resource is not found
            log.debug("[{}] com.inrupt.client.solid.NotFoundException:: {}", e1.getStatusCode(), e1.getMessage());
        } catch(ForbiddenException e2) {
            // Errors if user does not have access to read
            log.debug("[{}] com.inrupt.client.solid.ForbiddenException:: {}", e2.getStatusCode(), e2.getMessage());
        } catch(Exception e) {
            log.error("update expende", e);
        }
        return null;
    }
    /**
     * Note 7: SolidSyncClient.delete()
     * Using the SolidSyncClient client.delete() method,
     * - Deletes the resource located at the resourceURL.
     */
    @DeleteMapping("/expenses/delete")
    public void deleteExpense(@RequestParam(value = "resourceURL") String resourceURL) {
        log.debug("ExpenseController:: deleteExpense");
        try {
            client().delete(URI.create(resourceURL));
            // Alternatively, you can specify an Expense object to the delete method.
            // The delete method deletes  the Expense recorde located in the Expense.identifier field. 
            // For example: client.delete(new Expense(URI.create(resourceURL)));
        } catch (NotFoundException e1) {
            // Errors if resource is not found
            log.debug("[{}] com.inrupt.client.solid.NotFoundException:: {}", e1.getStatusCode(), e1.getMessage());
        } catch(ForbiddenException e2) {
            // Errors if user does not have access to read
            log.debug("[{}] com.inrupt.client.solid.ForbiddenException:: {}", e2.getStatusCode(), e2.getMessage());
        } catch(Exception e) {
            log.error("delete expense", e);
        }
    }
    /**
     * Note 8: Prints the expense resource in Turtle.
     */
    private void printExpenseAsTurtle(Expense expense) {
        log.debug("ExpenseController:: printExpenseAsTurtle");
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        try  {
            expense.serialize(RDFSyntax.TURTLE, content);
            log.debug(content.toString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            log.error("serialize tutrel", e);
        }
    }

    private SolidSyncClient client() {
        return SolidSyncClient.getClient().session(sessionFactory.getSession());
    }
}
