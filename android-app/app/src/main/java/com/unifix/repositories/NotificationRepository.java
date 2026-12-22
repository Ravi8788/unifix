package com.unifix.repositories;

import androidx.annotation.NonNull;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.unifix.models.NotificationRecord;
import com.unifix.services.FirebaseServices;
import com.unifix.services.RealtimeListenerRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

public final class NotificationRepository {
    public interface Listener {
        void onChanged(@NonNull List<NotificationRecord> notifications);

        void onError(@NonNull DatabaseError error);
    }

    public interface UnreadCountListener {
        void onChanged(int unreadCount);

        void onError(@NonNull DatabaseError error);
    }

    public ComplaintRepository.Subscription observeUnreadCount(
            @NonNull String uid,
            @NonNull UnreadCountListener callback
    ) {
        DatabaseReference reference = FirebaseServices.database()
                .getReference("notifications").child(uid);
        ValueEventListener valueListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int unread = 0;
                for (DataSnapshot child : snapshot.getChildren()) {
                    if (Boolean.FALSE.equals(child.child("isRead").getValue(Boolean.class))) {
                        unread++;
                    }
                }
                callback.onChanged(unread);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onError(error);
            }
        };
        RealtimeListenerRegistry.register(reference, valueListener);
        reference.addValueEventListener(valueListener);
        return () -> RealtimeListenerRegistry.remove(reference, valueListener);
    }

    public ComplaintRepository.Subscription observe(
            @NonNull String uid,
            @NonNull Listener callback
    ) {
        DatabaseReference reference = FirebaseServices.database()
                .getReference("notifications")
                .child(uid);
        ValueEventListener valueListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<NotificationRecord> notifications = new ArrayList<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    NotificationRecord item = child.getValue(NotificationRecord.class);
                    if (item != null) {
                        notifications.add(item);
                    }
                }
                notifications.sort((left, right) ->
                        Long.compare(right.getCreatedAt(), left.getCreatedAt()));
                if (notifications.size() > 30) {
                    notifications = new ArrayList<>(notifications.subList(0, 30));
                }
                callback.onChanged(notifications);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onError(error);
            }
        };
        RealtimeListenerRegistry.register(reference, valueListener);
        reference.addValueEventListener(valueListener);
        return () -> RealtimeListenerRegistry.remove(reference, valueListener);
    }

    public Task<Void> markRead(String uid, String notificationId) {
        return FirebaseServices.database()
                .getReference("notifications")
                .child(uid)
                .child(notificationId)
                .child("isRead")
                .setValue(true);
    }

    public Task<Void> markAllRead(String uid) {
        DatabaseReference reference = FirebaseServices.database()
                .getReference("notifications").child(uid);
        return reference.get().continueWithTask(task -> {
            if (!task.isSuccessful()) throw task.getException();
            Map<String, Object> updates = new HashMap<>();
            for (DataSnapshot child : task.getResult().getChildren()) {
                updates.put(child.getKey() + "/isRead", true);
            }
            if (updates.isEmpty()) return Tasks.forResult(null);
            return reference.updateChildren(updates);
        });
    }
}
