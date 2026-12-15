package org.example;

import config.ApplicationConfig;
import io.micrometer.prometheus.PrometheusConfig;
import io.micrometer.prometheus.PrometheusMeterRegistry;
import model.Book;
import monitoring.MetricsServer;
import org.apache.commons.lang3.StringUtils;
import repository.IBookRepository;
import service.Library;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class Main {
    private static final String APP_VERSION = "1.2.0-broken";

    public static void main(String[] args) throws IOException, InterruptedException {
        ApplicationConfig config = ApplicationConfig.loadDefault();

        System.out.println("=== Starting Library Application (v" + APP_VERSION + ") ===");
        System.out.println("Environment: " + config.getEnvironment());
        System.out.println("Max books per reader: " + config.getMaxBooksPerReader());
        System.out.println("Loan period (days): " + config.getLoanPeriodDays());

        PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
        MetricsServer metricsServer = null;
        boolean demoMode = Boolean.parseBoolean(System.getProperty("app.demo", "false"));

        if (!demoMode) {
            metricsServer = new MetricsServer(8081, registry);
            metricsServer.start();
        }

        IBookRepository repository = new InMemoryBookRepository();
        Library library = new Library(repository, registry, config);

        // Demonstrate configuration impact on issuing books to reader 101
        boolean b1 = library.issueBook(1, 101);
        boolean b2 = library.issueBook(2, 101);
        boolean b3 = library.issueBook(3, 101);

        System.out.println("Issue book 1 to reader 101: " + b1
                + " (loan period: " + repository.findById(1).map(Book::getLoanDays).orElse(0) + " days)");
        System.out.println("Issue book 2 to reader 101: " + b2
                + " (loan period: " + repository.findById(2).map(Book::getLoanDays).orElse(0) + " days)");
        System.out.println("Issue book 3 to reader 101 (rejected in test due to limit 2, succeeds in dev): " + b3);

        // Smoke verification of expected business rules for the selected environment
        int expectedIssuedCount = Math.min(3, config.getMaxBooksPerReader());
        long actualIssuedCount = repository.findAll().stream()
                .filter(Book::isIssued)
                .count();

        if (actualIssuedCount != expectedIssuedCount) {
            System.err.println("[SMOKE-CHECK FAILED] Expected issued books: "
                    + expectedIssuedCount + ", but got: " + actualIssuedCount);
            System.exit(1);
        }

        // Demonstrate loan extension using secret from environment variable (without printing the secret)
        if (StringUtils.isNotBlank(config.getRenewalAccessToken())) {
            boolean extended = library.extendLoanPeriod(1, 5, config.getRenewalAccessToken());
            System.out.println("Extend loan period for book 1 with test secret from env: " + extended
                    + " (new loan period: " + repository.findById(1).map(Book::getLoanDays).orElse(0) + " days)");
        } else {
            System.out.println("Test renewal key not provided - loan extension skipped.");
        }

        if (demoMode) {
            System.err.println("[SMOKE-CHECK FAILED] Simulated startup verification failure in v" + APP_VERSION);
            System.exit(1);
        }

//        if (demoMode) {
//            System.out.println("=== Demo scenario and Smoke Verification completed successfully ===");
//            return;
//        }

        System.out.println("Application started. Metrics available at http://localhost:8081/metrics");
        Thread.currentThread().join();
    }

    static class InMemoryBookRepository implements IBookRepository {
        private final Map<Integer, Book> storage = new HashMap<>();

        InMemoryBookRepository() {
            storage.put(1, new Book(1, "Clean Code", "Robert C. Martin"));
            storage.put(2, new Book(2, "Effective Java", "Joshua Bloch"));
            storage.put(3, new Book(3, "Refactoring", "Martin Fowler"));
        }

        @Override
        public Optional<Book> findById(Integer id) {
            return Optional.ofNullable(storage.get(id));
        }

        @Override
        public void save(Book book) {
            storage.put(book.getId(), book);
        }

        @Override
        public List<Book> findAll() {
            return new ArrayList<>(storage.values());
        }
    }
}
