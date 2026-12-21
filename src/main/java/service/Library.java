package service;

import config.ApplicationConfig;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import model.Book;
import service.NotificationService;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import repository.IBookRepository;

import java.util.Optional;

public class Library {
    private static final Logger logger = LoggerFactory.getLogger(Library.class);
    private final IBookRepository bookRepository;
    private final ApplicationConfig config;
    private final NotificationService notificationService;

    private final Counter operationsTotal;
    private final Counter operationsSuccessTotal;
    private final Counter operationsErrorTotal;
    private final Counter applicationErrorsTotal;
    private final Counter bookIssueSuccessTotal;
    private final Counter bookReturnSuccessTotal;
    private final Counter bookUnavailableTotal;
    private final Counter notificationFailureTotal;
    private final Timer operationDuration;
    private final MeterRegistry registry;

    public Library(IBookRepository bookRepository, MeterRegistry registry, ApplicationConfig config) {
        this(bookRepository, registry, config, null);
    }

    public Library(IBookRepository bookRepository, MeterRegistry registry, ApplicationConfig config,
                   NotificationService notificationService) {
        this.bookRepository = bookRepository;
        this.registry = registry;
        this.config = config;
        this.notificationService = notificationService;

        this.operationsTotal = Counter.builder("application_operations_total")
                .description("Total number of library operations")
                .register(registry);

        this.operationsSuccessTotal = Counter.builder("application_operations_success_total")
                .description("Total number of successful library operations")
                .register(registry);

        this.operationsErrorTotal = Counter.builder("application_operations_error_total")
                .description("Total number of failed or invalid library operations")
                .register(registry);

        this.applicationErrorsTotal = Counter.builder("application_errors_total")
                .description("Total number of errors and exceptions detected by the application")
                .register(registry);

        this.bookIssueSuccessTotal = Counter.builder("library_book_issue_success_total")
                .description("Total number of successfully issued books")
                .register(registry);

        this.bookReturnSuccessTotal = Counter.builder("library_book_return_success_total")
                .description("Total number of successfully returned books")
                .register(registry);

        this.bookUnavailableTotal = Counter.builder("library_book_unavailable_total")
                .description("Total attempts to operate on an unavailable or already issued book")
                .register(registry);

        this.notificationFailureTotal = Counter.builder("library_notification_failures_total")
                .description("Total number of notification delivery failures")
                .register(registry);

        this.operationDuration = Timer.builder("library_operation_duration_seconds")
                .description("Duration of library operations")
                .register(registry);
    }

    public boolean issueBook(Integer bookId, Integer readerId) {
        return operationDuration.record(() -> {
            operationsTotal.increment();
            logger.info("Book issue started: bookId={}, readerId={}", bookId, readerId);

            if (bookId == null || bookId <= 0) {
                operationsErrorTotal.increment();
                applicationErrorsTotal.increment();
                logger.warn("Invalid bookId for issue operation: {}", bookId);
                return false;
            }

            if (readerId == null || readerId <= 0) {
                operationsErrorTotal.increment();
                applicationErrorsTotal.increment();
                logger.warn("Invalid readerId for issue operation: bookId={}, readerId={}", bookId, readerId);
                return false;
            }

            Optional<Book> optionalBook = bookRepository.findById(bookId);
            if (optionalBook.isEmpty()) {
                operationsErrorTotal.increment();
                applicationErrorsTotal.increment();
                bookUnavailableTotal.increment();
                logger.warn("Attempt to issue non-existent book with id: {}", bookId);
                return false;
            }

            Book book = optionalBook.get();

            if (StringUtils.isBlank(book.getTitle())) {
                operationsErrorTotal.increment();
                applicationErrorsTotal.increment();
                logger.error("Failed to process book operation due to empty title for id: {}", bookId);
                return false;
            }

            if (book.isIssued()) {
                operationsErrorTotal.increment();
                applicationErrorsTotal.increment();
                bookUnavailableTotal.increment();
                logger.warn("Attempt to issue already booked/unavailable book: {}", book.getTitle());
                return false;
            }

            long activeBooksForReader = bookRepository.findAll().stream()
                    .filter(b -> b.isIssued() && readerId.equals(b.getCurrentReaderId()))
                    .count();

            if (activeBooksForReader >= config.getMaxBooksPerReader()) {
                operationsErrorTotal.increment();
                applicationErrorsTotal.increment();
                logger.warn("Reader {} reached max books limit ({}) in environment '{}'",
                        readerId, config.getMaxBooksPerReader(), config.getEnvironment());
                return false;
            }

            book.setIssued(true);
            book.setCurrentReaderId(readerId);
            book.setLoanDays(config.getLoanPeriodDays());
            bookRepository.save(book);

            operationsSuccessTotal.increment();
            bookIssueSuccessTotal.increment();
            logger.info("Book '{}' issued to reader {} for {} days [env={}]",
                    book.getTitle(), readerId, config.getLoanPeriodDays(), config.getEnvironment());

            sendNotificationSafely("Book '" + book.getTitle() + "' issued to reader " + readerId);
            return true;
        });
    }

