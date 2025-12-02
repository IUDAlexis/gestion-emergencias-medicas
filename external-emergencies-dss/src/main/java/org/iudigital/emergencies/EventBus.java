package org.iudigital.emergencies;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.List;

public class EventBus {
    private static final EventBus INSTANCE = new EventBus();
    private final List<EventListener> listeners = new CopyOnWriteArrayList<>();
    private final ExecutorService executor = Executors.newCachedThreadPool();

    private EventBus() {}

    public static EventBus getInstance() { return INSTANCE; }

    public void subscribe(EventListener l) { listeners.add(l); }
    public void unsubscribe(EventListener l) { listeners.remove(l); }

    public void publish(Event e) {
        
        for (EventListener l : listeners) {
            executor.submit(() -> {
                try { l.onEvent(e); } catch (Exception ex) {  }
            });
        }
    }

    public void shutdown() { executor.shutdownNow(); }
}


