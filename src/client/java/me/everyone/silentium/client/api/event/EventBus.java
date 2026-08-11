package me.everyone.silentium.client.api.event;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class EventBus {
    private final Map<Class<?>, List<ListenerMethod>> listeners = new HashMap<>();
    private final Map<Object, List<ListenerMethod>> listenerCache = new HashMap<>();

    public void register(Object listener) {
        if (listenerCache.containsKey(listener)) {
            return;
        }

        List<ListenerMethod> discovered = new ArrayList<>();
        for (Method method : listener.getClass().getDeclaredMethods()) {
            EventHandler annotation = method.getAnnotation(EventHandler.class);
            if (annotation == null) {
                continue;
            }
            Class<?>[] params = method.getParameterTypes();
            if (params.length != 1 || !Event.class.isAssignableFrom(params[0])) {
                continue;
            }
            method.setAccessible(true);
            ListenerMethod lm = new ListenerMethod(listener, method, (Class<? extends Event>) params[0], annotation.priority());
            listeners.computeIfAbsent(params[0], key -> new ArrayList<>()).add(lm);
            discovered.add(lm);
        }

        if (discovered.isEmpty()) {
            return;
        }

        for (ListenerMethod lm : discovered) {
            listeners.get(lm.eventType()).sort(Comparator.comparingInt(v -> v.priority().ordinal()));
        }
        listenerCache.put(listener, discovered);
    }

    public void unregister(Object listener) {
        List<ListenerMethod> cached = listenerCache.remove(listener);
        if (cached == null) {
            return;
        }
        for (ListenerMethod lm : cached) {
            List<ListenerMethod> methods = listeners.get(lm.eventType());
            if (methods == null) {
                continue;
            }
            methods.remove(lm);
            if (methods.isEmpty()) {
                listeners.remove(lm.eventType());
            }
        }
    }

    public <T extends Event> T post(T event) {
        Class<?> eventType = event.getClass();
        for (Map.Entry<Class<?>, List<ListenerMethod>> entry : List.copyOf(listeners.entrySet())) {
            if (!entry.getKey().isAssignableFrom(eventType)) {
                continue;
            }
            for (ListenerMethod lm : List.copyOf(entry.getValue())) {
                lm.invoke(event);
            }
        }
        return event;
    }

    private record ListenerMethod(Object owner, Method method, Class<? extends Event> eventType, EventPriority priority) {
        private void invoke(Event event) {
            try {
                method.invoke(owner, event);
            } catch (ReflectiveOperationException exception) {
                throw new RuntimeException("Failed to dispatch event " + event.getClass().getSimpleName(), exception);
            }
        }
    }
}
