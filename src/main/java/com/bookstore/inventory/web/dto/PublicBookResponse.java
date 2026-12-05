package com.bookstore.inventory.web.dto;

import com.bookstore.catalog.BookView;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

public record PublicBookResponse(@JsonUnwrapped BookView book, int availableQuantity) {}
