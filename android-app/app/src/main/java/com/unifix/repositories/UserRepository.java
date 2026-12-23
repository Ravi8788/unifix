package com.unifix.repositories;

import com.google.android.gms.tasks.Task;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;
import com.unifix.models.User;
import com.unifix.services.FirebaseServices;
import com.unifix.services.RealtimeListenerRegistry;

import java.util.HashMap;
import java.util.Map;

public final class UserRepository {
    public Task<DataSnapshot> getProfile(String uid) {
        return profileReference(uid).get();
    }

    public Task<Void> createStudentProfile(
            String uid,
            String name,
            String email,
            String phone,
            String department,
            String rollNumber,
            String academicYear
    ) {
        Map<String, Object> profile = new HashMap<>();
        profile.put("uid", uid);
        profile.put("name", name.trim());
        profile.put("email", email.trim());
        profile.put("phone", phone.trim());
        profile.put("role", User.ROLE_STUDENT);
        profile.put("department", department.trim());
        profile.put("rollNumber", rollNumber.trim());
        profile.put("academicYear", academicYear.trim());
        profile.put("isActive", true);
        profile.put("createdAt", ServerValue.TIMESTAMP);
        profile.put("updatedAt", ServerValue.TIMESTAMP);
        return profileReference(uid).setValue(profile);
    }

    public Task<Void> updateEditableProfile(
            String uid,
            String name,
            String phone,
            String department
    ) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("name", name.trim());
        updates.put("phone", phone.trim());
        updates.put("department", department.trim());
        updates.put("updatedAt", ServerValue.TIMESTAMP);
        return profileReference(uid).updateChildren(updates);
    }

    public Task<DataSnapshot> getProfileImage(String uid) {
        return profileImageReference(uid).child("data").get();
    }

    public Task<Void> saveProfileImage(String uid, String encodedImage) {
        Map<String, Object> image = new HashMap<>();
        image.put("ownerId", uid);
        image.put("data", encodedImage);
        image.put("updatedAt", ServerValue.TIMESTAMP);
        return profileImageReference(uid).setValue(image);
    }

    public ValueEventListener observeProfileImage(String uid, ValueEventListener listener) {
        DatabaseReference reference = profileImageReference(uid);
        RealtimeListenerRegistry.register(reference, listener);
        reference.addValueEventListener(listener);
        return listener;
    }

    public void stopObservingProfileImage(String uid, ValueEventListener listener) {
        RealtimeListenerRegistry.remove(profileImageReference(uid), listener);
    }

    public ValueEventListener observeProfile(String uid, ValueEventListener listener) {
        DatabaseReference reference = profileReference(uid);
        RealtimeListenerRegistry.register(reference, listener);
        reference.addValueEventListener(listener);
        return listener;
    }

    public void stopObservingProfile(String uid, ValueEventListener listener) {
        RealtimeListenerRegistry.remove(profileReference(uid), listener);
    }

    private DatabaseReference profileReference(String uid) {
        FirebaseDatabase database = FirebaseServices.database();
        return database.getReference("users").child(uid);
    }

    private DatabaseReference profileImageReference(String uid) {
        return FirebaseServices.database().getReference("profileImages").child(uid);
    }
}
