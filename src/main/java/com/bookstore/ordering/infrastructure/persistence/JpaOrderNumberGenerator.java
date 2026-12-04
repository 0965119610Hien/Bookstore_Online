package com.bookstore.ordering.infrastructure.persistence;

import com.bookstore.ordering.domain.order.OrderNumber;
import com.bookstore.ordering.domain.order.OrderNumberGenerator;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** "DH" + yyMMdd (giờ Việt Nam) + số từ sequence {@code ordering.order_no_seq}, vd DH261204000123. */
@Component
class JpaOrderNumberGenerator implements OrderNumberGenerator {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyMMdd")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final EntityManager em;

    JpaOrderNumberGenerator(EntityManager em) {
        this.em = em;
    }

    @Override
    public OrderNumber next(Instant now) {
        var seq = ((Number) em.createNativeQuery("select nextval('ordering.order_no_seq')").getSingleResult()).longValue();
        return new OrderNumber("DH%s%06d".formatted(DATE.format(now), seq));
    }
}
