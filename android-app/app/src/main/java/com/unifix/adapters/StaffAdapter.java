package com.unifix.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.unifix.R;
import com.unifix.databinding.ItemStaffProfileBinding;
import com.unifix.models.User;

import java.util.ArrayList;
import java.util.List;

public final class StaffAdapter extends RecyclerView.Adapter<StaffAdapter.StaffViewHolder> {
    public interface OnDeactivateListener {
        void onDeactivate(@NonNull User staff);
    }

    private final OnDeactivateListener listener;
    private final List<User> staff = new ArrayList<>();
    private String pendingUid;

    public StaffAdapter(@NonNull OnDeactivateListener listener) {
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
        holder.binding.staffStatus.setText(
                user.getIsActive() ? R.string.staff_active : R.string.staff_inactive);
        holder.binding.deactivateStaffButton.setVisibility(
                user.getIsActive() ? View.VISIBLE : View.GONE);
        boolean pending = user.getUid().equals(pendingUid);
        holder.binding.deactivateStaffButton.setEnabled(!pending);
        holder.binding.deactivateStaffButton.setText(
                pending ? R.string.staff_deactivating : R.string.staff_deactivate_action);
        holder.binding.deactivateStaffButton.setOnClickListener(
                ignored -> listener.onDeactivate(user));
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
