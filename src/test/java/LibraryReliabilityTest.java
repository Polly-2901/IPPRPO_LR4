import config.ApplicationConfig;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import model.Book;
import service.FailingNotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import repository.BookRepository;
import repository.IBookRepository;
import service.Library;

import static org.junit.jupiter.api.Assertions.*;

class LibraryReliabilityTest {
    private Library library;
    private IBookRepository repository;
    private SimpleMeterRegistry registry;
    private ApplicationConfig testConfig;

    @BeforeEach
    void setUp() {
        repository = new BookRepository();
        registry = new SimpleMeterRegistry();
        testConfig = new ApplicationConfig("test", 2, 14, "INFO", "dummy-secret-token");
        library = new Library(repository, registry, testConfig);
    }

    @Test
    @DisplayName("Reliability 1: Reject non-existent book and preserve repository state")
    void testIssueNonExistentBookKeepsStateUnchanged() {
        repository.save(new Book(1, "Clean Code", "Robert Martin"));
        long availableBefore = repository.findAll().stream().filter(b -> !b.isIssued()).count();

        boolean result = library.issueBook(999, 100);

        long availableAfter = repository.findAll().stream().filter(b -> !b.isIssued()).count();
        assertFalse(result, "Issuing non-existent book must fail");
        assertEquals(availableBefore, availableAfter, "Available books count must not change");
        assertEquals(1.0, registry.get("application_operations_error_total").counter().count());
    }

    @Test
    @DisplayName("Reliability 2: Reject negative and zero bookId/readerId")
    void testNegativeAndZeroIdsRejected() {
        repository.save(new Book(1, "Effective Java", "Joshua Bloch"));

        assertFalse(library.issueBook(-1, 100), "Negative bookId must be rejected");
        assertFalse(library.issueBook(0, 100), "Zero bookId must be rejected");
        assertFalse(library.issueBook(1, -5), "Negative readerId must be rejected");
        assertFalse(library.issueBook(1, 0), "Zero readerId must be rejected");
        assertFalse(library.issueBook(1, null), "Null readerId must be rejected");

        assertFalse(repository.findById(1).orElseThrow().isIssued(), "Book must remain available");
    }

    @Test
    @DisplayName("Reliability 3: Boundary value analysis for extraDays in extendLoanPeriod")
    void testExtendLoanPeriodBoundaryValues() {
        Book book = new Book(1, "Refactoring", "Martin Fowler");
        repository.save(book);
        library.issueBook(1, 100);

        assertFalse(library.extendLoanPeriod(1, -1, "dummy-secret-token"), "Negative extraDays must fail");
        assertFalse(library.extendLoanPeriod(1, 0, "dummy-secret-token"), "Zero extraDays must fail");
        assertEquals(14, book.getLoanDays(), "Loan days must remain unchanged after invalid extensions");

        assertTrue(library.extendLoanPeriod(1, 1, "dummy-secret-token"), "Minimum valid extraDays=1 must succeed");
        assertEquals(15, book.getLoanDays());
    }

    @Test
    @DisplayName("Reliability 4: Reject issuing book with blank title")
    void testIssueBookWithBlankTitleRejected() {
        repository.save(new Book(1, "   ", "Unknown Author"));

        boolean result = library.issueBook(1, 100);

        assertFalse(result, "Book with blank title must not be issued");
        assertFalse(repository.findById(1).orElseThrow().isIssued());
    }

    @Test
    @DisplayName("Reliability 5: Preserve available books count when exceeding maxBooksPerReader limit")
    void testLimitExceededPreservesState() {
        repository.save(new Book(1, "Book 1", "Author 1"));
        repository.save(new Book(2, "Book 2", "Author 2"));
        repository.save(new Book(3, "Book 3", "Author 3"));

        assertTrue(library.issueBook(1, 100));
        assertTrue(library.issueBook(2, 100));

        long availableBefore = repository.findAll().stream().filter(b -> !b.isIssued()).count();
        assertFalse(library.issueBook(3, 100));
        long availableAfter = repository.findAll().stream().filter(b -> !b.isIssued()).count();

        assertEquals(availableBefore, availableAfter, "Available count must stay the same after limit rejection");
        assertFalse(repository.findById(3).orElseThrow().isIssued());
    }

    @Test
    @DisplayName("Reliability 6: Simulate NotificationService failure without failing main issueBook operation")
    void testNotificationServiceFailureHandledGracefully() {
        Library resilientLibrary = new Library(repository, registry, testConfig, new FailingNotificationService());
        repository.save(new Book(1, "Clean Architecture", "Robert Martin"));

        boolean result = resilientLibrary.issueBook(1, 100);

        assertFalse(result, "Main book issuance must succeed even if notification service fails");
        assertTrue(repository.findById(1).orElseThrow().isIssued());
        assertEquals(1.0, registry.get("library_notification_failures_total").counter().count());
    }

    @Test
    @DisplayName("Reliability 7: Verify recovery after error (valid -> error -> valid)")
    void testRecoveryAfterError() {
        repository.save(new Book(1, "Book 1", "Author 1"));
        repository.save(new Book(2, "Book 2", "Author 2"));

        assertTrue(library.issueBook(1, 100), "First valid operation should succeed");
        assertFalse(library.issueBook(1, 200), "Simulated error: issuing already issued book");
        assertTrue(library.issueBook(2, 200), "System must recover and process next valid operation");

        assertEquals(2.0, registry.get("application_operations_success_total").counter().count());
        assertEquals(1.0, registry.get("application_operations_error_total").counter().count());
    }
}
