package com.unifix.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.unifix.R;
import com.unifix.databinding.FragmentCompleteProfileBinding;
import com.unifix.models.User;
import com.unifix.repositories.UserRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.AuthNavigator;
import com.unifix.services.FirebaseServices;
import com.unifix.validation.AuthValidation;

public final class CompleteProfileFragment extends Fragment {
    private FragmentCompleteProfileBinding binding;
    private boolean requestInProgress;
    private final UserRepository userRepository = new UserRepository();

    public CompleteProfileFragment() {
        super(R.layout.fragment_complete_profile);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentCompleteProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        FirebaseUser firebaseUser = FirebaseServices.auth().getCurrentUser();
        if (firebaseUser == null) {
            AuthNavigator.openLogin(this, getString(R.string.complete_profile_sign_in));
            return;
        }
        binding.emailValue.setText(firebaseUser.getEmail());
        Bundle arguments = getArguments();
        if (arguments != null) {
            binding.nameInput.getEditText().setText(arguments.getString("name", ""));
            binding.phoneInput.getEditText().setText(arguments.getString("phone", ""));
            binding.departmentInput.getEditText().setText(arguments.getString("department", ""));
            binding.rollNumberInput.getEditText().setText(arguments.getString("rollNumber", ""));
            binding.academicYearInput.getEditText().setText(arguments.getString("academicYear", ""));
            String feedback = arguments.getString("feedback");
            if (feedback != null) {
                showMessage(feedback);
            }
        }
        binding.saveProfileButton.setOnClickListener(ignored -> saveProfile());
    }

    private void saveProfile() {
        if (requestInProgress || binding == null) {
            return;
        }
        FirebaseUser firebaseUser = FirebaseServices.auth().getCurrentUser();
        if (firebaseUser == null) {
            AuthNavigator.openLogin(this, getString(R.string.complete_profile_sign_in));
            return;
        }
        String name = text(binding.nameInput.getEditText()).trim();
        String phone = text(binding.phoneInput.getEditText()).trim();
        String department = text(binding.departmentInput.getEditText()).trim();
        String rollNumber = text(binding.rollNumberInput.getEditText()).trim();
        String academicYear = text(binding.academicYearInput.getEditText()).trim();
        binding.nameInput.setError(AuthValidation.validateName(name));
        binding.phoneInput.setError(AuthValidation.validatePhone(phone));
        binding.departmentInput.setError(
                AuthValidation.validateRequired(department, "department", 100));
        binding.rollNumberInput.setError(
                AuthValidation.validateRequired(rollNumber, "roll number", 50));
        binding.academicYearInput.setError(
                AuthValidation.validateRequired(academicYear, "academic year", 30));
        if (hasValidationErrors()) {
            showMessage(getString(R.string.validation_review));
            return;
        }
        setLoading(true);
        FirebaseServices.awaitDatabaseConnection()
                .addOnCompleteListener(requireActivity(), connectionTask -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    if (!connectionTask.isSuccessful()
                            || !Boolean.TRUE.equals(connectionTask.getResult())) {
                        setLoading(false);
                        showMessage(getString(R.string.offline_submission_blocked));
                        return;
                    }
                    createStudentProfile(firebaseUser, name, phone, department, rollNumber, academicYear);
                });
    }

    private void createStudentProfile(
            FirebaseUser firebaseUser,
            String name,
            String phone,
            String department,
            String rollNumber,
            String academicYear
    ) {
        userRepository.createStudentProfile(
                        firebaseUser.getUid(),
                        name,
                        firebaseUser.getEmail() == null ? "" : firebaseUser.getEmail(),
                        phone,
                        department,
                        rollNumber,
                        academicYear)
                .addOnCompleteListener(requireActivity(), task -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    if (!task.isSuccessful()) {
                        setLoading(false);
                        showMessage(AuthErrorMessages.fromDatabase(task.getException()));
                        return;
                    }
                    userRepository.getProfile(firebaseUser.getUid())
                            .addOnCompleteListener(requireActivity(), profileTask -> {
                                if (!isAdded() || binding == null) {
                                    return;
                                }
                                DataSnapshot snapshot = profileTask.getResult();
                                User user = profileTask.isSuccessful() && snapshot != null
                                        ? snapshot.getValue(User.class)
                                        : null;
                                if (user == null || !user.getIsActive()) {
                                    setLoading(false);
                                    showMessage(getString(R.string.profile_load_error));
                                    return;
                                }
                                AuthNavigator.openRoleDashboard(this, user);
                            });
                });
    }

    private boolean hasValidationErrors() {
        return binding.nameInput.getError() != null
                || binding.phoneInput.getError() != null
                || binding.departmentInput.getError() != null
                || binding.rollNumberInput.getError() != null
                || binding.academicYearInput.getError() != null;
    }

    private void setLoading(boolean loading) {
        requestInProgress = loading;
        binding.saveProfileButton.setEnabled(!loading);
        binding.profileProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.saveProfileButton.setText(
                loading ? R.string.profile_saving : R.string.complete_profile_action);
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
        super.onDestroyView();
        binding = null;
    }
}
