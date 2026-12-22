package com.unifix.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.database.DataSnapshot;
import com.unifix.R;
import com.unifix.adapters.StaffAdapter;
import com.unifix.databinding.FragmentStaffManagementBinding;
import com.unifix.models.User;
import com.unifix.repositories.StaffRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.AuthNavigator;
import com.unifix.services.FirebaseServices;
import com.unifix.services.UserSession;
import com.unifix.validation.AuthValidation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class StaffManagementFragment extends Fragment {
    private FragmentStaffManagementBinding binding;
    private final StaffRepository staffRepository = new StaffRepository();
    private StaffAdapter staffAdapter;
    private boolean createInProgress;
    private boolean deactivationInProgress;

    public StaffManagementFragment() {
        super(R.layout.fragment_staff_management);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentStaffManagementBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        User currentUser = UserSession.getCurrentUser();
        if (currentUser == null
                || !User.ROLE_ADMIN.equals(currentUser.getRole())
                || !currentUser.getIsActive()) {
            AuthNavigator.openLogin(this, getString(R.string.staff_admin_required));
            return;
        }

        binding.toolbar.setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        staffAdapter = new StaffAdapter(this::confirmDeactivation);
        binding.staffList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.staffList.setAdapter(staffAdapter);
        binding.createStaffButton.setOnClickListener(ignored -> createStaff());
        binding.retryStaffListButton.setOnClickListener(ignored -> loadStaff());
        loadStaff();
    }

    private void createStaff() {
        if (createInProgress || binding == null) {
            return;
        }
        String name = text(binding.staffNameInput.getEditText()).trim();
        String email = text(binding.staffEmailInput.getEditText()).trim();
        String phone = text(binding.staffMobileInput.getEditText()).trim();
        String department = text(binding.staffDepartmentInput.getEditText()).trim();
        String specialization = text(binding.staffSpecializationInput.getEditText()).trim();
        String temporaryPassword = text(binding.staffTemporaryPasswordInput.getEditText());

        binding.staffNameInput.setError(AuthValidation.validateName(name));
        binding.staffEmailInput.setError(AuthValidation.validateEmail(email));
        binding.staffMobileInput.setError(AuthValidation.validatePhone(phone));
        binding.staffDepartmentInput.setError(
                AuthValidation.validateRequired(department, "department", 100));
        binding.staffSpecializationInput.setError(
                AuthValidation.validateRequired(specialization, "specialization", 100));
        binding.staffTemporaryPasswordInput.setError(
                AuthValidation.validatePassword(temporaryPassword));
        if (hasValidationErrors()) {
            showMessage(getString(R.string.validation_review));
            return;
        }

        setCreateInProgress(true);
        FirebaseServices.awaitDatabaseConnection()
                .addOnCompleteListener(requireActivity(), connectionTask -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    if (!connectionTask.isSuccessful()
                            || !Boolean.TRUE.equals(connectionTask.getResult())) {
                        setCreateInProgress(false);
                        showMessage(getString(R.string.offline_submission_blocked));
                        return;
                    }
                    staffRepository.createStaff(
                                    requireContext(),
                                    name,
                                    email,
                                    phone,
                                    department,
                                    specialization,
                                    temporaryPassword)
                            .addOnCompleteListener(requireActivity(), createTask -> {
                                if (!isAdded() || binding == null) {
                                    return;
                                }
                                setCreateInProgress(false);
                                if (!createTask.isSuccessful()) {
                                    showCreateError(createTask.getException());
                                    return;
                                }
                                StaffRepository.CreateResult result = createTask.getResult();
                                clearForm();
                                loadStaff();
                                int message = result != null && result.isResetEmailSent()
                                        ? R.string.staff_created_reset_sent
                                        : R.string.staff_created_reset_failed;
                                Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
                            });
                });
    }

    private void confirmDeactivation(@NonNull User staff) {
        if (deactivationInProgress || binding == null || !staff.getIsActive()) {
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.staff_deactivate_action)
                .setMessage(R.string.staff_deactivate_confirmation)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.staff_deactivate_action,
                        (dialog, which) -> deactivateStaff(staff))
                .show();
    }

    private void deactivateStaff(@NonNull User staff) {
        if (deactivationInProgress || binding == null) {
            return;
        }
        deactivationInProgress = true;
        staffAdapter.setPendingUid(staff.getUid());
        FirebaseServices.awaitDatabaseConnection()
                .addOnCompleteListener(requireActivity(), connectionTask -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    if (!connectionTask.isSuccessful()
                            || !Boolean.TRUE.equals(connectionTask.getResult())) {
                        finishDeactivation();
                        showListError(getString(R.string.offline_submission_blocked));
                        return;
                    }
                    staffRepository.deactivateStaff(staff.getUid())
                            .addOnCompleteListener(requireActivity(), updateTask -> {
                                if (!isAdded() || binding == null) {
                                    return;
                                }
                                finishDeactivation();
                                if (!updateTask.isSuccessful()) {
                                    showListError(AuthErrorMessages.fromDatabase(
                                            updateTask.getException()));
                                    return;
                                }
                                Snackbar.make(
                                        binding.getRoot(),
                                        R.string.staff_deactivated,
                                        Snackbar.LENGTH_LONG).show();
                                loadStaff();
                            });
                });
    }

    private void loadStaff() {
        if (binding == null) {
            return;
        }
        binding.staffListProgress.setVisibility(View.VISIBLE);
        binding.retryStaffListButton.setVisibility(View.GONE);
        binding.staffListMessage.setVisibility(View.GONE);
        staffRepository.getStaff().addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null) {
                return;
            }
            binding.staffListProgress.setVisibility(View.GONE);
            if (!task.isSuccessful() || task.getResult() == null) {
                showListError(AuthErrorMessages.fromDatabase(task.getException()));
                return;
            }
            List<User> staff = new ArrayList<>();
            for (DataSnapshot snapshot : task.getResult().getChildren()) {
                User user = snapshot.getValue(User.class);
                if (user != null && User.ROLE_STAFF.equals(user.getRole())) {
                    staff.add(user);
                }
            }
            staff.sort(Comparator.comparing(User::getName, String.CASE_INSENSITIVE_ORDER));
            staffAdapter.submitList(staff);
            if (staff.isEmpty()) {
                binding.staffListMessage.setText(R.string.staff_list_empty);
                binding.staffListMessage.setVisibility(View.VISIBLE);
            }
        });
    }

    private boolean hasValidationErrors() {
        return binding.staffNameInput.getError() != null
                || binding.staffEmailInput.getError() != null
                || binding.staffMobileInput.getError() != null
                || binding.staffDepartmentInput.getError() != null
                || binding.staffSpecializationInput.getError() != null
                || binding.staffTemporaryPasswordInput.getError() != null;
    }

    private void showCreateError(Exception exception) {
        if (exception instanceof StaffRepository.ProvisioningException) {
            showMessage(getString(R.string.staff_rollback_failed));
        } else if (exception instanceof StaffRepository.OfflineException) {
            showMessage(getString(R.string.offline_submission_blocked));
        } else if (exception instanceof FirebaseAuthException) {
            showMessage(AuthErrorMessages.fromAuth(exception));
        } else {
            showMessage(AuthErrorMessages.fromDatabase(exception));
        }
    }

    private void showListError(String message) {
        if (binding == null) {
            return;
        }
        binding.staffListMessage.setText(message);
        binding.staffListMessage.setVisibility(View.VISIBLE);
        binding.retryStaffListButton.setVisibility(View.VISIBLE);
    }

    private void setCreateInProgress(boolean inProgress) {
        createInProgress = inProgress;
        binding.createStaffButton.setEnabled(!inProgress);
        binding.createStaffProgress.setVisibility(inProgress ? View.VISIBLE : View.GONE);
        binding.createStaffButton.setText(
                inProgress ? R.string.staff_creating : R.string.staff_create_action);
    }

    private void finishDeactivation() {
        deactivationInProgress = false;
        staffAdapter.setPendingUid(null);
    }

    private void clearForm() {
        binding.staffNameInput.getEditText().setText("");
        binding.staffEmailInput.getEditText().setText("");
        binding.staffMobileInput.getEditText().setText("");
        binding.staffDepartmentInput.getEditText().setText("");
        binding.staffSpecializationInput.getEditText().setText("");
        binding.staffTemporaryPasswordInput.getEditText().setText("");
        binding.statusMessage.setVisibility(View.GONE);
    }

    private void showMessage(String message) {
        binding.statusMessage.setText(message);
        binding.statusMessage.setVisibility(View.VISIBLE);
    }

    private static String text(EditText field) {
        return field == null || field.getText() == null ? "" : field.getText().toString();
    }

    @Override
    public void onDestroyView() {
        if (binding != null) {
            binding.staffList.setAdapter(null);
        }
        staffAdapter = null;
        binding = null;
        super.onDestroyView();
    }
}
