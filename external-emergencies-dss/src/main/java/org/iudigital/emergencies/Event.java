package org.iudigital.emergencies;

import java.time.LocalDateTime;

public class Event {
    private final EventType type;
    private final String source;
    private final Object payload;
    private final LocalDateTime timestamp;

    public Event(EventType type, String source, Object payload) {
        this.type = type;
        this.source = source;
        this.payload = payload;
        this.timestamp = LocalDateTime.now();
    }

    public EventType getType() { return type; }
    public String getSource() { return source; }
    public Object getPayload() { return payload; }
    public LocalDateTime getTimestamp() { return timestamp; }

    @Override
    public String toString() {
        return "Event{" + "type=" + type + ", source='" + source + '\'' + ", payload=" + payload + ", ts=" + timestamp + '}';
    }
}

