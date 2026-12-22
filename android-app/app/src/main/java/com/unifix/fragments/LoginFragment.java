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
        UserSession.setState(UserSession.State.LOADING);
        FirebaseServices.auth().signInWithEmailAndPassword(email.trim(), password)
                .addOnCompleteListener(requireActivity(), task -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    if (!task.isSuccessful()) {
                        UserSession.setState(UserSession.State.SIGNED_OUT_OR_EXPIRED);
                        setLoading(false);
                        showMessage(AuthErrorMessages.fromAuth(task.getException()));
                        return;
                    }
                    FirebaseUser firebaseUser = FirebaseServices.auth().getCurrentUser();
                    if (firebaseUser == null) {
                        UserSession.setState(UserSession.State.SIGNED_OUT_OR_EXPIRED);
                        setLoading(false);
                        showMessage("We couldn't verify your session. Please sign in again.");
                        return;
                    }
                    loadProfile(firebaseUser);
                });
    }

    private void loadProfile(FirebaseUser firebaseUser) {
        UserSession.setState(UserSession.State.LOADING);
        userRepository.getProfile(firebaseUser.getUid()).addOnCompleteListener(
                requireActivity(),
                task -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    if (!task.isSuccessful()) {
                        com.google.firebase.database.DatabaseError error =
                                com.google.firebase.database.DatabaseError.fromException(
                                        task.getException());
                        UserSession.recordDatabaseError(error);
                        setLoading(false);
                        showMessage(AuthErrorMessages.fromDatabase(
                                error, "users/" + firebaseUser.getUid()));
                        return;
                    }
                    DataSnapshot snapshot = task.getResult();
                    UserSession.State state = UserSession.resolveProfile(
                            firebaseUser.getUid(), snapshot);
                    if (state == UserSession.State.MISSING_PROFILE) {
                        setLoading(false);
                        Bundle profile = new Bundle();
                        profile.putString("feedback", "Complete your profile to continue.");
                        AuthNavigator.openCompleteProfile(this, profile);
                        return;
                    }
                    if (state == UserSession.State.INACTIVE) {
                        FirebaseServices.auth().signOut();
                        UserSession.setState(UserSession.State.INACTIVE);
                        setLoading(false);
                        showMessage(getString(R.string.account_inactive));
                        return;
                    }
                    if (state == UserSession.State.INCORRECT_ROLE) {
                        FirebaseServices.auth().signOut();
                        setLoading(false);
                        showMessage("This account has an unrecognized role. Role must be student, admin or staff.");
                        return;
                    }
                    if (state != UserSession.State.ACTIVE) {
                        setLoading(false);
                        showMessage(getString(R.string.profile_invalid));
                        return;
                    }
                    User user = UserSession.getCurrentUser();
                    if (user == null) {
                        UserSession.setState(UserSession.State.INVALID_PROFILE);
                        setLoading(false);
                        showMessage(getString(R.string.profile_invalid));
                        return;
                    }
                    AuthNavigator.openRoleDashboard(this, user);
                });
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

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
