package com.unifix.fragments;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.unifix.R;
import com.unifix.databinding.FragmentAdminQrLoginBinding;
import com.unifix.models.User;
import com.unifix.services.FirebaseServices;
import com.unifix.services.QrLoginApi;
import com.unifix.services.UserSession;

import java.text.DateFormat;
import java.util.Date;
import java.util.regex.Pattern;

public final class AdminQrLoginFragment extends Fragment {
    private static final Pattern SESSION_ID = Pattern.compile("[A-Za-z0-9_-]{32}");
    private FragmentAdminQrLoginBinding binding;
    private String sessionId;
    private boolean requestInProgress;

    public AdminQrLoginFragment() {
        super(R.layout.fragment_admin_qr_login);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull android.view.LayoutInflater inflater,
            @Nullable android.view.ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentAdminQrLoginBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.toolbar.getRoot().setTitle(R.string.qr_login_title);
        binding.toolbar.getRoot().setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        if (!isActiveAdmin()) {
            showMessage(getString(R.string.qr_login_not_active_admin), true);
            binding.qrScanButton.setEnabled(false);
            return;
        }
        binding.qrScanButton.setOnClickListener(ignored -> startScan());
        binding.qrApproveButton.setOnClickListener(ignored -> confirmDecision(true));
        binding.qrRejectButton.setOnClickListener(ignored -> confirmDecision(false));
    }

    private boolean isActiveAdmin() {
        User profile = UserSession.getCurrentUser();
        FirebaseUser firebaseUser = FirebaseServices.auth().getCurrentUser();
        return profile != null && User.ROLE_ADMIN.equals(profile.getRole())
                && firebaseUser != null && profile.getUid().equals(firebaseUser.getUid());
    }

    private void startScan() {
        if (requestInProgress || binding == null || !isActiveAdmin()) return;
        sessionId = null;
        binding.qrSessionDetails.setVisibility(View.GONE);
        binding.qrCodeInput.setError(null);
        if (binding.qrCodeInput.getEditText() != null) {
            binding.qrCodeInput.getEditText().setText("");
        }
        showMessage("", false);
        showMessage(getString(R.string.qr_login_loading), false);
        setBusy(true);
        GmsBarcodeScannerOptions options = new GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build();
        GmsBarcodeScanning.getClient(requireActivity(), options).startScan()
                .addOnSuccessListener(barcode -> {
                    if (binding == null) return;
                    String scannedValue = barcode == null ? null : barcode.getRawValue();
                    if (scannedValue == null || !SESSION_ID.matcher(scannedValue).matches()) {
                        showMessage(getString(R.string.qr_login_scan_failed), true);
                        setBusy(false);
                        return;
                    }
                    sessionId = scannedValue;
                    authenticateForInfo();
                })
                .addOnFailureListener(error -> {
                    if (binding == null) return;
                    showMessage(getString(R.string.qr_login_scan_failed), true);
                    setBusy(false);
                })
                .addOnCanceledListener(() -> {
                    if (binding == null) return;
                    showMessage(getString(R.string.qr_login_scanner_cancelled), false);
                    setBusy(false);
                });
    }

    private void authenticateForInfo() {
        FirebaseUser user = FirebaseServices.auth().getCurrentUser();
        if (user == null || !isActiveAdmin()) {
            showMessage(getString(R.string.qr_login_not_active_admin), true);
            setBusy(false);
            return;
        }
        user.getIdToken(true).addOnCompleteListener(task -> {
            if (binding == null) return;
            if (!task.isSuccessful() || task.getResult() == null) {
                setBusy(false);
                showRequestError(task.getException());
                return;
            }
            QrLoginApi.loadSessionInfo(
                    sessionId,
                    task.getResult().getToken(),
                    (session, error) -> {
                        if (binding == null) return;
                        if (error != null) {
                            setBusy(false);
                            showRequestError(error);
                            return;
                        }
                        if (session == null) {
                            showMessage(getString(R.string.qr_login_server_error), true);
                            setBusy(false);
                            return;
                        }
                        if (!"pending".equals(session.status)) {
                            setBusy(false);
                            showSessionState(session.status, session.reason);
                            return;
                        }
                        if (session.expiresAt <= 0 || session.browser.isEmpty()) {
                            showMessage(getString(R.string.qr_login_server_error), true);
                            setBusy(false);
                            return;
                        }
                        DateFormat dateFormat = DateFormat.getDateTimeInstance(
                                DateFormat.MEDIUM, DateFormat.SHORT);
                        binding.qrBrowser.setText(getString(
                                R.string.qr_login_browser, session.browser));
                        binding.qrRequestedAt.setText(getString(
                                R.string.qr_login_requested_at,
                                dateFormat.format(new Date(session.createdAt))));
                        binding.qrExpiresAt.setText(getString(
                                R.string.qr_login_expires_at,
                                dateFormat.format(new Date(session.expiresAt))));
                        binding.qrSessionDetails.setVisibility(View.VISIBLE);
                        showMessage("", false);
                        setBusy(false);
                    });
        });
    }

