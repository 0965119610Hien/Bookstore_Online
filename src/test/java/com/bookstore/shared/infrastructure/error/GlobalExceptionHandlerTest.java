package com.bookstore.shared.infrastructure.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void domainExceptionIs422() throws Exception {
        mvc.perform(get("/rule"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ORDER_EMPTY"))
                .andExpect(jsonPath("$.detail").value("Đơn rỗng"));
    }

    @Test
    void domainNotFoundIs404() throws Exception {
        mvc.perform(get("/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void authErrorsAre401AndLockedIs403() throws Exception {
        mvc.perform(get("/auth")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_INVALID_CREDENTIALS"));
        mvc.perform(get("/locked")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH_ACCOUNT_LOCKED"));
    }

    @Test
    void optimisticLockIs409() throws Exception {
        mvc.perform(get("/lock"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    void unexpectedIs500WithoutLeakingMessage() throws Exception {
        mvc.perform(get("/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("Lỗi hệ thống"));
    }

    @RestController
    static class ThrowingController {
        @GetMapping("/rule") void rule() { throw new DomainException("ORDER_EMPTY", "Đơn rỗng"); }
        @GetMapping("/missing") void missing() { throw new DomainException("ORDER_NOT_FOUND", "Không thấy"); }
        @GetMapping("/auth") void auth() { throw new DomainException("AUTH_INVALID_CREDENTIALS", "Sai"); }
        @GetMapping("/locked") void locked() { throw new DomainException("AUTH_ACCOUNT_LOCKED", "Khóa"); }
        @GetMapping("/lock") void lock() { throw new ObjectOptimisticLockingFailureException(Object.class, 1); }
        @GetMapping("/boom") void boom() { throw new IllegalStateException("bí mật nội bộ"); }
    }
}
