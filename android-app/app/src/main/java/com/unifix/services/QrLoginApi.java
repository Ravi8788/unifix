package com.unifix.services;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class QrLoginApi {
    private static final String FUNCTIONS_BASE_URL =
            "https://unifix1.netlify.app/.netlify/functions";
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private QrLoginApi() {
    }

    public interface Callback<T> {
        void onComplete(@Nullable T result, @Nullable Exception error);
    }

    public static final class ApiException extends Exception {
        public final String code;
        public final String reasonCode;
        public final int statusCode;

        private ApiException(
                @NonNull String reasonCode,
                int statusCode,
                @NonNull String message,
                @Nullable Throwable cause
        ) {
            super(message, cause);
            this.code = reasonCode;
            this.reasonCode = reasonCode;
            this.statusCode = statusCode;
        }
    }

    public static final class SessionInfo {
        public final String status;
        public final String reason;
        public final String reasonCode;
        public final String browser;
        public final long createdAt;
        public final long expiresAt;

        private SessionInfo(JSONObject response) {
            status = response.optString("status", "unavailable");
            reason = response.optString("reason", "");
            reasonCode = response.optString("reasonCode", "SERVER_ERROR");
            browser = response.optString("browser", "");
            createdAt = response.optLong("createdAt", 0);
            expiresAt = response.optLong("expiresAt", 0);
        }
    }

    public static final class DecisionResult {
        public final String status;
        public final String reason;
        public final String reasonCode;
        public final int attemptsRemaining;

        private DecisionResult(
                String status,
                String reason,
                String reasonCode,
                int attemptsRemaining
        ) {
            this.status = status;
            this.reason = reason;
            this.reasonCode = reasonCode;
            this.attemptsRemaining = attemptsRemaining;
        }
    }

    public static void loadSessionInfo(
            @NonNull String sessionId,
            @NonNull String idToken,
            @NonNull Callback<SessionInfo> callback
    ) {
        JSONObject body = new JSONObject();
        try {
            body.put("sessionId", sessionId);
        } catch (JSONException error) {
            callback.onComplete(null, error);
            return;
        }
        execute("qr-session-info", idToken, body, SessionInfo::new, callback);
    }

    public static void decide(
            @NonNull String sessionId,
            @NonNull String matchCode,
            boolean approve,
            @NonNull String idToken,
            @NonNull Callback<DecisionResult> callback
    ) {
        JSONObject body = new JSONObject();
        try {
            body.put("sessionId", sessionId);
            body.put("code", matchCode);
            body.put("decision", approve ? "approve" : "reject");
        } catch (JSONException error) {
            callback.onComplete(null, error);
            return;
        }
        execute("qr-session-decide", idToken, body, response -> new DecisionResult(
                response.getString("status"),
                response.optString("reason", ""),
                response.optString("reasonCode", "SERVER_ERROR"),
                response.optInt("attemptsRemaining", -1)), callback);
    }

    private interface ResponseParser<T> {
        T parse(JSONObject response) throws JSONException;
    }

    private static <T> void execute(
            @NonNull String endpoint,
            @NonNull String idToken,
            @NonNull JSONObject body,
            @NonNull ResponseParser<T> parser,
            @NonNull Callback<T> callback
    ) {
        EXECUTOR.execute(() -> {
            T result = null;
            Exception failure = null;
            try {
                URL url = new URL(FUNCTIONS_BASE_URL + "/" + endpoint);
                if (!"https".equalsIgnoreCase(url.getProtocol())) {
                    throw new IllegalStateException("QR sign-in requires an HTTPS endpoint.");
                }
                HttpURLConnection connection =
                        (HttpURLConnection) url.openConnection();
                try {
                    connection.setRequestMethod("POST");
                    connection.setConnectTimeout(10_000);
                    connection.setReadTimeout(10_000);
                    connection.setDoOutput(true);
                    connection.setRequestProperty("Content-Type", "application/json");
                    connection.setRequestProperty("Cache-Control", "no-store");
                    connection.setRequestProperty("Authorization", "Bearer " + idToken);
                    byte[] request = body.toString().getBytes(StandardCharsets.UTF_8);
                    try (OutputStream output = connection.getOutputStream()) {
                        output.write(request);
                    }
                    int status = connection.getResponseCode();
                    InputStream stream = status >= 200 && status < 300
                            ? connection.getInputStream() : connection.getErrorStream();
                    String responseText = readResponse(stream);
                    JSONObject response = new JSONObject(responseText);
                    if (status < 200 || status >= 300) {
                        String reasonCode = response.optString(
                                "reasonCode",
                                response.optString("code", "SERVER_ERROR"));
                        throw new ApiException(
                                reasonCode,
                                status,
                                response.optString(
                                        "error",
                                        "The browser sign-in request could not be completed."),
                                null);
                    }
                    if (!response.has("reasonCode")
                            || response.optString("reasonCode").isEmpty()) {
                        throw new ApiException(
                                "SERVER_ERROR",
                                status,
                                "The QR sign-in service returned an incomplete response.",
                                null);
                    }
                    result = parser.parse(response);
                } finally {
                    connection.disconnect();
                }
            } catch (ApiException error) {
                failure = error;
            } catch (IOException error) {
                failure = new ApiException(
                        "NETWORK_ERROR",
                        0,
                        "Could not reach the QR sign-in service.",
                        error);
            } catch (Exception error) {
                failure = new ApiException(
                        "SERVER_ERROR",
                        0,
                        "The QR sign-in service could not complete the request.",
                        error);
            }
            T completedResult = result;
            Exception completedFailure = failure;
            MAIN.post(() -> callback.onComplete(completedResult, completedFailure));
        });
    }

    private static String readResponse(@Nullable InputStream stream) throws Exception {
        if (stream == null) return "{}";
        StringBuilder response = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                response.append(line);
            }
        }
        return response.toString();
    }
}
