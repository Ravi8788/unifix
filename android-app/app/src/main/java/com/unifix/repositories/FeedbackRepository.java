package com.unifix.repositories;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.unifix.models.FeedbackRecord;
import com.unifix.services.FirebaseServices;
import com.unifix.services.RealtimeListenerRegistry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class FeedbackRepository {
    public interface Listener {
        void onChanged(@NonNull List<FeedbackRecord> records);

        void onError(@NonNull DatabaseError error);
    }

    public ComplaintRepository.Subscription observe(@NonNull Listener callback) {
        DatabaseReference reference = FirebaseServices.database().getReference("feedback");
        ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                try {
                    List<FeedbackRecord> records = new ArrayList<>();
                    for (DataSnapshot child : snapshot.getChildren()) {
                        String complaintId = child.child("complaintId").getValue(String.class);
                        String studentId = child.child("studentId").getValue(String.class);
                        Long rating = child.child("rating").getValue(Long.class);
                        String comment = child.child("comment").getValue(String.class);
                        Long createdAt = child.child("createdAt").getValue(Long.class);
                        if (complaintId == null || !complaintId.equals(child.getKey())
                                || studentId == null || rating == null || rating < 1 || rating > 5
                                || createdAt == null) {
                            throw new IllegalStateException(
                                    "Invalid feedback record at feedback/"
                                            + child.getKey() + ".");
                        }
                        records.add(new FeedbackRecord(
                                complaintId, studentId, rating.intValue(), comment, createdAt));
                    }
                    records.sort(Comparator.comparingLong(FeedbackRecord::getCreatedAt).reversed());
                    callback.onChanged(records);
                } catch (RuntimeException error) {
                    callback.onError(DatabaseError.fromException(error));
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onError(error);
            }
        };
        RealtimeListenerRegistry.register(reference, listener);
        reference.addValueEventListener(listener);
        return () -> RealtimeListenerRegistry.remove(reference, listener);
    }
}
