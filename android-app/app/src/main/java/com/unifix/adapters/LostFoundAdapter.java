package com.unifix.adapters;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.content.Context;
import android.util.Base64;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.collection.LruCache;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textview.MaterialTextView;
import com.google.firebase.database.DataSnapshot;
import com.unifix.services.FirebaseServices;
import com.unifix.services.UserSession;
import com.unifix.models.User;
import com.unifix.R;
import com.unifix.models.LostFoundItem;
import com.unifix.ui.BadgeStyler;

import java.util.HashSet;
import java.text.DateFormat;
import java.util.Map;
import java.util.Set;
import java.util.Objects;

public final class LostFoundAdapter
        extends ListAdapter<LostFoundItem, LostFoundAdapter.ViewHolder> {
    private static final String TAG = "LostFoundAdapter";

    public interface OnItemClickListener {
        void onClick(@NonNull LostFoundItem item);
    }

    private final OnItemClickListener listener;
    private final DateFormat format = DateFormat.getDateTimeInstance(
            DateFormat.MEDIUM, DateFormat.SHORT);
    private final String currentUid;
    private final boolean isAdmin;
    private final LruCache<String, Bitmap> thumbnails = new LruCache<String, Bitmap>(
            4 * 1024 * 1024) {
        @Override
        protected int sizeOf(@NonNull String key, @NonNull Bitmap value) {
            return value.getByteCount();
        }
    };
    private final Set<String> pendingImages = new HashSet<>();
    private Map<String, String> categoryNames = java.util.Collections.emptyMap();
    private Map<String, String> locationNames = java.util.Collections.emptyMap();

    public LostFoundAdapter(@NonNull OnItemClickListener listener) {
        super(DIFF);
        this.listener = listener;
        User user = UserSession.getCurrentUser();
        currentUid = user == null ? null : user.getUid();
        isAdmin = user != null && User.ROLE_ADMIN.equals(user.getRole());
    }

    public void setCategoryNames(@NonNull Map<String, String> categoryNames) {
        this.categoryNames = new java.util.HashMap<>(categoryNames);
        notifyDataSetChanged();
    }

    public void setLocationNames(@NonNull Map<String, String> locationNames) {
        this.locationNames = new java.util.HashMap<>(locationNames);
        notifyDataSetChanged();
    }

    @NonNull @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.component_lost_found_card, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        LostFoundItem item = getItem(position);
        holder.name.setText(item.getName() == null
                ? holder.itemView.getContext().getString(R.string.value_unavailable)
                : item.getName());
        String categoryName = categoryNames.get(item.getItemCategory());
        holder.category.setText(holder.itemView.getContext().getString(
                R.string.lost_found_card_category,
                categoryName == null
                        ? holder.itemView.getContext().getString(
                                R.string.lost_found_category_unavailable)
                        : categoryName));
        String locationName = locationNames.get(item.getLocationId());
        holder.location.setText(holder.itemView.getContext().getString(
                R.string.lost_found_card_location,
                locationName == null
                        ? holder.itemView.getContext().getString(
                                R.string.lost_found_location_unavailable)
                        : locationName));
        Context context = holder.itemView.getContext();
        holder.reference.setVisibility(item.getReference() == null
                || item.getReference().trim().isEmpty() ? View.GONE : View.VISIBLE);
        if (holder.reference.getVisibility() == View.VISIBLE) {
            holder.reference.setText(context.getString(
                    R.string.lost_found_reference, item.getReference()));
        }
        holder.status.setText(statusLabel(item, context));
        BadgeStyler.applyLostFoundStatus(holder.status, item.getStatus());
        if (item.getIsFound()) {
            holder.custodyStatus.setVisibility(View.VISIBLE);
            holder.custodyStatus.setText(context.getString(
                    R.string.lost_found_custody_status,
                    custodyStatusLabel(item.getCustodyStatus(), context)));
        } else {
            holder.custodyStatus.setVisibility(View.GONE);
        }
        long eventTime = item.getLostAt() != null
                ? item.getLostAt()
                : item.getFoundAt() != null ? item.getFoundAt() : item.getCreatedAt();
        holder.time.setText(eventTime <= 0
                ? holder.itemView.getContext().getString(R.string.value_unavailable)
                : format.format(eventTime));
        holder.description.setText(item.getDescription());
        holder.categoryIcon.setVisibility(View.VISIBLE);
        holder.thumbnail.setVisibility(View.GONE);
        holder.thumbnail.setImageDrawable(null);
        String kind = item.getIsFound() ? "foundItems" : "lostItems";
        String imageKey = kind + "/" + item.getItemId();
        if (canReadPhoto(item)) {
            Bitmap cached = thumbnails.get(imageKey);
            if (cached != null) {
                holder.thumbnail.setImageBitmap(cached);
                holder.thumbnail.setVisibility(View.VISIBLE);
                holder.categoryIcon.setVisibility(View.GONE);
            } else {
                loadThumbnail(holder, imageKey);
            }
        }
        holder.itemView.setOnClickListener(ignored -> listener.onClick(item));
    }

    private boolean canReadPhoto(LostFoundItem item) {
        String category = item.getItemCategory();
        String name = categoryNames.get(category);
        boolean privateCategory = "cat_lf_documents".equals(category)
                || "cat_lf_wallets".equals(category)
                || "cat_lf_accessories".equals(category)
                || "Identity Cards".equalsIgnoreCase(category)
                || "Wallets".equalsIgnoreCase(category)
                || "ID Cards & Documents".equalsIgnoreCase(category)
                || "Identity Cards".equalsIgnoreCase(name)
                || "Wallets".equalsIgnoreCase(name);
        return !privateCategory || isAdmin
                || currentUid != null && currentUid.equals(item.getReporterId());
    }

    private void loadThumbnail(ViewHolder holder, String imageKey) {
        holder.thumbnail.setTag(imageKey);
        if (!pendingImages.add(imageKey)) return;
        FirebaseServices.database().getReference("imageThumbs").child(imageKey).child("data")
                .get().addOnCompleteListener(task -> {
                    pendingImages.remove(imageKey);
                    if (!task.isSuccessful() || task.getResult() == null) {
                        if (task.getException() != null) {
                            Log.e(TAG, "Thumbnail read failed for " + imageKey,
                                    task.getException());
                        }
                        return;
                    }
                    String encoded = task.getResult().getValue(String.class);
                    if (encoded == null || encoded.isEmpty()) return;
                    try {
                        byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
                        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                        if (bitmap == null) return;
                        thumbnails.put(imageKey, bitmap);
                        if (imageKey.equals(holder.thumbnail.getTag())) {
                            holder.thumbnail.setImageBitmap(bitmap);
                            holder.thumbnail.setVisibility(View.VISIBLE);
                            holder.categoryIcon.setVisibility(View.GONE);
                        }
                    } catch (IllegalArgumentException ignored) {
                        Log.e(TAG, "Thumbnail payload is invalid for " + imageKey, ignored);
                        holder.thumbnail.setVisibility(View.GONE);
                        holder.categoryIcon.setVisibility(View.VISIBLE);
                    }
                });
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        final MaterialTextView name;
        final MaterialTextView category;
        final MaterialTextView location;
        final MaterialTextView reference;
        final MaterialTextView status;
        final MaterialTextView custodyStatus;
        final MaterialTextView time;
        final MaterialTextView description;
        final ImageView categoryIcon;
        final ImageView thumbnail;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            name = itemView.findViewById(R.id.lf_name);
            category = itemView.findViewById(R.id.lf_category);
            location = itemView.findViewById(R.id.lf_location);
            reference = itemView.findViewById(R.id.lf_reference);
            status = itemView.findViewById(R.id.lf_status);
            custodyStatus = itemView.findViewById(R.id.lf_custody_status);
            time = itemView.findViewById(R.id.lf_time);
            description = itemView.findViewById(R.id.lf_description);
            categoryIcon = itemView.findViewById(R.id.lf_category_icon);
            thumbnail = itemView.findViewById(R.id.lf_thumbnail);
        }
    }

    private static final DiffUtil.ItemCallback<LostFoundItem> DIFF =
            new DiffUtil.ItemCallback<LostFoundItem>() {
                @Override public boolean areItemsTheSame(
                        @NonNull LostFoundItem oldItem,
                        @NonNull LostFoundItem newItem) {
                    return Objects.equals(oldItem.getItemId(), newItem.getItemId())
                            && oldItem.getIsFound() == newItem.getIsFound();
                }
                @Override public boolean areContentsTheSame(
                        @NonNull LostFoundItem oldItem,
                        @NonNull LostFoundItem newItem) {
                    return Objects.equals(oldItem.getName(), newItem.getName())
                            && Objects.equals(oldItem.getReporterId(), newItem.getReporterId())
                            && Objects.equals(oldItem.getItemCategory(), newItem.getItemCategory())
                            && Objects.equals(oldItem.getLocationId(), newItem.getLocationId())
                            && Objects.equals(oldItem.getDescription(), newItem.getDescription())
                            && Objects.equals(oldItem.getReference(), newItem.getReference())
                            && Objects.equals(oldItem.getCustodyStatus(), newItem.getCustodyStatus())
                            && Objects.equals(oldItem.getStatus(), newItem.getStatus())
                            && Objects.equals(oldItem.getLostAt(), newItem.getLostAt())
                            && Objects.equals(oldItem.getFoundAt(), newItem.getFoundAt())
                            && oldItem.getCreatedAt() == newItem.getCreatedAt();
                }
            };

    private static String statusLabel(LostFoundItem item, Context context) {
        String status = item.getStatus();
        if (LostFoundItem.STATUS_OPEN.equals(status)) {
            return context.getString(R.string.lost_found_status_open_value);
        }
        if (LostFoundItem.STATUS_MATCHED.equals(status)) {
            return context.getString(R.string.lost_found_status_matched_value);
        }
        if (LostFoundItem.STATUS_RETURNED.equals(status)) {
            return context.getString(item.getIsFound()
                    ? R.string.lost_found_status_returned_value
                    : R.string.status_resolved);
        }
        return status == null || status.isEmpty()
                ? context.getString(R.string.lost_found_status_unknown_value) : status;
    }

    private static String custodyStatusLabel(String status, Context context) {
        if ("pending_handover".equals(status)) {
            return context.getString(R.string.lost_found_awaiting_handover);
        }
        if ("received".equals(status)) {
            return context.getString(R.string.lost_found_received_by_admin);
        }
        if ("reserved".equals(status)) {
            return context.getString(R.string.lost_found_reserved_for_collection);
        }
        if ("returned".equals(status)) {
            return context.getString(R.string.lost_found_status_returned_value);
        }
        return context.getString(R.string.lost_found_handover_status_unavailable);
    }
}
