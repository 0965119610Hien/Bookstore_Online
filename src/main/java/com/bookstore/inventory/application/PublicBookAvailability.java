package com.bookstore.inventory.application;

import com.bookstore.catalog.BookView;
import com.bookstore.catalog.PublicBookQueryPort;
import com.bookstore.catalog.PublicBookQueryPort.Filter;
import com.bookstore.inventory.domain.StockStore;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class PublicBookAvailability {
    public record ListedBook(BookView book, int availableQuantity) {}

    private final PublicBookQueryPort catalog;
    private final StockStore stock;

    PublicBookAvailability(PublicBookQueryPort catalog, StockStore stock) {
        this.catalog = catalog;
        this.stock = stock;
    }

    public Page<ListedBook> search(Filter filter, boolean inStock, Pageable pageable) {
        if (inStock) {
            var quantities = stock.inStock();
            return catalog.search(filter, quantities.keySet(), pageable)
                    .map(book -> new ListedBook(book, quantities.get(book.id())));
        }

        var page = catalog.search(filter, null, pageable);
        var quantities = stock.available(page.map(BookView::id).getContent());
        return page.map(book -> new ListedBook(book, quantities.getOrDefault(book.id(), 0)));
    }

    public ListedBook bySlug(String slug) {
        var book = catalog.getPublicBook(slug);
        return new ListedBook(book, stock.level(book.id()).available());
    }
}
