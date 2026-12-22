package com.unifix.repositories;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ServerValue;
import com.unifix.models.Category;
import com.unifix.models.Location;
import com.unifix.services.FirebaseServices;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;

public final class CatalogRepository {
    public Task<DataSnapshot> getActiveCategories() {
        return database().getReference("categories")
                .orderByChild("isActive")
                .equalTo(true)
                .get();
    }

    public Task<DataSnapshot> getAllCategories() {
        return database().getReference("categories").orderByChild("name").get();
    }

    public Task<DataSnapshot> getActiveItemCategories() {
        return database().getReference("itemCategories")
                .orderByChild("isActive")
                .equalTo(true)
                .get();
    }

    public Task<DataSnapshot> getAllItemCategories() {
        return database().getReference("itemCategories").orderByChild("name").get();
    }

    public Task<DataSnapshot> getActiveLocations() {
        return database().getReference("locations")
                .orderByChild("isActive")
                .equalTo(true)
                .get();
    }

    public Task<DataSnapshot> getAllLocations() {
        return database().getReference("locations").orderByChild("building").get();
    }

    public Task<Void> saveCategory(Category category) {
        return FirebaseServices.ensureActiveAdminProfile()
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    return saveCategory("categories", category);
                });
    }

    public Task<Void> saveItemCategory(Category category) {
        return FirebaseServices.ensureActiveAdminProfile()
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    return saveCategory("itemCategories", category);
                });
    }

    private Task<Void> saveCategory(String path, Category category) {
        DatabaseReference root = database().getReference();
        String id = category.getCategoryId();
        boolean creating = id == null || id.isEmpty();
        if (creating) {
            id = root.child(path).push().getKey();
            if (id == null) {
                throw new IllegalStateException("Could not allocate a category key.");
            }
        }
        category.setCategoryId(id);
        Map<String, Object> updates = new HashMap<>();
        if (creating) {
            Map<String, Object> value = new HashMap<>();
            value.put("categoryId", id);
            value.put("name", category.getName());
            value.put("description", category.getDescription());
            value.put("isActive", true);
            value.put("createdAt", ServerValue.TIMESTAMP);
            value.put("updatedAt", ServerValue.TIMESTAMP);
            updates.put(path + "/" + id, value);
        } else {
            updates.put(path + "/" + id + "/name", category.getName());
            updates.put(path + "/" + id + "/description", category.getDescription());
            updates.put(path + "/" + id + "/updatedAt", ServerValue.TIMESTAMP);
        }
        String entityType = "itemCategories".equals(path) ? "itemCategory" : "category";
        AuditLogRepository.addToUpdates(
                updates,
                entityType + (creating ? "_created" : "_updated"),
                entityType,
                id,
                "Category " + (creating ? "created: " : "updated: ") + category.getName());
        return root.updateChildren(updates);
    }

    public Task<Void> addMissingDefaultCategories(boolean itemCategories, List<Category> defaults) {
        String path = itemCategories ? "itemCategories" : "categories";
        return database().getReference(path).get().continueWithTask(task -> {
            if (!task.isSuccessful()) throw task.getException();
            Set<String> existingNames = new HashSet<>();
            for (DataSnapshot child : task.getResult().getChildren()) {
                String name = child.child("name").getValue(String.class);
                if (name != null) existingNames.add(normalize(name));
            }
            java.util.ArrayList<Task<Void>> writes = new java.util.ArrayList<>();
            for (Category category : defaults) {
                if (!existingNames.contains(normalize(category.getName()))) {
                    writes.add(createCategoryIfMissing(path, category));
                }
            }
            return Tasks.whenAll(writes);
        });
    }

    private Task<Void> createCategoryIfMissing(String path, Category category) {
        TaskCompletionSource<Void> completion = new TaskCompletionSource<>();
        Map<String, Object> value = new HashMap<>();
        value.put("categoryId", category.getCategoryId());
        value.put("name", category.getName());
        value.put("description", category.getDescription());
        value.put("isActive", true);
        value.put("createdAt", ServerValue.TIMESTAMP);
        value.put("updatedAt", ServerValue.TIMESTAMP);
        database().getReference(path).child(category.getCategoryId()).runTransaction(
                new Transaction.Handler() {
                    @NonNull
                    @Override
                    public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                        if (currentData.getValue() != null) return Transaction.abort();
                        currentData.setValue(value);
                        return Transaction.success(currentData);
                    }

                    @Override
                    public void onComplete(
                            @Nullable com.google.firebase.database.DatabaseError error,
                            boolean committed,
                            @Nullable DataSnapshot currentData
                    ) {
                        if (error != null) completion.setException(error.toException());
                        else completion.setResult(null);
                    }
                },
                false);
        return completion.getTask();
    }

    public Task<Void> saveLocation(Location location) {
        return FirebaseServices.ensureActiveAdminProfile()
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    return saveLocationMutation(location);
                });
    }

    private Task<Void> saveLocationMutation(Location location) {
        DatabaseReference root = database().getReference();
        String id = location.getLocationId();
        boolean creating = id == null || id.isEmpty();
        if (creating) {
            id = root.child("locations").push().getKey();
            if (id == null) {
                throw new IllegalStateException("Could not allocate a location key.");
            }
        }
        location.setLocationId(id);
        Map<String, Object> updates = new HashMap<>();
        if (creating) {
            Map<String, Object> value = new HashMap<>();
            value.put("locationId", id);
            value.put("building", location.getBuilding());
            value.put("floor", location.getFloor());
            value.put("room", location.getRoom());
            value.put("description", location.getDescription());
            value.put("isActive", true);
            value.put("createdAt", ServerValue.TIMESTAMP);
            value.put("updatedAt", ServerValue.TIMESTAMP);
            updates.put("locations/" + id, value);
        } else {
            updates.put("locations/" + id + "/building", location.getBuilding());
            updates.put("locations/" + id + "/floor", location.getFloor());
            updates.put("locations/" + id + "/room", location.getRoom());
            updates.put("locations/" + id + "/description", location.getDescription());
            updates.put("locations/" + id + "/updatedAt", ServerValue.TIMESTAMP);
        }
        AuditLogRepository.addToUpdates(
                updates,
                creating ? "location_created" : "location_updated",
                "location",
                id,
                "Location " + (creating ? "created: " : "updated: ") + location.getBuilding());
        return root.updateChildren(updates);
    }

    public Task<Void> setCategoryActive(Category category, boolean active) {
        return FirebaseServices.ensureActiveAdminProfile()
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    return setCategoryActive("categories",
                            category.getCategoryId(), active, category.getName());
                });
    }

    public Task<Void> setItemCategoryActive(Category category, boolean active) {
        return FirebaseServices.ensureActiveAdminProfile()
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    return setCategoryActive("itemCategories",
                            category.getCategoryId(), active, category.getName());
                });
    }

    private Task<Void> setCategoryActive(
            String path,
            String id,
            boolean active,
            String displayName
    ) {
        return setActive(
                path,
                id,
                active,
                "itemCategories".equals(path) ? "itemCategory" : "category",
                displayName);
    }

    public Task<Void> setLocationActive(Location location, boolean active) {
        return FirebaseServices.ensureActiveAdminProfile()
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    return setActive(
                            "locations",
                            location.getLocationId(),
                            active,
                            "location",
                            location.getBuilding());
                });
    }

    public Task<Void> addMissingDefaultLocations(List<Location> defaults) {
        return database().getReference("locations").get().continueWithTask(task -> {
            if (!task.isSuccessful()) throw task.getException();
            Set<String> existingNames = new HashSet<>();
            for (DataSnapshot child : task.getResult().getChildren()) {
                String building = child.child("building").getValue(String.class);
                if (building != null) existingNames.add(normalize(building));
            }
            java.util.ArrayList<Task<Void>> writes = new java.util.ArrayList<>();
            for (Location location : defaults) {
                if (!existingNames.contains(normalize(location.getBuilding()))) {
                    writes.add(createLocationIfMissing(location));
                }
            }
            return Tasks.whenAll(writes);
        });
    }

    private Task<Void> createLocationIfMissing(Location location) {
        TaskCompletionSource<Void> completion = new TaskCompletionSource<>();
        Map<String, Object> value = new HashMap<>();
        value.put("locationId", location.getLocationId());
        value.put("building", location.getBuilding());
        value.put("floor", location.getFloor());
        value.put("room", location.getRoom());
        value.put("description", location.getDescription());
        value.put("isActive", true);
        value.put("createdAt", ServerValue.TIMESTAMP);
        value.put("updatedAt", ServerValue.TIMESTAMP);
        database().getReference("locations").child(location.getLocationId()).runTransaction(
                new Transaction.Handler() {
                    @NonNull
                    @Override
                    public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                        if (currentData.getValue() != null) return Transaction.abort();
                        currentData.setValue(value);
                        return Transaction.success(currentData);
                    }

                    @Override
                    public void onComplete(
                            @Nullable com.google.firebase.database.DatabaseError error,
                            boolean committed,
                            @Nullable DataSnapshot currentData
                    ) {
                        if (error != null) completion.setException(error.toException());
                        else completion.setResult(null);
                    }
                },
                false);
        return completion.getTask();
    }

    private Task<Void> setActive(
            String path,
            String id,
            boolean active,
            String entityType,
            String displayName
    ) {
        DatabaseReference root = database().getReference();
        Map<String, Object> updates = new HashMap<>();
        updates.put(path + "/" + id + "/isActive", active);
        updates.put(path + "/" + id + "/updatedAt", ServerValue.TIMESTAMP);
        AuditLogRepository.addToUpdates(
                updates,
                entityType + (active ? "_activated" : "_deactivated"),
                entityType,
                id,
                displayName + (active ? " activated." : " deactivated."));
        return root.updateChildren(updates);
    }

    private FirebaseDatabase database() {
        return FirebaseServices.database();
    }

    private static String normalize(String value) {
        return value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
