package com.unifix.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;
import com.unifix.R;
import com.unifix.databinding.FragmentProfileBinding;
import com.unifix.models.User;
import com.unifix.repositories.UserRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.AuthNavigator;
import com.unifix.services.FirebaseServices;
import com.unifix.services.RealtimeListenerRegistry;
import com.unifix.services.UserSession;
import com.unifix.utils.ThemePreferences;
import com.unifix.validation.AuthValidation;

public final class ProfileFragment extends Fragment {
    private FragmentProfileBinding binding;
    private final UserRepository userRepository = new UserRepository();
    private String uid;
    private boolean requestInProgress;
    private ValueEventListener profileListener;

    public ProfileFragment() {
        super(R.layout.fragment_profile);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        FirebaseUser firebaseUser = FirebaseServices.auth().getCurrentUser();
        if (firebaseUser == null) {
            UserSession.setState(UserSession.State.SIGNED_OUT_OR_EXPIRED);
            AuthNavigator.openLogin(this, getString(R.string.session_expired));
            return;
        }
        uid = firebaseUser.getUid();
        binding.profileEmail.setText(firebaseUser.getEmail());
        binding.saveProfileButton.setOnClickListener(ignored -> saveProfile());
        binding.logoutButton.setOnClickListener(ignored -> logout());
        binding.themeButton.setText(themeLabel(ThemePreferences.getMode(requireContext())));
        binding.themeButton.setOnClickListener(ignored -> showThemeOptions());
        attachProfileListener();
    }

    private void showThemeOptions() {
        String[] modes = {
                ThemePreferences.SYSTEM,
                ThemePreferences.LIGHT,
                ThemePreferences.DARK
        };
        String[] labels = getResources().getStringArray(R.array.theme_mode_labels);
        String selectedMode = ThemePreferences.getMode(requireContext());
        int selectedIndex = 0;
        for (int index = 0; index < modes.length; index++) {
            if (modes[index].equals(selectedMode)) {
                selectedIndex = index;
                break;
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.theme_preference_title)
                .setSingleChoiceItems(labels, selectedIndex, (dialog, which) -> {
                    dialog.dismiss();
                    ThemePreferences.setMode(requireContext(), modes[which]);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @NonNull
    private String themeLabel(@NonNull String mode) {
        if (ThemePreferences.LIGHT.equals(mode)) return getString(R.string.theme_light);
        if (ThemePreferences.DARK.equals(mode)) return getString(R.string.theme_dark);
        return getString(R.string.theme_system);
    }

    private void attachProfileListener() {
        profileListener = userRepository.observeProfile(uid, new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded() || binding == null) {
                    return;
                }
                FirebaseUser authenticatedUser = FirebaseServices.auth().getCurrentUser();
                if (authenticatedUser == null || !uid.equals(authenticatedUser.getUid())) {
                    return;
                }
                UserSession.State state = UserSession.resolveProfile(uid, snapshot);
                if (state == UserSession.State.INACTIVE) {
                    FirebaseServices.auth().signOut();
                    UserSession.setState(UserSession.State.INACTIVE);
                    AuthNavigator.openLogin(
                            ProfileFragment.this, getString(R.string.account_inactive));
                    return;
                }
                if (state != UserSession.State.ACTIVE) {
                    binding.profileProgress.setVisibility(View.GONE);
                    showMessage(getString(R.string.profile_invalid));
                    return;
                }
                User user = UserSession.getCurrentUser();
                if (user == null) {
                    UserSession.setState(UserSession.State.INVALID_PROFILE);
                    binding.profileProgress.setVisibility(View.GONE);
                    showMessage(getString(R.string.profile_invalid));
                    return;
                }
                binding.profileName.setText(user.getName());
                binding.profileRole.setText(user.getRole());
                binding.profileInitials.setText(initials(user.getName()));
                String rollNumber = user.getRollNumber() == null
                        || user.getRollNumber().isEmpty()
                        ? getString(R.string.profile_not_available)
                        : user.getRollNumber();
                String academicYear = user.getAcademicYear() == null
                        || user.getAcademicYear().isEmpty()
                        ? getString(R.string.profile_not_available)
                        : user.getAcademicYear();
                binding.profileAcademic.setText(getString(
                        R.string.profile_academic_format,
                        rollNumber,
                        academicYear));
                binding.nameInput.getEditText().setText(user.getName());
                binding.phoneInput.getEditText().setText(user.getPhone());
                binding.departmentInput.getEditText().setText(user.getDepartment());
                binding.profileProgress.setVisibility(View.GONE);
                binding.profileForm.setVisibility(View.VISIBLE);
                binding.statusMessage.setVisibility(View.GONE);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isAdded() || binding == null) {
                    return;
                }
                UserSession.recordDatabaseError(error);
                binding.profileProgress.setVisibility(View.GONE);
                showMessage(AuthErrorMessages.fromDatabase(error, "users/" + uid));
            }
        });
    }

    private void saveProfile() {
        if (requestInProgress || binding == null || uid == null) {
            return;
        }
        String name = text(binding.nameInput.getEditText()).trim();
        String phone = text(binding.phoneInput.getEditText()).trim();
        String department = text(binding.departmentInput.getEditText()).trim();
        binding.nameInput.setError(AuthValidation.validateName(name));
        binding.phoneInput.setError(AuthValidation.validateOptionalPhone(phone));
        binding.departmentInput.setError(AuthValidation.validateOptional(department, "department", 100));
        if (binding.nameInput.getError() != null
                || binding.phoneInput.getError() != null
                || binding.departmentInput.getError() != null) {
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
                    userRepository.updateEditableProfile(uid, name, phone, department)
                            .addOnCompleteListener(requireActivity(), task -> {
                                if (!isAdded() || binding == null) {
                                    return;
                                }
                                setLoading(false);
                                if (task.isSuccessful()) {
                                    showMessage(getString(R.string.profile_saved));
                                } else {
                                    showMessage(AuthErrorMessages.fromDatabase(
                                            task.getException(), "users/" + uid));
                                }
                            });
                });
    }

    private void logout() {
        if (profileListener != null && uid != null) {
            userRepository.stopObservingProfile(uid, profileListener);
            profileListener = null;
        }
        RealtimeListenerRegistry.removeAll();
        FirebaseServices.auth().signOut();
        UserSession.clear();
        AuthNavigator.openLogin(this, null);
    }

    private void setLoading(boolean loading) {
        requestInProgress = loading;
        binding.saveProfileButton.setEnabled(!loading);
        binding.profileProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.saveProfileButton.setText(
                loading ? R.string.profile_saving : R.string.profile_save_action);
    }

    private static String initials(String name) {
        if (name == null) return "?";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) return "?";
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1))
                .toUpperCase();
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
        if (profileListener != null && uid != null) {
            userRepository.stopObservingProfile(uid, profileListener);
            profileListener = null;
        }
        super.onDestroyView();
        binding = null;
    }
}
