package com.bookstore.shared.infrastructure;

import com.bookstore.shared.application.AuditLogger;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class JdbcAuditLogger implements AuditLogger {
    private static final String INSERT = """
            insert into shared.audit_logs (id, actor_id, action, entity, entity_id, payload, created_at)
            values (cast(? as uuid), cast(? as uuid), ?, ?, ?, cast(? as jsonb), ?)
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final Clock clock;

    JdbcAuditLogger(JdbcTemplate jdbc, ObjectMapper mapper, Clock clock) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    public void log(UUID actorId, String action, String entity, String entityId, Map<String, Object> payload) {
        jdbc.update(INSERT,
                UUID.randomUUID().toString(),
                actorId == null ? null : actorId.toString(),
                action,
                entity,
                entityId,
                toJson(payload),
                OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
    }

    private String toJson(Map<String, Object> payload) {
        if (payload == null || payload.isEmpty()) {
            return null;
        }
        try {
            return mapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Payload audit không chuyển được sang JSON", e);
        }
    }
}
