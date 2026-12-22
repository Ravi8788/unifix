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
import com.google.firebase.database.DataSnapshot;
import com.unifix.R;
import com.unifix.databinding.FragmentLoginBinding;
import com.unifix.models.User;
import com.unifix.repositories.UserRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.AuthNavigator;
import com.unifix.services.FirebaseServices;
import com.unifix.services.UserSession;
import com.unifix.validation.AuthValidation;

public final class LoginFragment extends Fragment {
    private FragmentLoginBinding binding;
    private boolean requestInProgress;
    private final UserRepository userRepository = new UserRepository();

    public LoginFragment() {
        super(R.layout.fragment_login);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentLoginBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        String feedback = getArguments() == null ? null : getArguments().getString("feedback");
        if (feedback != null) {
            binding.statusMessage.setText(feedback);
            binding.statusMessage.setVisibility(View.VISIBLE);
        }
        binding.toolbar.setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.createAccount.setOnClickListener(
                ignored -> NavHostFragment.findNavController(this)
                        .navigate(R.id.action_login_to_register));
        binding.forgotPassword.setOnClickListener(
                ignored -> NavHostFragment.findNavController(this)
                        .navigate(R.id.action_login_to_forgot_password));
        binding.signInButton.setOnClickListener(ignored -> signIn());
    }

    private void signIn() {
        if (requestInProgress || binding == null) {
            return;
        }
        String email = text(binding.emailInput.getEditText());
        String password = text(binding.passwordInput.getEditText());
        String emailError = AuthValidation.validateEmail(email);
        String passwordError = password.isEmpty() ? "Enter your password." : null;
        binding.emailInput.setError(emailError);
        binding.passwordInput.setError(passwordError);
        if (emailError != null || passwordError != null) {
            showMessage("Check the highlighted fields and try again.");
            return;
        }
        setLoading(true);
        FirebaseServices.auth().signInWithEmailAndPassword(email.trim(), password)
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
                        showMessage("We couldn't verify your session. Please sign in again.");
                        return;
                    }
                    loadProfile(firebaseUser);
                });
    }

    private void loadProfile(FirebaseUser firebaseUser) {
        userRepository.getProfile(firebaseUser.getUid()).addOnCompleteListener(
                requireActivity(),
                task -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    if (!task.isSuccessful()) {
                        finishWithError(AuthErrorMessages.fromDatabase(task.getException()));
                        return;
                    }
                    DataSnapshot snapshot = task.getResult();
                    User user = snapshot == null ? null : snapshot.getValue(User.class);
                    if (user == null) {
                        Bundle profile = new Bundle();
                        profile.putString("feedback", "Complete your profile to continue.");
                        AuthNavigator.openCompleteProfile(this, profile);
                        return;
                    }
                    if (!user.getIsActive()) {
                        FirebaseServices.auth().signOut();
                        UserSession.clear();
                        finishWithError("This account is inactive. Contact your campus administrator.");
                        return;
                    }
                    if (!isSupportedRole(user.getRole()) || !firebaseUser.getUid().equals(user.getUid())) {
                        FirebaseServices.auth().signOut();
                        UserSession.clear();
                        finishWithError("Your account profile is incomplete. Contact your campus administrator.");
                        return;
                    }
                    AuthNavigator.openRoleDashboard(this, user);
                });
    }

    private void finishWithError(String message) {
        setLoading(false);
        FirebaseServices.auth().signOut();
        UserSession.clear();
        showMessage(message);
    }

    private void setLoading(boolean loading) {
        requestInProgress = loading;
        binding.signInButton.setEnabled(!loading);
        binding.loginProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.signInButton.setText(loading ? R.string.login_loading : R.string.login_action);
    }

    private void showMessage(String message) {
        binding.statusMessage.setText(message);
        binding.statusMessage.setVisibility(View.VISIBLE);
    }

    private static String text(android.widget.EditText field) {
        return field == null || field.getText() == null ? "" : field.getText().toString();
    }

    private static boolean isSupportedRole(String role) {
        return User.ROLE_STUDENT.equals(role)
                || User.ROLE_ADMIN.equals(role)
                || User.ROLE_STAFF.equals(role);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
