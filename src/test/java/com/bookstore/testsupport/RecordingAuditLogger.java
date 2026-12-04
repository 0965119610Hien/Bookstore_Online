package com.bookstore.testsupport;

import com.bookstore.shared.application.AuditLogger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** AuditLogger giả: ghi lại các lần gọi để test kiểm tra. */
public final class RecordingAuditLogger implements AuditLogger {

    public record Entry(UUID actorId, String action, String entity, String entityId, Map<String, Object> payload) {}

    public final List<Entry> entries = new ArrayList<>();

    @Override
    public void log(UUID actorId, String action, String entity, String entityId, Map<String, Object> payload) {
        entries.add(new Entry(actorId, action, entity, entityId, payload));
    }

    public List<String> actions() {
        return entries.stream().map(Entry::action).toList();
    }
}
