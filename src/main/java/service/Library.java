package service;

import model.Book;
import repository.IBookRepository;

import org.apache.commons.lang3.StringUtils;

import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

public class Library{
    private static final Logger logger = LoggerFactory.getLogger(Library.class);
    private final IBookRepository bookRepository;

    private final Counter operationsTotal;
    private final Counter operationsSuccessTotal;
    private final Counter operationsErrorTotal;
    private final Counter bookIssueSuccessTotal;
    private final Counter bookReturnSuccessTotal;
    private final Counter bookUnavailableTotal;
    private final Timer operationDuration;
    private final MeterRegistry registry;

    public Library(IBookRepository bookRepository, MeterRegistry registry){
        this.bookRepository = bookRepository;
        this.registry = registry;

        this.operationsTotal = Counter.builder("application_operations_total")
                .description("Total number of library operations")
                .register(registry);

        this.operationsSuccessTotal = Counter.builder("application_operations_success_total")
                .description("Total number of successful library operations")
                .register(registry);

        this.operationsErrorTotal = Counter.builder("application_operations_error_total")
                .description("Total number of failed or invalid library operations")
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

        this.operationDuration = Timer.builder("library_operation_duration_seconds")
                .description("Duration of library operations")
                .register(registry);
    }

    public boolean issueBook(Integer bookId, Integer readerId) {
        return operationDuration.record(() -> {
            operationsTotal.increment();

            Optional<Book> optionalBook = bookRepository.findById(bookId);
            if (optionalBook.isEmpty()) {
                operationsErrorTotal.increment();
                bookUnavailableTotal.increment();
                logger.warn("Attempt to issue non-existent book with id: {}", bookId);
                return false;
            }

            Book book = optionalBook.get();

            if (StringUtils.isBlank(book.getTitle())) {
                operationsErrorTotal.increment();
                logger.error("Failed to process book operation due to empty title for id: {}", bookId);
                return false;
            }

            if (book.isIssued()) {
                operationsErrorTotal.increment();
                bookUnavailableTotal.increment();
                logger.warn("Attempt to issue already booked/unavailable book: {}", book.getTitle());
                return false;
            }

            book.setIssued(true);
            book.setCurrentReaderId(readerId);
            bookRepository.save(book);

            operationsSuccessTotal.increment();
            bookIssueSuccessTotal.increment();
            logger.info("Book successfully issued to reader: {}", book.getTitle());
            return true;
        });
    }

    public boolean returnBook(Integer bookId) {
        return operationDuration.record(() -> {
            operationsTotal.increment();

            Optional<Book> optionalBook = bookRepository.findById(bookId);
            if (optionalBook.isEmpty()) {
                operationsErrorTotal.increment();
                bookUnavailableTotal.increment();
                logger.warn("Attempt to return non-existent book with id: {}", bookId);
                return false;
            }

            Book book = optionalBook.get();

            if (!book.isIssued()) {
                operationsErrorTotal.increment();
                bookUnavailableTotal.increment();
                logger.warn("Attempt to return a book that was not issued: id {}", bookId);
                return false;
            }

            book.setIssued(false);
            book.setCurrentReaderId(null);
            bookRepository.save(book);

            operationsSuccessTotal.increment();
            bookReturnSuccessTotal.increment();
            logger.info("Book successfully returned: {}", book.getTitle());
            return true;
        });
    }
}