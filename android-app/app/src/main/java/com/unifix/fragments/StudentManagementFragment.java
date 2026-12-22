package com.unifix.fragments;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.unifix.R;
import com.unifix.adapters.StudentManagementAdapter;
import com.unifix.databinding.FragmentStudentManagementBinding;
import com.unifix.models.User;
import com.unifix.repositories.StudentRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.AuthNavigator;
import com.unifix.services.UserSession;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class StudentManagementFragment extends Fragment {
    private FragmentStudentManagementBinding binding;
    private final StudentRepository repository = new StudentRepository();
    private final List<User> students = new ArrayList<>();
    private StudentManagementAdapter adapter;
    private Query studentsQuery;
    private ValueEventListener studentListener;
    private String searchText = "";
    private String statusFilter = "All";
    private String pendingUid;

    public StudentManagementFragment() {
        super(R.layout.fragment_student_management);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentStudentManagementBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        User user = UserSession.getCurrentUser();
        if (user == null || !User.ROLE_ADMIN.equals(user.getRole()) || !user.getIsActive()) {
            AuthNavigator.openLogin(this, getString(R.string.staff_admin_required));
            return;
        }
        binding.toolbar.setTitle(R.string.student_management_title);
        binding.toolbar.setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.studentList.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new StudentManagementAdapter(new StudentManagementAdapter.Listener() {
            @Override
            public void onOpen(@NonNull User student) {
                openStudentDetails(student);
            }

            @Override
            public void onToggleActive(@NonNull User student) {
                confirmStatusChange(student);
            }
        });
        binding.studentList.setAdapter(adapter);
        ArrayAdapter<CharSequence> filterAdapter = ArrayAdapter.createFromResource(
                requireContext(), R.array.student_status_filters,
                android.R.layout.simple_spinner_item);
        filterAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.studentStatusFilter.setAdapter(filterAdapter);
        binding.studentStatusFilter.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id
                    ) {
                        statusFilter = parent.getItemAtPosition(position).toString();
                        renderStudents();
                    }

                    @Override
                    public void onNothingSelected(AdapterView<?> parent) {
                    }
                });
        binding.studentSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                searchText = value == null ? "" : value.toString().trim();
                renderStudents();
            }

            @Override
            public void afterTextChanged(Editable value) {
            }
        });
        binding.studentRetryButton.setOnClickListener(ignored -> loadStudents());
        loadStudents();
    }

    private void loadStudents() {
        if (binding == null) return;
        removeListener();
        binding.studentProgress.setVisibility(View.VISIBLE);
        binding.studentError.setVisibility(View.GONE);
        binding.studentRetryButton.setVisibility(View.GONE);
        studentListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (binding == null) return;
                students.clear();
                try {
                    for (DataSnapshot child : snapshot.getChildren()) {
                        students.add(StudentRepository.readStudent(child));
                    }
                } catch (IllegalStateException exception) {
                    binding.studentProgress.setVisibility(View.GONE);
                    showError(exception, "users?role=student");
                    return;
                }
                students.sort((left, right) ->
                        left.getName().compareToIgnoreCase(right.getName()));
                binding.studentProgress.setVisibility(View.GONE);
                renderStudents();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (binding == null) return;
                binding.studentProgress.setVisibility(View.GONE);
                showError(error.toException(), "users?role=student");
            }
        };
        studentsQuery = repository.observeStudents();
        studentsQuery.addValueEventListener(studentListener);
    }

    private void renderStudents() {
        if (binding == null || adapter == null) return;
        String needle = searchText.toLowerCase(Locale.ROOT);
        List<User> visible = new ArrayList<>();
        for (User student : students) {
            if ("Active".equals(statusFilter) && !student.getIsActive()) continue;
            if ("Inactive".equals(statusFilter) && student.getIsActive()) continue;
            String searchable = android.text.TextUtils.join(" ", Arrays.asList(
                    safe(student.getName()), safe(student.getEmail()), safe(student.getPhone()),
                    safe(student.getDepartment()), safe(student.getRollNumber()),
                    safe(student.getAcademicYear()))).toLowerCase(Locale.ROOT);
            if (needle.isEmpty() || searchable.contains(needle)) visible.add(student);
        }
        adapter.submitList(visible);
        binding.studentEmpty.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void confirmStatusChange(@NonNull User student) {
        boolean nextActive = !student.getIsActive();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(nextActive ? R.string.student_activate_title
                        : R.string.student_deactivate_title)
                .setMessage(nextActive ? R.string.student_activate_confirmation
                        : R.string.student_deactivate_confirmation)
                .setNegativeButton(R.string.cancel_action, null)
                .setPositiveButton(nextActive ? R.string.student_activate : R.string.student_deactivate,
                        (dialog, which) -> setStudentActive(student, nextActive))
                .show();
    }

    private void setStudentActive(@NonNull User student, boolean active) {
        if (pendingUid != null) return;
        pendingUid = student.getUid();
        adapter.setPendingUid(pendingUid);
        repository.setActive(student, active).addOnCompleteListener(requireActivity(), task -> {
            if (binding == null) return;
            pendingUid = null;
            adapter.setPendingUid(null);
            if (task.isSuccessful()) {
                Toast.makeText(requireContext(),
                        active ? R.string.student_activated_message
                                : R.string.student_deactivated_message,
                        Toast.LENGTH_SHORT).show();
            } else {
                showError(task.getException(), "users/" + student.getUid()
                        + "/isActive and auditLogs");
            }
        });
    }

    private void openStudentDetails(@NonNull User student) {
        Task<DataSnapshot> complaints = repository.getComplaintHistory(student.getUid()).get();
        Task<DataSnapshot> lost = repository.getLostHistory(student.getUid()).get();
        Task<DataSnapshot> found = repository.getFoundHistory(student.getUid()).get();
        AlertDialog loading = new MaterialAlertDialogBuilder(requireContext())
                .setMessage(R.string.student_history_loading)
                .setNegativeButton(R.string.cancel_action, null)
                .show();
        Tasks.whenAll(complaints, lost, found).addOnCompleteListener(requireActivity(), result -> {
            if (binding == null) return;
            loading.dismiss();
            if (!result.isSuccessful()) {
                showError(result.getException(),
                        "complaints, lostItems, and foundItems history for " + student.getUid());
                return;
            }
            StringBuilder message = new StringBuilder()
                    .append(getString(R.string.student_email_label, safe(student.getEmail())))
                    .append('\n')
                    .append(getString(R.string.student_phone_label, safe(student.getPhone())))
                    .append('\n')
                    .append(getString(R.string.student_department_label,
                            safe(student.getDepartment())))
                    .append('\n')
                    .append(getString(R.string.student_roll_label, safe(student.getRollNumber())))
                    .append('\n')
                    .append(getString(R.string.student_year_label,
                            safe(student.getAcademicYear())))
                    .append("\n\n")
                    .append(getString(R.string.student_complaint_history))
                    .append('\n');
            appendHistory(message, complaints.getResult(), true);
            message.append("\n\n").append(getString(R.string.student_lost_history)).append('\n');
            appendHistory(message, lost.getResult(), false);
            message.append("\n\n").append(getString(R.string.student_found_history)).append('\n');
            appendHistory(message, found.getResult(), false);
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(student.getName())
                    .setMessage(message.toString())
                    .setPositiveButton(R.string.cancel_action, null)
                    .show();
        });
    }

    private void appendHistory(
            @NonNull StringBuilder message,
            @Nullable DataSnapshot records,
            boolean complaint
    ) {
        if (records == null || !records.hasChildren()) {
            message.append(getString(R.string.student_no_history));
            return;
        }
        DateFormat dateFormat = DateFormat.getDateTimeInstance(
                DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault());
        for (DataSnapshot record : records.getChildren()) {
            String title = value(record, complaint ? "title" : "name");
            String status = value(record, "status");
            String reference = value(record, complaint ? "complaintReference" : "reference");
            Long createdAt = record.child("createdAt").getValue(Long.class);
            message.append("• ").append(isBlank(reference) ? "" : reference + " · ")
                    .append(isBlank(title) ? record.getKey() : title)
                    .append(" — ").append(isBlank(status) ? "unknown" : status.replace('_', ' '));
            if (createdAt != null && createdAt > 0) {
                message.append(" · ").append(dateFormat.format(new Date(createdAt)));
            }
            message.append('\n');
        }
    }

    private void showError(@Nullable Exception exception, @NonNull String path) {
        if (binding == null) return;
        binding.studentError.setText(AuthErrorMessages.fromDatabase(exception, path));
        binding.studentError.setVisibility(View.VISIBLE);
        binding.studentRetryButton.setVisibility(View.VISIBLE);
    }

    private void removeListener() {
        if (studentListener != null) {
            if (studentsQuery != null) studentsQuery.removeEventListener(studentListener);
            studentListener = null;
        }
        studentsQuery = null;
    }

    private static String value(DataSnapshot snapshot, String key) {
        String value = snapshot.child(key).getValue(String.class);
        return value == null ? "" : value;
    }

    private static String safe(String value) {
        return value == null || value.trim().isEmpty() ? "Not set" : value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    @Override
    public void onDestroyView() {
        removeListener();
        binding = null;
        super.onDestroyView();
    }
}
