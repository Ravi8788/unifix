package com.unifix.models;

public final class CatalogRow {
    private final String id;
    private final String title;
    private final String details;
    private final boolean active;

    public CatalogRow(String id, String title, String details, boolean active) {
        this.id = id;
        this.title = title;
        this.details = details;
        this.active = active;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDetails() {
        return details;
    }

    public boolean isActive() {
        return active;
    }
}
