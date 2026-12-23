package com.unifix.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textview.MaterialTextView;
import com.unifix.R;
import com.unifix.models.CatalogRow;
import com.unifix.ui.BadgeStyler;

public final class CatalogAdapter
        extends ListAdapter<CatalogRow, CatalogAdapter.CatalogViewHolder> {
    public interface OnCatalogActionListener {
        void onEdit(@NonNull CatalogRow row);

        void onToggleActive(@NonNull CatalogRow row);
    }

    private final OnCatalogActionListener listener;

    public CatalogAdapter(@NonNull OnCatalogActionListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    @NonNull
    @Override
    public CatalogViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_catalog, parent, false);
        return new CatalogViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CatalogViewHolder holder, int position) {
        CatalogRow row = getItem(position);
        holder.title.setText(row.getTitle());
        holder.details.setText(row.getDetails());
        holder.status.setText(row.isActive() ? R.string.staff_active : R.string.staff_inactive);
        BadgeStyler.applyActiveState(holder.status, row.isActive());
        holder.edit.setOnClickListener(ignored -> listener.onEdit(row));
        holder.toggle.setText(row.isActive()
                ? R.string.catalog_deactivate
                : R.string.catalog_activate);
        holder.toggle.setOnClickListener(ignored -> listener.onToggleActive(row));
    }

    private static final DiffUtil.ItemCallback<CatalogRow> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<CatalogRow>() {
                @Override
                public boolean areItemsTheSame(
                        @NonNull CatalogRow oldItem,
                        @NonNull CatalogRow newItem
                ) {
                    return oldItem.getId().equals(newItem.getId());
                }

                @Override
                public boolean areContentsTheSame(
                        @NonNull CatalogRow oldItem,
                        @NonNull CatalogRow newItem
                ) {
                    return oldItem.getTitle().equals(newItem.getTitle())
                            && oldItem.getDetails().equals(newItem.getDetails())
                            && oldItem.isActive() == newItem.isActive();
                }
            };

    static final class CatalogViewHolder extends RecyclerView.ViewHolder {
        private final MaterialTextView title;
        private final MaterialTextView details;
        private final MaterialTextView status;
        private final MaterialButton edit;
        private final MaterialButton toggle;

        CatalogViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.catalog_name);
            details = itemView.findViewById(R.id.catalog_details);
            status = itemView.findViewById(R.id.catalog_status);
            edit = itemView.findViewById(R.id.catalog_edit);
            toggle = itemView.findViewById(R.id.catalog_toggle);
        }
    }
}
