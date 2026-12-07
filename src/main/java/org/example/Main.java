package org.example;
import io.micrometer.prometheus.PrometheusConfig;
import io.micrometer.prometheus.PrometheusMeterRegistry;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import model.Book;
import monitoring.MetricsServer;
import repository.IBookRepository;
import service.Library;


public class Main {
    public static void main(String[] args) throws IOException, InterruptedException {
        PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT); //Этот объект хранит все счётчики и таймеры и умеет формировать из них текст в формате Prometheus.
        MetricsServer metricsServer = new MetricsServer(8081, registry);
        metricsServer.start();

        IBookRepository repository = new InMemoryBookRepository();
        Library library = new Library(repository, registry);

        library.issueBook(1, 101);
        library.issueBook(1, 102);
        library.returnBook(1);

        System.out.println("Приложение запущено. Метрики доступны по http://localhost:8081/metrics");
        Thread.currentThread().join();
    }

    static class InMemoryBookRepository implements IBookRepository { //Слово static позволяет создавать его внутри static-метода main без создания лишнего внешнего экземпляра Main, а implements IBookRepository обязывает реализовать все методы интерфейса, чтобы объект можно было передать в Library.
        private final Map<Integer, Book> storage = new HashMap<>();

        InMemoryBookRepository() {
            Book b1 = new Book(1, "Clean Code", "Robert C. Martin");
            storage.put(1, b1);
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