    public boolean returnBook(Integer bookId) {
        return operationDuration.record(() -> {
            operationsTotal.increment();
            logger.info("Book return started: bookId={}", bookId);

            if (bookId == null || bookId <= 0) {
                operationsErrorTotal.increment();
                applicationErrorsTotal.increment();
                logger.warn("Invalid bookId for return operation: {}", bookId);
                return false;
            }

            Optional<Book> optionalBook = bookRepository.findById(bookId);
            if (optionalBook.isEmpty()) {
                operationsErrorTotal.increment();
                applicationErrorsTotal.increment();
                bookUnavailableTotal.increment();
                logger.warn("Attempt to return non-existent book with id: {}", bookId);
                return false;
            }

            Book book = optionalBook.get();

            if (!book.isIssued()) {
                operationsErrorTotal.increment();
                applicationErrorsTotal.increment();
                bookUnavailableTotal.increment();
                logger.warn("Attempt to return a book that was not issued: id {}", bookId);
                return false;
            }

            book.setIssued(false);
            book.setCurrentReaderId(null);
            book.setLoanDays(0);
            bookRepository.save(book);

            operationsSuccessTotal.increment();
            bookReturnSuccessTotal.increment();
            logger.info("Book successfully returned: {}", book.getTitle());

            sendNotificationSafely("Book '" + book.getTitle() + "' returned");
            return true;
        });
    }

    public boolean extendLoanPeriod(Integer bookId, int extraDays, String providedAccessToken) {
        return operationDuration.record(() -> {
            operationsTotal.increment();
            logger.info("Loan extension started: bookId={}, extraDays={}", bookId, extraDays);

            if (bookId == null || bookId <= 0) {
                operationsErrorTotal.increment();
                applicationErrorsTotal.increment();
                logger.warn("Invalid bookId={} for loan extension", bookId);
                return false;
            }

            if (extraDays <= 0) {
                operationsErrorTotal.increment();
                applicationErrorsTotal.increment();
                logger.warn("Invalid extraDays={} for loan extension of book {}", extraDays, bookId);
                return false;
            }

            String configuredSecret = config.getRenewalAccessToken();
            if (StringUtils.isBlank(configuredSecret) || !configuredSecret.equals(providedAccessToken)) {
                operationsErrorTotal.increment();
                applicationErrorsTotal.increment();
                logger.warn("Unauthorized attempt to extend loan period for book id: {}", bookId);
                return false;
            }

            Optional<Book> optionalBook = bookRepository.findById(bookId);
            if (optionalBook.isEmpty() || !optionalBook.get().isIssued()) {
                operationsErrorTotal.increment();
                applicationErrorsTotal.increment();
                bookUnavailableTotal.increment();
                logger.warn("Cannot extend loan period: book {} does not exist or is not issued", bookId);
                return false;
            }

            Book book = optionalBook.get();
            book.setLoanDays(book.getLoanDays() + extraDays);
            bookRepository.save(book);

            operationsSuccessTotal.increment();
            logger.info("Loan period for book '{}' extended by {} days (new loan period: {} days)",
                    book.getTitle(), extraDays, book.getLoanDays());
            return true;
        });
    }

    private void sendNotificationSafely(String message) {
        if (notificationService == null) {
            return;
        }
        try {
            notificationService.sendNotification(message);
        } catch (IllegalStateException ex) {
            notificationFailureTotal.increment();
            applicationErrorsTotal.increment();
            logger.error("Notification delivery failed, but main operation succeeded: {}", ex.getMessage());
        }
    }
}
