package com.unifix.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.firebase.auth.FirebaseUser;
import com.unifix.R;
import com.unifix.databinding.FragmentRegisterBinding;
import com.unifix.repositories.UserRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.AuthNavigator;
import com.unifix.services.FirebaseServices;
import com.unifix.validation.AuthValidation;

import android.widget.EditText;

public final class RegisterFragment extends Fragment {
    private FragmentRegisterBinding binding;
    private boolean requestInProgress;
    private final UserRepository userRepository = new UserRepository();

    public RegisterFragment() {
        super(R.layout.fragment_register);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentRegisterBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.toolbar.setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.signInLink.setOnClickListener(
                ignored -> NavHostFragment.findNavController(this)
                        .navigate(R.id.action_register_to_login));
        binding.createAccountButton.setOnClickListener(ignored -> register());
        binding.createAccountButton.setEnabled(true);
    }

    private void register() {
        if (requestInProgress || binding == null) {
            return;
        }
        String name = text(binding.fullNameInput.getEditText()).trim();
        String email = text(binding.emailInput.getEditText()).trim();
        String phone = text(binding.phoneInput.getEditText()).trim();
        String department = text(binding.departmentInput.getEditText()).trim();
        String rollNumber = text(binding.rollNumberInput.getEditText()).trim();
        String academicYear = text(binding.academicYearInput.getEditText()).trim();
        String password = text(binding.passwordInput.getEditText());
        String confirmation = text(binding.confirmPasswordInput.getEditText());

        binding.fullNameInput.setError(AuthValidation.validateName(name));
        binding.emailInput.setError(AuthValidation.validateEmail(email));
        binding.phoneInput.setError(AuthValidation.validatePhone(phone));
        binding.departmentInput.setError(
                AuthValidation.validateRequired(department, "department", 100));
        binding.rollNumberInput.setError(
                AuthValidation.validateRequired(rollNumber, "roll number", 50));
        binding.academicYearInput.setError(
                AuthValidation.validateRequired(academicYear, "academic year", 30));
        binding.passwordInput.setError(AuthValidation.validatePassword(password));
        binding.confirmPasswordInput.setError(
                AuthValidation.validatePasswordConfirmation(password, confirmation));
        if (hasValidationErrors()) {
            showMessage("Check the highlighted fields and try again.");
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
                    createAccount(name, email, phone, department, rollNumber, academicYear, password);
                });
    }

    private void createAccount(
            String name,
            String email,
            String phone,
            String department,
            String rollNumber,
            String academicYear,
            String password
    ) {
        FirebaseServices.auth().createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(requireActivity(), task -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    if (!task.isSuccessful()) {
                        setLoading(false);
                        showMessage(AuthErrorMessages.fromAuth(task.getException()));
                        return;
                    }
                    FirebaseUser firebaseUser = FirebaseServices.auth().getCurrentUser();
                    if (firebaseUser == null) {
                        setLoading(false);
                        showMessage("Your account was created. Sign in to complete your profile.");
                        return;
                    }
                    userRepository.createStudentProfile(
                                    firebaseUser.getUid(),
                                    name,
                                    firebaseUser.getEmail() == null ? email : firebaseUser.getEmail(),
                                    phone,
                                    department,
                                    rollNumber,
                                    academicYear)
                            .addOnCompleteListener(requireActivity(), profileTask -> {
                                if (!isAdded() || binding == null) {
                                    return;
                                }
                                if (profileTask.isSuccessful()) {
                                    userRepository.getProfile(firebaseUser.getUid())
                                            .addOnCompleteListener(requireActivity(), readTask -> {
                                                if (!isAdded() || binding == null) {
                                                    return;
                                                }
                                                if (readTask.isSuccessful()
                                                        && readTask.getResult() != null
                                                        && readTask.getResult().getValue(
                                                                com.unifix.models.User.class) != null) {
                                                    AuthNavigator.openRoleDashboard(
                                                            this,
                                                            readTask.getResult().getValue(
                                                                    com.unifix.models.User.class));
                                                } else {
                                                    openProfileCompletion(
                                                            name, phone, department, rollNumber, academicYear);
                                                }
                                            });
                                } else {
                                    Bundle arguments = new Bundle();
                                    arguments.putString("feedback",
                                            "Your account was created, but your profile could not be saved. Complete it now.");
                                    arguments.putString("name", name);
                                    arguments.putString("phone", phone);
                                    arguments.putString("department", department);
                                    arguments.putString("rollNumber", rollNumber);
                                    arguments.putString("academicYear", academicYear);
                                    AuthNavigator.openCompleteProfile(this, arguments);
                                }
                            });
                });
    }

    private boolean hasValidationErrors() {
        return binding.fullNameInput.getError() != null
                || binding.emailInput.getError() != null
                || binding.phoneInput.getError() != null
                || binding.departmentInput.getError() != null
                || binding.rollNumberInput.getError() != null
                || binding.academicYearInput.getError() != null
                || binding.passwordInput.getError() != null
                || binding.confirmPasswordInput.getError() != null;
    }

    private void openProfileCompletion(
            String name,
            String phone,
            String department,
            String rollNumber,
            String academicYear
    ) {
        Bundle arguments = new Bundle();
        arguments.putString("name", name);
        arguments.putString("phone", phone);
        arguments.putString("department", department);
        arguments.putString("rollNumber", rollNumber);
        arguments.putString("academicYear", academicYear);
        AuthNavigator.openCompleteProfile(this, arguments);
    }

    private void setLoading(boolean loading) {
        requestInProgress = loading;
        binding.createAccountButton.setEnabled(!loading);
        binding.registerProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.createAccountButton.setText(
                loading ? R.string.register_loading : R.string.register_action);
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
