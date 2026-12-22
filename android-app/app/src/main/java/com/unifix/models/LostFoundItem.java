package com.unifix.models;

public final class LostFoundItem {
    public static final String STATUS_OPEN = "open";
    public static final String STATUS_MATCHED = "matched";
    public static final String STATUS_RETURNED = "returned";

    private String itemId;
    private String reporterId;
    private String name;
    private String nameNormalized;
    private String itemCategory;
    private String description;
    private String locationId;
    private String reference;
    private String custodyStatus;
    private Long lostAt;
    private Long foundAt;
    private String status;
    private long createdAt;
    private boolean found;

    public LostFoundItem() {
    }

    public String getItemId() { return itemId; }
    public void setItemId(String itemId) { this.itemId = itemId; }
    public String getReporterId() { return reporterId; }
    public void setReporterId(String reporterId) { this.reporterId = reporterId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getNameNormalized() { return nameNormalized; }
    public void setNameNormalized(String nameNormalized) { this.nameNormalized = nameNormalized; }
    public String getItemCategory() { return itemCategory; }
    public void setItemCategory(String itemCategory) { this.itemCategory = itemCategory; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getLocationId() { return locationId; }
    public void setLocationId(String locationId) { this.locationId = locationId; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public String getCustodyStatus() { return custodyStatus; }
    public void setCustodyStatus(String custodyStatus) { this.custodyStatus = custodyStatus; }
    public Long getLostAt() { return lostAt; }
    public void setLostAt(Long lostAt) { this.lostAt = lostAt; }
    public Long getFoundAt() { return foundAt; }
    public void setFoundAt(Long foundAt) { this.foundAt = foundAt; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
    public boolean getIsFound() { return found; }
    public void setIsFound(boolean found) { this.found = found; }
}
