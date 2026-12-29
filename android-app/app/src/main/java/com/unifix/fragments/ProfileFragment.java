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

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;
import com.unifix.constants.FeatureFlags;
import com.unifix.utils.ProfilePhotoController;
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
    private ValueEventListener profileImageListener;
    private ProfilePhotoController photoController;

    public ProfileFragment() {
        super(R.layout.fragment_profile);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        photoController = new ProfilePhotoController(this);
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
        binding.toolbar.getRoot().setTitle(R.string.profile_title);
        FirebaseUser firebaseUser = FirebaseServices.auth().getCurrentUser();
        if (firebaseUser == null) {
            UserSession.setState(UserSession.State.SIGNED_OUT_OR_EXPIRED);
            AuthNavigator.openLogin(this, getString(R.string.session_expired));
            return;
        }
        uid = firebaseUser.getUid();
        binding.profileEmail.setText(firebaseUser.getEmail());
        photoController.bind(
                binding.profileImage,
                binding.profileInitials,
                binding.profilePhotoButton,
                new ProfilePhotoController.Listener() {
                    @Override
                    public void onPhotoReady(@NonNull String base64) {
                        saveProfilePhoto(base64);
                    }

                    @Override
                    public void onPhotoError(@NonNull String message) {
                        showMessage(message);
                    }
                });
        binding.saveProfileButton.setOnClickListener(ignored -> saveProfile());
        binding.logoutButton.setOnClickListener(ignored -> logout());
        binding.adminQrLoginButton.setOnClickListener(ignored -> {
            User current = UserSession.getCurrentUser();
            if (FeatureFlags.QR_LOGIN_ENABLED && current != null
                    && User.ROLE_ADMIN.equals(current.getRole())) {
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_adminProfile_to_adminQrLogin);
            }
        });
        binding.themeToggleGroup.check(themeButtonId(
                ThemePreferences.getMode(requireContext())));
        binding.themeToggleGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) {
                ThemePreferences.setMode(requireContext(), themeMode(checkedId));
            }
        });
        attachProfileListener();
        attachProfileImageListener();
    }

    private int themeButtonId(@NonNull String mode) {
        if (ThemePreferences.LIGHT.equals(mode)) return R.id.theme_light;
        if (ThemePreferences.DARK.equals(mode)) return R.id.theme_dark;
        return R.id.theme_system;
    }

    @NonNull
    private String themeMode(int buttonId) {
        if (buttonId == R.id.theme_light) return ThemePreferences.LIGHT;
        if (buttonId == R.id.theme_dark) return ThemePreferences.DARK;
        return ThemePreferences.SYSTEM;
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
                binding.profileRole.setText(roleLabel(user.getRole()));
                binding.adminQrLoginButton.setVisibility(
                        FeatureFlags.QR_LOGIN_ENABLED
                                && User.ROLE_ADMIN.equals(user.getRole())
                                ? View.VISIBLE : View.GONE);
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

    private void attachProfileImageListener() {
        profileImageListener = userRepository.observeProfileImage(uid, new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded() || binding == null || photoController == null) return;
                FirebaseUser authenticatedUser = FirebaseServices.auth().getCurrentUser();
                if (authenticatedUser == null || !uid.equals(authenticatedUser.getUid())) return;
                photoController.setImageData(snapshot.child("data").getValue(String.class));
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isAdded() || binding == null) return;
                UserSession.recordDatabaseError(error);
                showMessage(AuthErrorMessages.fromDatabase(error, "profileImages/" + uid));
            }
        });
    }

    private void saveProfilePhoto(@NonNull String base64) {
        if (binding == null || uid == null) return;
        binding.profileProgress.setVisibility(View.VISIBLE);
        binding.profilePhotoButton.setEnabled(false);
        binding.statusMessage.setVisibility(View.GONE);
        FirebaseServices.awaitDatabaseConnection()
                .addOnCompleteListener(requireActivity(), connectionTask -> {
                    if (!isAdded() || binding == null) return;
                    if (!connectionTask.isSuccessful()
                            || !Boolean.TRUE.equals(connectionTask.getResult())) {
                        binding.profileProgress.setVisibility(View.GONE);
                        binding.profilePhotoButton.setEnabled(true);
                        showMessage(getString(R.string.offline_submission_blocked));
                        return;
                    }
                    userRepository.saveProfileImage(uid, base64)
                            .addOnCompleteListener(requireActivity(), task -> {
                                if (!isAdded() || binding == null) return;
                                binding.profileProgress.setVisibility(View.GONE);
                                binding.profilePhotoButton.setEnabled(true);
                                if (task.isSuccessful()) {
                                    showSuccessMessage(getString(R.string.profile_photo_saved));
                                } else {
                                    showMessage(AuthErrorMessages.fromDatabase(
                                            task.getException(), "profileImages/" + uid));
                                }
                            });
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
                                    showSuccessMessage(getString(R.string.profile_saved));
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

    private String roleLabel(@Nullable String role) {
        if (User.ROLE_ADMIN.equals(role)) return getString(R.string.profile_role_admin);
        if (User.ROLE_STAFF.equals(role)) return getString(R.string.profile_role_staff);
        return getString(R.string.profile_role_student);
    }

    private void showMessage(String message) {
        binding.statusMessage.setText(message);
        binding.statusMessage.setTextColor(
                requireContext().getColor(R.color.error));
        binding.statusMessage.setVisibility(View.VISIBLE);
    }

    private void showSuccessMessage(String message) {
        binding.statusMessage.setText(message);
        binding.statusMessage.setTextColor(
                requireContext().getColor(R.color.success));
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
        if (profileImageListener != null && uid != null) {
            userRepository.stopObservingProfileImage(uid, profileImageListener);
            profileImageListener = null;
        }
        if (photoController != null) photoController.unbind();
        super.onDestroyView();
        binding = null;
    }

    @Override
    public void onDestroy() {
        if (photoController != null) photoController.shutdown();
        super.onDestroy();
    }
}
