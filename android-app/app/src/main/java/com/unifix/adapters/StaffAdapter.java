package com.unifix.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.unifix.R;
import com.unifix.databinding.ItemStaffProfileBinding;
import com.unifix.models.User;
import com.unifix.ui.BadgeStyler;

import java.util.ArrayList;
import java.util.List;

public final class StaffAdapter extends RecyclerView.Adapter<StaffAdapter.StaffViewHolder> {
    public interface OnStaffActionListener {
        void onEdit(@NonNull User staff);

        void onToggleActive(@NonNull User staff);
    }

    private final OnStaffActionListener listener;
    private final List<User> staff = new ArrayList<>();
    private java.util.Map<String, int[]> workloads;
    private String pendingUid;

    public StaffAdapter(@NonNull OnStaffActionListener listener) {
        this.listener = listener;
    }

    public void submitList(@NonNull List<User> users) {
        staff.clear();
        staff.addAll(users);
        notifyDataSetChanged();
    }

    public void setPendingUid(String uid) {
        pendingUid = uid;
        notifyDataSetChanged();
    }

    public void setWorkloads(java.util.Map<String, int[]> values) {
        workloads = values == null ? null : new java.util.HashMap<>(values);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public StaffViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemStaffProfileBinding binding = ItemStaffProfileBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false);
        return new StaffViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull StaffViewHolder holder, int position) {
        User user = staff.get(position);
        holder.binding.staffName.setText(user.getName());
        String department = user.getDepartment() == null ? "" : user.getDepartment();
        String phone = user.getPhone() == null ? "" : user.getPhone();
        holder.binding.staffDetails.setText(
                holder.itemView.getResources().getString(
                        R.string.staff_profile_details,
                        user.getEmail(),
                        department,
                        phone));
        if (workloads == null) {
            holder.binding.staffWorkload.setText(R.string.staff_workload_unavailable);
        } else {
            int[] counts = workloads.getOrDefault(user.getUid(), new int[]{0, 0});
            holder.binding.staffWorkload.setText(holder.itemView.getResources().getString(
                    R.string.staff_workload_format,
                    counts[0],
                    counts[1]));
        }
        holder.binding.staffStatus.setText(
                user.getIsActive() ? R.string.staff_active : R.string.staff_inactive);
        BadgeStyler.applyActiveState(holder.binding.staffStatus, user.getIsActive());
        boolean pending = user.getUid().equals(pendingUid);
        holder.binding.deactivateStaffButton.setEnabled(!pending);
        holder.binding.deactivateStaffButton.setText(
                pending
                        ? R.string.staff_updating
                        : user.getIsActive()
                                ? R.string.staff_deactivate_action
                                : R.string.staff_activate_action);
        holder.binding.deactivateStaffButton.setTextColor(
                holder.itemView.getResources().getColor(
                        user.getIsActive() ? R.color.error : R.color.primary,
                        holder.itemView.getContext().getTheme()));
        holder.binding.deactivateStaffButton.setOnClickListener(
                ignored -> listener.onToggleActive(user));
        holder.binding.editStaffButton.setEnabled(!pending);
        holder.binding.editStaffButton.setOnClickListener(ignored -> listener.onEdit(user));
    }

    @Override
    public int getItemCount() {
        return staff.size();
    }

    static final class StaffViewHolder extends RecyclerView.ViewHolder {
        private final ItemStaffProfileBinding binding;

        StaffViewHolder(@NonNull ItemStaffProfileBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
