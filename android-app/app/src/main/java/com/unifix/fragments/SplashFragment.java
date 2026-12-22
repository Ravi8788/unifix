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
import com.google.firebase.database.DatabaseError;
import com.unifix.models.User;
import com.unifix.R;
import com.unifix.databinding.FragmentSplashBinding;
import com.unifix.repositories.UserRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.AuthNavigator;
import com.unifix.services.FirebaseServices;
import com.unifix.services.UserSession;

public final class SplashFragment extends Fragment {
    private FragmentSplashBinding binding;
    private final UserRepository userRepository = new UserRepository();
    private String pendingFeedback;

    public SplashFragment() {
        super(R.layout.fragment_splash);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentSplashBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Bundle arguments = getArguments();
        pendingFeedback = arguments == null ? null : arguments.getString("feedback");
        binding.retryButton.setOnClickListener(ignored -> checkSession());
        checkSession();
    }

    private void checkSession() {
        if (binding == null) {
            return;
        }
        binding.retryButton.setVisibility(View.GONE);
        binding.splashProgress.setVisibility(View.VISIBLE);
        binding.statusMessage.setText(R.string.splash_checking);
        binding.statusMessage.setVisibility(View.VISIBLE);
        FirebaseUser firebaseUser;
        try {
            firebaseUser = FirebaseServices.auth().getCurrentUser();
        } catch (IllegalStateException exception) {
            showRetry(getString(R.string.firebase_initialization_error));
            return;
        }
        if (firebaseUser == null) {
            showLogin(pendingFeedback);
            return;
        }
        userRepository.getProfile(firebaseUser.getUid()).addOnCompleteListener(
                requireActivity(),
                task -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    binding.splashProgress.setVisibility(View.GONE);
                    if (!task.isSuccessful()) {
                        DatabaseError databaseError = DatabaseError.fromException(task.getException());
                        if (databaseError.getCode() == DatabaseError.PERMISSION_DENIED) {
                            FirebaseServices.auth().signOut();
                            UserSession.clear();
                            showLogin(getString(R.string.inactive_or_expired));
                        } else {
                            showRetry(AuthErrorMessages.fromDatabase(databaseError));
                        }
                        return;
                    }
                    DataSnapshot snapshot = task.getResult();
                    User user = snapshot == null ? null : snapshot.getValue(User.class);
                    if (user == null) {
                        Bundle profile = new Bundle();
                        profile.putString("feedback", getString(R.string.complete_profile_prompt));
                        AuthNavigator.openCompleteProfile(this, profile);
                        return;
                    }
                    if (!user.getIsActive()) {
                        FirebaseServices.auth().signOut();
                        UserSession.clear();
                        showLogin(getString(R.string.account_inactive));
                        return;
                    }
                    if (!firebaseUser.getUid().equals(user.getUid())
                            || !isSupportedRole(user.getRole())) {
                        FirebaseServices.auth().signOut();
                        UserSession.clear();
                        showLogin(getString(R.string.profile_invalid));
                        return;
                    }
                    AuthNavigator.openRoleDashboard(this, user);
                });
    }

    private void showRetry(String message) {
        if (binding == null) {
            return;
        }
        binding.splashProgress.setVisibility(View.GONE);
        binding.statusMessage.setText(message);
        binding.statusMessage.setVisibility(View.VISIBLE);
        binding.retryButton.setVisibility(View.VISIBLE);
    }

    private void showLogin(String message) {
        if (!isAdded()) {
            return;
        }
        NavHostFragment.findNavController(this)
                .navigate(R.id.action_splash_to_login, feedback(message));
    }

    private static Bundle feedback(String message) {
        Bundle arguments = new Bundle();
        if (message != null) {
            arguments.putString("feedback", message);
        }
        return arguments;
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
