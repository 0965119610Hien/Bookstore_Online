package com.bookstore.testsupport;

import java.util.ArrayList;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;

/** ApplicationEventPublisher giả: giữ lại các sự kiện đã phát. */
public final class RecordingEventPublisher implements ApplicationEventPublisher {
    public final List<Object> events = new ArrayList<>();

    @Override
    public void publishEvent(Object event) {
        events.add(event);
    }
}
