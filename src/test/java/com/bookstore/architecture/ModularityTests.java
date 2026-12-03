package com.bookstore.architecture;

import com.bookstore.BookstoreApplication;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTests {

    private final ApplicationModules modules = ApplicationModules.of(BookstoreApplication.class);

    @Test
    void moduleBoundariesAreRespected() {
        modules.verify();
    }
}
