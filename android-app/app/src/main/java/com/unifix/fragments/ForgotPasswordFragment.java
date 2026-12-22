package com.unifix.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.firebase.auth.FirebaseAuthException;
import com.unifix.R;
import com.unifix.databinding.FragmentForgotPasswordBinding;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.FirebaseServices;
import com.unifix.validation.AuthValidation;

public final class ForgotPasswordFragment extends Fragment {
    private FragmentForgotPasswordBinding binding;
    private boolean requestInProgress;

    public ForgotPasswordFragment() {
        super(R.layout.fragment_forgot_password);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentForgotPasswordBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.toolbar.setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.sendResetButton.setEnabled(true);
        binding.sendResetButton.setOnClickListener(ignored -> sendReset());
    }

    private void sendReset() {
        if (requestInProgress || binding == null) {
            return;
        }
        String email = binding.emailInput.getEditText() == null
                ? ""
                : binding.emailInput.getEditText().getText().toString().trim();
        String validationError = AuthValidation.validateEmail(email);
        binding.emailInput.setError(validationError);
        if (validationError != null) {
            showMessage(validationError);
            return;
        }
        setLoading(true);
        FirebaseServices.auth().sendPasswordResetEmail(email)
                .addOnCompleteListener(requireActivity(), task -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    setLoading(false);
                    if (task.isSuccessful() || isUnknownEmail(task.getException())) {
                        showMessage(getString(R.string.reset_generic_success));
                    } else {
                        showMessage(AuthErrorMessages.fromAuth(task.getException()));
                    }
                });
    }

    private void setLoading(boolean loading) {
        requestInProgress = loading;
        binding.sendResetButton.setEnabled(!loading);
        binding.resetProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.sendResetButton.setText(loading ? R.string.reset_loading : R.string.forgot_action);
    }

    private void showMessage(String message) {
        binding.statusMessage.setText(message);
        binding.statusMessage.setVisibility(View.VISIBLE);
    }

    private static boolean isUnknownEmail(Exception exception) {
        return exception instanceof FirebaseAuthException
                && "ERROR_USER_NOT_FOUND".equals(
                        ((FirebaseAuthException) exception).getErrorCode());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
