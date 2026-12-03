package com.bookstore.shared.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Gốc aggregate: gom sự kiện miền, lớp application sẽ phát chúng sau khi lưu. */
public abstract class AggregateRoot {
    private final transient List<DomainEvent> events = new ArrayList<>();

    protected void register(DomainEvent event) {
        events.add(event);
    }

    public List<DomainEvent> pullEvents() {
        var copy = List.copyOf(events);
        events.clear();
        return Collections.unmodifiableList(copy);
    }
}
