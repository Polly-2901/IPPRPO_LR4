package org.example;

import config.ApplicationConfig;
import config.ConfigurationException;
import io.micrometer.prometheus.PrometheusConfig;
import io.micrometer.prometheus.PrometheusMeterRegistry;
import model.Book;
import monitoring.MetricsServer;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import repository.IBookRepository;
import service.ConsoleNotificationService;
import service.Library;
import service.NotificationService;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class Main {
    private static final Logger logger = LoggerFactory.getLogger(Main.class);
    private static final String APP_VERSION = "1.3.0";

    public static void main(String[] args) throws IOException, InterruptedException {
        ApplicationConfig config;
        try {
            config = ApplicationConfig.loadDefault();
        } catch (ConfigurationException ex) {
            logger.error("Configuration loading failed: {}", ex.getMessage());
            System.err.println("[CONFIG ERROR] " + ex.getMessage());
            System.exit(1);
            return;
        }

        logger.info("=== Starting Library Application (v{}) ===", APP_VERSION);
        logger.info("Environment: {}, maxBooksPerReader: {}, loanPeriodDays: {}",
                config.getEnvironment(), config.getMaxBooksPerReader(), config.getLoanPeriodDays());

        PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
        MetricsServer metricsServer = null;
        boolean demoMode = Boolean.parseBoolean(System.getProperty("app.demo", "false"));

        if (!demoMode) {
            metricsServer = new MetricsServer(8081, registry);
            metricsServer.start();
            MetricsServer serverToStop = metricsServer;
            Runtime.getRuntime().addShutdownHook(new Thread(serverToStop::stop));
        }

        IBookRepository repository = new InMemoryBookRepository();
        NotificationService notificationService = new ConsoleNotificationService();
        Library library = new Library(repository, registry, config, notificationService);

        // Demonstrate configuration impact on issuing books to reader 101
        boolean b1 = library.issueBook(1, 101);
        boolean b2 = library.issueBook(2, 101);
        boolean b3 = library.issueBook(3, 101);

        System.out.println("Issue book 1 to reader 101: " + b1
                + " (loan period: " + repository.findById(1).map(Book::getLoanDays).orElse(0) + " days)");
        System.out.println("Issue book 2 to reader 101: " + b2
                + " (loan period: " + repository.findById(2).map(Book::getLoanDays).orElse(0) + " days)");
        System.out.println("Issue book 3 to reader 101 (rejected in test due to limit 2, succeeds in dev): " + b3);

        int expectedIssuedCount = Math.min(3, config.getMaxBooksPerReader());
        long actualIssuedCount = repository.findAll().stream()
                .filter(Book::isIssued)
                .count();

        if (actualIssuedCount != expectedIssuedCount) {
            logger.error("[SMOKE-CHECK FAILED] Expected issued books: {}, but got: {}",
                    expectedIssuedCount, actualIssuedCount);
            if (metricsServer != null) {
                metricsServer.stop();
            }
            System.exit(1);
        }

        // Demonstrate negative scenario (invalid bookId) without crashing the app
        library.issueBook(-1, 101);

        // Demonstrate loan extension using secret from environment variable (without printing the secret)
        if (StringUtils.isNotBlank(config.getRenewalAccessToken())) {
            boolean extended = library.extendLoanPeriod(1, 5, config.getRenewalAccessToken());
            System.out.println("Extend loan period for book 1 with test secret from env: " + extended
                    + " (new loan period: " + repository.findById(1).map(Book::getLoanDays).orElse(0) + " days)");
        } else {
            logger.info("Test renewal key not provided - loan extension skipped.");
        }

        if (demoMode) {
            logger.info("=== Demo scenario and Smoke Verification completed successfully ===");
            return;
        }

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