    private void confirmDecision(boolean approve) {
        if (binding == null || requestInProgress || sessionId == null) return;
        String code = binding.qrCodeInput.getEditText() == null
                ? "" : binding.qrCodeInput.getEditText().getText().toString().trim();
        if (!code.matches("[0-9]{2}")) {
            binding.qrCodeInput.setError(getString(R.string.qr_login_invalid_code));
            return;
        }
        int message = approve
                ? R.string.qr_login_confirm_approve : R.string.qr_login_confirm_reject;
        setBusy(true);
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(message)
                .setNegativeButton(android.R.string.cancel,
                        (dialog, which) -> setBusy(false))
                .setPositiveButton(approve ? R.string.qr_login_approve : R.string.qr_login_reject,
                        (dialog, which) -> submitDecision(code, approve))
                .setOnCancelListener(dialog -> setBusy(false))
                .show();
    }

    private void submitDecision(String code, boolean approve) {
        if (binding == null || sessionId == null || !isActiveAdmin()) {
            setBusy(false);
            showMessage(getString(R.string.qr_login_not_active_admin), true);
            return;
        }
        FirebaseUser user = FirebaseServices.auth().getCurrentUser();
        if (user == null) {
            setBusy(false);
            showMessage(getString(R.string.qr_login_not_active_admin), true);
            return;
        }
        setBusy(true);
        user.getIdToken(true).addOnCompleteListener(tokenTask -> {
            if (binding == null) return;
            if (!tokenTask.isSuccessful() || tokenTask.getResult() == null) {
                setBusy(false);
                showRequestError(tokenTask.getException());
                return;
            }
            QrLoginApi.decide(
                    sessionId,
                    code,
                    approve,
                    tokenTask.getResult().getToken(),
                    (result, error) -> {
                        if (binding == null) return;
                        setBusy(false);
                        if (error != null || result == null) {
                            showRequestError(error);
                        } else if ("pending".equals(result.status)
                                && "wrong_code".equals(result.reason)
                                && result.attemptsRemaining > 0) {
                            if (binding.qrCodeInput.getEditText() != null) {
                                binding.qrCodeInput.getEditText().setText("");
                            }
                            String remaining = getResources().getQuantityString(
                                    R.plurals.qr_login_attempts_remaining,
                                    result.attemptsRemaining,
                                    result.attemptsRemaining);
                            showMessage(getString(
                                    R.string.qr_login_wrong_code_attempts, remaining), true);
                        } else if ("rejected".equals(result.status)
                                && "too_many_wrong_codes".equals(result.reason)) {
                            hideDecisionForm();
                            showMessage(getString(R.string.qr_login_attempts_exhausted), true);
                        } else if ("rejected".equals(result.status)
                                && "wrong_code".equals(result.reason)) {
                            hideDecisionForm();
                            showMessage(getString(R.string.qr_login_wrong_code), true);
                        } else if ("approved".equals(result.status)) {
                            hideDecisionForm();
                            showMessage(getString(R.string.qr_login_approved), false);
                        } else {
                            showSessionState(result.status, result.reason);
                        }
                    });
        });
    }

