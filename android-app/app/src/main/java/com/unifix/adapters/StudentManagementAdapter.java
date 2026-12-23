package com.unifix.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.unifix.R;
import com.unifix.databinding.ItemStudentProfileBinding;
import com.unifix.models.User;
import com.unifix.ui.BadgeStyler;

import java.util.ArrayList;
import java.util.List;

public final class StudentManagementAdapter
        extends RecyclerView.Adapter<StudentManagementAdapter.StudentViewHolder> {
    public interface Listener {
        void onOpen(@NonNull User student);

        void onToggleActive(@NonNull User student);
    }

    private final Listener listener;
    private final List<User> students = new ArrayList<>();
    private String pendingUid;

    public StudentManagementAdapter(@NonNull Listener listener) {
        this.listener = listener;
    }

    public void submitList(@NonNull List<User> values) {
        students.clear();
        students.addAll(values);
        notifyDataSetChanged();
    }

    public void setPendingUid(String uid) {
        pendingUid = uid;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public StudentViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemStudentProfileBinding binding = ItemStudentProfileBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new StudentViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull StudentViewHolder holder, int position) {
        User student = students.get(position);
        holder.binding.studentName.setText(student.getName());
        String details = student.getEmail();
        if (student.getDepartment() != null && !student.getDepartment().trim().isEmpty()) {
            details += " · " + student.getDepartment();
        }
        if (student.getRollNumber() != null && !student.getRollNumber().trim().isEmpty()) {
            details += " · " + student.getRollNumber();
        }
        if (student.getAcademicYear() != null && !student.getAcademicYear().trim().isEmpty()) {
            details += " · " + student.getAcademicYear();
        }
        holder.binding.studentDetails.setText(details);
        holder.binding.studentStatus.setText(
                student.getIsActive() ? R.string.student_active : R.string.student_inactive);
        BadgeStyler.applyActiveState(holder.binding.studentStatus, student.getIsActive());
        boolean pending = student.getUid().equals(pendingUid);
        holder.binding.studentStatusButton.setEnabled(!pending);
        holder.binding.studentStatusButton.setText(pending
                ? R.string.student_updating
                : student.getIsActive() ? R.string.student_deactivate : R.string.student_activate);
        holder.binding.studentStatusButton.setOnClickListener(
                ignored -> listener.onToggleActive(student));
        holder.itemView.setOnClickListener(ignored -> listener.onOpen(student));
    }

    @Override
    public int getItemCount() {
        return students.size();
    }

    static final class StudentViewHolder extends RecyclerView.ViewHolder {
        private final ItemStudentProfileBinding binding;

        StudentViewHolder(@NonNull ItemStudentProfileBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
