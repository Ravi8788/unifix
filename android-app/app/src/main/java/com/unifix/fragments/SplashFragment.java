package com.unifix.fragments;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
    private static final long PROFILE_LOAD_TIMEOUT_MS = 15_000L;

    private FragmentSplashBinding binding;
    private final UserRepository userRepository = new UserRepository();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private String pendingFeedback;
    private int sessionCheckGeneration;
    private Runnable profileLoadTimeout;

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
        int requestGeneration = ++sessionCheckGeneration;
        clearProfileLoadTimeout();
        UserSession.setState(UserSession.State.LOADING);
        binding.retryButton.setVisibility(View.GONE);
        binding.splashProgress.setVisibility(View.VISIBLE);
        binding.statusMessage.setText(R.string.splash_checking);
        binding.statusMessage.setVisibility(View.VISIBLE);
        FirebaseUser firebaseUser;
        try {
            firebaseUser = FirebaseServices.auth().getCurrentUser();
        } catch (IllegalStateException exception) {
            UserSession.setState(UserSession.State.ERROR);
            showRetry(getString(R.string.firebase_initialization_error));
            return;
        }
        if (firebaseUser == null) {
            UserSession.setState(UserSession.State.SIGNED_OUT_OR_EXPIRED);
            showLogin(pendingFeedback);
            return;
        }
        Runnable timeout = () -> {
            if (requestGeneration != sessionCheckGeneration || binding == null) {
                return;
            }
            profileLoadTimeout = null;
            sessionCheckGeneration++;
            UserSession.setState(UserSession.State.ERROR);
            showRetry(getString(R.string.profile_load_error));
        };
        profileLoadTimeout = timeout;
        mainHandler.postDelayed(timeout, PROFILE_LOAD_TIMEOUT_MS);
        userRepository.getProfile(firebaseUser.getUid()).addOnCompleteListener(
                requireActivity(),
                task -> {
                    if (requestGeneration != sessionCheckGeneration
                            || !isAdded() || binding == null) {
                        return;
                    }
                    clearProfileLoadTimeout();
                    binding.splashProgress.setVisibility(View.GONE);
                    if (!task.isSuccessful()) {
                        DatabaseError databaseError = DatabaseError.fromException(task.getException());
                        UserSession.recordDatabaseError(databaseError);
                        showRetry(AuthErrorMessages.fromDatabase(
                                databaseError, "users/" + firebaseUser.getUid()));
                        return;
                    }
                    DataSnapshot snapshot = task.getResult();
                    UserSession.State state = UserSession.resolveProfile(
                            firebaseUser.getUid(), snapshot);
                    if (state == UserSession.State.MISSING_PROFILE) {
                        Bundle profile = new Bundle();
                        profile.putString("feedback", getString(R.string.complete_profile_prompt));
                        AuthNavigator.openCompleteProfile(this, profile);
                        return;
                    }
                    if (state == UserSession.State.INACTIVE) {
                        FirebaseServices.auth().signOut();
                        UserSession.setState(UserSession.State.INACTIVE);
                        showLogin(getString(R.string.account_inactive));
                        return;
                    }
                    if (state == UserSession.State.INCORRECT_ROLE) {
                        FirebaseServices.auth().signOut();
                        showLogin("This account has an unrecognized role. Contact the campus administrator.");
                        return;
                    }
                    if (state != UserSession.State.ACTIVE) {
                        showRetry(getString(R.string.profile_invalid));
                        return;
                    }
                    User user = UserSession.getCurrentUser();
                    if (user == null) {
                        UserSession.setState(UserSession.State.INVALID_PROFILE);
                        showRetry(getString(R.string.profile_invalid));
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

    private void clearProfileLoadTimeout() {
        if (profileLoadTimeout != null) {
            mainHandler.removeCallbacks(profileLoadTimeout);
            profileLoadTimeout = null;
        }
    }

    @Override
    public void onDestroyView() {
        sessionCheckGeneration++;
        clearProfileLoadTimeout();
        super.onDestroyView();
        binding = null;
    }
}