    private void showRequestError(@Nullable Exception error) {
        if (binding == null) return;
        if (isNetworkError(error)) {
            showMessage(getString(R.string.qr_login_network_error), true);
        } else if (error instanceof QrLoginApi.ApiException) {
            QrLoginApi.ApiException apiError = (QrLoginApi.ApiException) error;
            if ("ADMIN_REQUIRED".equals(apiError.code)) {
                hideDecisionForm();
                binding.qrScanButton.setEnabled(false);
                showMessage(getString(R.string.qr_login_not_active_admin), true);
            } else if ("SESSION_EXPIRED".equals(apiError.code)) {
                hideDecisionForm();
                showMessage(getString(R.string.qr_login_expired), true);
            } else if ("SESSION_USED".equals(apiError.code)) {
                hideDecisionForm();
                showMessage(getString(R.string.qr_login_used), true);
            } else if ("SESSION_UNAVAILABLE".equals(apiError.code)) {
                hideDecisionForm();
                showMessage(getString(R.string.qr_login_unavailable), true);
            } else if ("NETWORK_ERROR".equals(apiError.code)) {
                showMessage(getString(R.string.qr_login_network_error), true);
            } else if (apiError.statusCode >= 500) {
                showMessage(getString(R.string.qr_login_server_error), true);
            } else {
                showMessage(getString(R.string.qr_login_unavailable), true);
            }
        } else {
            showMessage(getString(R.string.qr_login_server_error), true);
        }
    }

    private boolean isNetworkError(@Nullable Exception error) {
        return error instanceof FirebaseNetworkException
                || (error instanceof FirebaseAuthException
                && "ERROR_NETWORK_REQUEST_FAILED".equals(
                ((FirebaseAuthException) error).getErrorCode()));
    }

    private void showSessionState(@NonNull String status, @NonNull String reason) {
        if (binding == null) return;
        if ("expired".equals(status)) {
            hideDecisionForm();
            showMessage(getString(R.string.qr_login_expired), true);
        } else if ("used".equals(status)) {
            hideDecisionForm();
            showMessage(getString(R.string.qr_login_used), true);
        } else if ("already_approved".equals(status)
                || "approved".equals(status) || "claiming".equals(status)) {
            hideDecisionForm();
            showMessage(getString(R.string.qr_login_approved), false);
        } else if ("rejected".equals(status) && "wrong_code".equals(reason)) {
            hideDecisionForm();
            showMessage(getString(R.string.qr_login_wrong_code), true);
        } else if ("rejected".equals(status) && "too_many_wrong_codes".equals(reason)) {
            hideDecisionForm();
            showMessage(getString(R.string.qr_login_attempts_exhausted), true);
        } else if ("rejected".equals(status) && "admin_unavailable".equals(reason)) {
            hideDecisionForm();
            binding.qrScanButton.setEnabled(false);
            showMessage(getString(R.string.qr_login_not_active_admin), true);
        } else if ("rejected".equals(status)) {
            hideDecisionForm();
            showMessage(getString(R.string.qr_login_rejected), false);
        } else {
            hideDecisionForm();
            showMessage(getString(R.string.qr_login_unavailable), true);
        }
    }

    private void hideDecisionForm() {
        if (binding == null) return;
        binding.qrSessionDetails.setVisibility(View.GONE);
        binding.qrCodeInput.setError(null);
        if (binding.qrCodeInput.getEditText() != null) {
            binding.qrCodeInput.getEditText().setText("");
        }
        sessionId = null;
    }

    private void setBusy(boolean busy) {
        requestInProgress = busy;
        if (binding == null) return;
        binding.qrScanButton.setEnabled(!busy);
        binding.qrApproveButton.setEnabled(!busy);
        binding.qrRejectButton.setEnabled(!busy);
    }

    private void showMessage(@NonNull String message, boolean error) {
        if (binding == null) return;
        binding.qrSessionResult.setText(message);
        binding.qrSessionResult.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
        binding.qrSessionResult.setTextColor(requireContext().getColor(
                error ? R.color.error : R.color.primary_text));
    }

    @Override
    public void onDestroyView() {
        binding = null;
        sessionId = null;
        super.onDestroyView();
    }
}
