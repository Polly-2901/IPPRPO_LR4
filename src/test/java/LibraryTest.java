import config.ApplicationConfig;
import config.ConfigurationException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import model.Book;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import repository.BookRepository;
import repository.IBookRepository;
import service.Library;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LibraryTest {
    private Library library;
    private IBookRepository repository;
    private ApplicationConfig testConfig;

    @BeforeEach
    void setUp() {
        repository = new BookRepository();
        // Test config: max 2 books per reader, 14-day loan period, dummy secret
        testConfig = new ApplicationConfig("test", 2, 14, "INFO", "dummy-secret-token");
        library = new Library(repository, new SimpleMeterRegistry(), testConfig);
    }

    @Test
    @DisplayName("Test 1: Successful issuance of an available book with loan period from config")
    void testSuccessfulBookIssuance() {
        Book book = new Book(1, "Phantom Image", "Herve Guibert");
        repository.save(book);

        boolean result = library.issueBook(1, 100);

        assertTrue(result, "Available book should be issued successfully");
        assertEquals(14, book.getLoanDays(), "Loan period should match loan.period.days setting");
    }

    @Test
    @DisplayName("Test 2: Failure when attempting to issue an already issued book")
    void testIssueBookAlreadyIssuedFails() {
        Book book = new Book(1, "Phantom Image", "Herve Guibert");
        repository.save(book);

        library.issueBook(1, 100);
        boolean result = library.issueBook(1, 200);

        assertFalse(result, "A book that is already issued cannot be issued again");
    }

    @Test
    @DisplayName("Test 3: Returning a book makes it available for issuance again")
    void testReturnAndReissueBook() {
        Book book = new Book(1, "Phantom Image", "Herve Guibert");
        repository.save(book);

        library.issueBook(1, 100);
        library.returnBook(1);

        boolean result = library.issueBook(1, 200);

        assertTrue(result, "After return, the book should be available for another reader");
        assertEquals(14, book.getLoanDays());
    }

    @Test
    @DisplayName("Test 4: Failure when attempting to return a book that was not issued")
    void testReturnBookNotIssuedFails() {
        Book book = new Book(1, "Phantom Image", "Herve Guibert");
        repository.save(book);

        boolean result = library.returnBook(1);

        assertFalse(result, "Cannot return a book that was not issued");
    }

    @Test
    @DisplayName("Test 5 (Lab 7): Verify max books per reader limit across environments (dev vs test)")
    void testMaxBooksLimitDiffersByEnvironment() {
        repository.save(new Book(1, "Book 1", "Author 1"));
        repository.save(new Book(2, "Book 2", "Author 2"));
        repository.save(new Book(3, "Book 3", "Author 3"));

        // In testConfig limit = 2
        assertTrue(library.issueBook(1, 100));
        assertTrue(library.issueBook(2, 100));
        assertFalse(library.issueBook(3, 100), "In test environment, the 3rd book must be rejected due to limit 2");

        // In devConfig limit = 5, loan period = 3 days
        ApplicationConfig devConfig = new ApplicationConfig("dev", 5, 3, "DEBUG", "dummy-secret-token");
        Library devLibrary = new Library(repository, new SimpleMeterRegistry(), devConfig);

        assertTrue(devLibrary.issueBook(3, 100), "In dev environment, the 3rd book should be issued (limit 5)");
        assertEquals(3, repository.findById(3).orElseThrow().getLoanDays(), "Loan period in dev should be 3 days");
    }

    @Test
    @DisplayName("Test 6 (Lab 7): Extend loan period with dummy secret verification")
    void testExtendLoanPeriodWithSecret() {
        Book book = new Book(1, "Clean Code", "Robert Martin");
        repository.save(book);
        library.issueBook(1, 100);

        assertFalse(library.extendLoanPeriod(1, 7, "wrong-token"), "Invalid secret key must be rejected");
        assertEquals(14, book.getLoanDays());

        assertTrue(library.extendLoanPeriod(1, 7, "dummy-secret-token"), "Valid secret key should extend loan period");
        assertEquals(21, book.getLoanDays());
    }

    @Test
    @DisplayName("Test 7 (Lab 7): Load valid external config/dev.properties and config/test.properties files")
    void testLoadExternalDevAndTestConfigs() {
        ApplicationConfig dev = ApplicationConfig.loadFromFile("config/dev.properties");
        assertEquals("dev", dev.getEnvironment());
        assertEquals(5, dev.getMaxBooksPerReader());
        assertEquals(3, dev.getLoanPeriodDays());

        ApplicationConfig test = ApplicationConfig.loadFromFile("config/test.properties");
        assertEquals("test", test.getEnvironment());
        assertEquals(2, test.getMaxBooksPerReader());
        assertEquals(14, test.getLoanPeriodDays());
    }

    @Test
    @DisplayName("Test 8 (Lab 7): Handle invalid configurations and missing configuration file")
    void testInvalidConfigurationsThrowException(@TempDir Path tempDir) throws IOException {
        // 1. File does not exist
        assertThrows(ConfigurationException.class,
                () -> ApplicationConfig.loadFromFile(tempDir.resolve("missing.properties").toString()));

        // 2. Path is blank
        assertThrows(ConfigurationException.class, () -> ApplicationConfig.loadFromFile(""));

        // 3. Required parameter is missing
        Path missingParam = tempDir.resolve("missing-param.properties");
        Files.writeString(missingParam, "app.environment=dev\nmax.books.per.reader=5\n");
        assertThrows(ConfigurationException.class, () -> ApplicationConfig.loadFromFile(missingParam.toString()));

        // 4. Non-numeric value for integer parameter
        Path nonNumeric = tempDir.resolve("non-numeric.properties");
        Files.writeString(nonNumeric, "app.environment=dev\nmax.books.per.reader=abc\nloan.period.days=5\n");
        assertThrows(ConfigurationException.class, () -> ApplicationConfig.loadFromFile(nonNumeric.toString()));

        // 5. Invalid loan period (<= 0)
        Path invalidDays = tempDir.resolve("invalid-days.properties");
        Files.writeString(invalidDays, "app.environment=dev\nmax.books.per.reader=5\nloan.period.days=0\n");
        assertThrows(ConfigurationException.class, () -> ApplicationConfig.loadFromFile(invalidDays.toString()));

        // 6. Unsupported environment
        Path badEnv = tempDir.resolve("bad-env.properties");
        Files.writeString(badEnv, "app.environment=staging\nmax.books.per.reader=5\nloan.period.days=5\n");
        assertThrows(ConfigurationException.class, () -> ApplicationConfig.loadFromFile(badEnv.toString()));
    }
}
