package com.bookstore.inventory.web;

import com.bookstore.inventory.application.StockManagement;
import com.bookstore.inventory.application.StockView;
import com.bookstore.inventory.application.query.MovementView;
import com.bookstore.inventory.application.query.StockMovementQueries;
import com.bookstore.inventory.web.dto.StockMovementRequest;
import com.bookstore.shared.application.CurrentUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/staff/inventory/{bookId}")
@PreAuthorize("hasAnyRole('ADMIN', 'SALES_STAFF')")
class InventoryController {
    private final StockManagement stock;
    private final StockMovementQueries movements;

    InventoryController(StockManagement stock, StockMovementQueries movements) {
        this.stock = stock;
        this.movements = movements;
    }

    @GetMapping
    StockView level(@PathVariable UUID bookId) {
        return stock.level(bookId);
    }

    @GetMapping("/movements")
    PagedModel<MovementView> history(@PathVariable UUID bookId, @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(movements.findByBook(bookId, PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 50))));
    }

    @PostMapping("/movements")
    @ResponseStatus(HttpStatus.CREATED)
    StockView move(@PathVariable UUID bookId, @RequestBody @Valid StockMovementRequest request) {
        String note = request.note();
        return stock.move(bookId, request.type(), request.quantity(),
                note == null || note.isBlank() ? null : note.strip(), CurrentUser.get().id());
    }
}
