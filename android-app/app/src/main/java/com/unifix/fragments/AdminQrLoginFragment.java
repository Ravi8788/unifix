package com.unifix.fragments;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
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
            showMessage(getString(R.string.qr_login_request_failed), true);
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
            showMessage(getString(R.string.qr_login_request_failed), true);
            setBusy(false);
            return;
        }
        user.getIdToken(true).addOnCompleteListener(task -> {
            if (binding == null) return;
            if (!task.isSuccessful() || task.getResult() == null) {
                showMessage(getString(R.string.qr_login_request_failed), true);
                setBusy(false);
                return;
            }
            QrLoginApi.loadSessionInfo(
                    sessionId,
                    task.getResult().getToken(),
                    (session, error) -> {
                        if (binding == null) return;
                        if (error != null || session == null
                                || session.expiresAt <= System.currentTimeMillis()) {
                            showMessage(getString(R.string.qr_login_request_failed), true);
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
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(approve ? R.string.qr_login_approve : R.string.qr_login_reject,
                        (dialog, which) -> submitDecision(code, approve))
                .show();
    }

    private void submitDecision(String code, boolean approve) {
        if (binding == null || sessionId == null || !isActiveAdmin()) {
            showMessage(getString(R.string.qr_login_request_failed), true);
            return;
        }
        FirebaseUser user = FirebaseServices.auth().getCurrentUser();
        if (user == null) {
            showMessage(getString(R.string.qr_login_request_failed), true);
            return;
        }
        setBusy(true);
        user.getIdToken(true).addOnCompleteListener(tokenTask -> {
            if (binding == null) return;
            if (!tokenTask.isSuccessful() || tokenTask.getResult() == null) {
                showMessage(getString(R.string.qr_login_request_failed), true);
                setBusy(false);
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
                            showMessage(getString(R.string.qr_login_request_failed), true);
                        } else if ("rejected".equals(result.status)
                                && "wrong_code".equals(result.reason)) {
                            binding.qrSessionDetails.setVisibility(View.GONE);
                            showMessage(getString(R.string.qr_login_wrong_code), true);
                        } else if ("approved".equals(result.status)) {
                            binding.qrSessionDetails.setVisibility(View.GONE);
                            showMessage(getString(R.string.qr_login_approved), false);
                        } else if ("rejected".equals(result.status)) {
                            binding.qrSessionDetails.setVisibility(View.GONE);
                            showMessage(getString(R.string.qr_login_rejected), false);
                        } else {
                            showMessage(getString(R.string.qr_login_request_failed), true);
                        }
                    });
        });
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
