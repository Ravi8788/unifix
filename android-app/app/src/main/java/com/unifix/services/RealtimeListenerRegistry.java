package com.unifix.services;

import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class RealtimeListenerRegistry {
    private static final Map<DatabaseReference, Set<ValueEventListener>> LISTENERS =
            new HashMap<>();

    private RealtimeListenerRegistry() {
    }

    public static synchronized void register(
            DatabaseReference reference,
            ValueEventListener listener
    ) {
        LISTENERS.computeIfAbsent(reference, ignored -> new HashSet<>()).add(listener);
    }

    public static synchronized void remove(
            DatabaseReference reference,
            ValueEventListener listener
    ) {
        reference.removeEventListener(listener);
        Set<ValueEventListener> listeners = LISTENERS.get(reference);
        if (listeners == null) {
            return;
        }
        listeners.remove(listener);
        if (listeners.isEmpty()) {
            LISTENERS.remove(reference);
        }
    }

    public static synchronized void removeAll() {
        for (Map.Entry<DatabaseReference, Set<ValueEventListener>> entry
                : new ArrayList<>(LISTENERS.entrySet())) {
            for (ValueEventListener listener : new HashSet<>(entry.getValue())) {
                entry.getKey().removeEventListener(listener);
            }
        }
        LISTENERS.clear();
    }
}
