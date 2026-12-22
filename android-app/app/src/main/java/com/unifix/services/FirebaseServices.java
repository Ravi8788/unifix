package com.unifix.services;

import android.os.Handler;
import android.os.Looper;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.unifix.R;

public final class FirebaseServices {
    private FirebaseServices() {
    }

    public static FirebaseAuth auth() {
        return FirebaseAuth.getInstance(FirebaseApp.getInstance());
    }

    public static FirebaseDatabase database() {
        FirebaseApp app = FirebaseApp.getInstance();
        String databaseUrl = app.getApplicationContext()
                .getString(R.string.firebase_database_url)
                .trim();
        if (databaseUrl == null || databaseUrl.isBlank()) {
            throw new IllegalStateException(
                    "Firebase Realtime Database URL is missing from app resources.");
        }
        return FirebaseDatabase.getInstance(app, databaseUrl);
    }

    public static Task<Boolean> awaitDatabaseConnection() {
        TaskCompletionSource<Boolean> completion = new TaskCompletionSource<>();
        DatabaseReference connectionReference = database().getReference(".info/connected");
        Handler handler = new Handler(Looper.getMainLooper());
        ValueEventListener[] listenerHolder = new ValueEventListener[1];
        Runnable timeout = () -> {
            connectionReference.removeEventListener(listenerHolder[0]);
            completion.setResult(false);
        };
        listenerHolder[0] = new ValueEventListener() {
            private boolean finished;

            @Override
            public void onDataChange(com.google.firebase.database.DataSnapshot snapshot) {
                if (!finished && Boolean.TRUE.equals(snapshot.getValue(Boolean.class))) {
                    finished = true;
                    handler.removeCallbacks(timeout);
                    connectionReference.removeEventListener(this);
                    completion.setResult(true);
                }
            }

            @Override
            public void onCancelled(DatabaseError error) {
                if (!finished) {
                    finished = true;
                    handler.removeCallbacks(timeout);
                    connectionReference.removeEventListener(this);
                    completion.setException(error.toException());
                }
            }
        };
        connectionReference.addValueEventListener(listenerHolder[0]);
        handler.postDelayed(timeout, 8000);
        return completion.getTask();
    }
}
