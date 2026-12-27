package com.unifix.services;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.unifix.BuildConfig;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class QrLoginApi {
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private QrLoginApi() {
    }

    public interface Callback<T> {
        void onComplete(@Nullable T result, @Nullable Exception error);
    }

    public static final class SessionInfo {
        public final String browser;
        public final long createdAt;
        public final long expiresAt;

        private SessionInfo(String browser, long createdAt, long expiresAt) {
            this.browser = browser;
            this.createdAt = createdAt;
            this.expiresAt = expiresAt;
        }
    }

    public static final class DecisionResult {
        public final String status;
        public final String reason;

        private DecisionResult(String status, String reason) {
            this.status = status;
            this.reason = reason;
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
        execute("qr-session-info", idToken, body, response -> new SessionInfo(
                response.getString("browser"),
                response.getLong("createdAt"),
                response.getLong("expiresAt")), callback);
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
                response.optString("reason", "")), callback);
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
                String baseUrl = BuildConfig.QR_LOGIN_FUNCTIONS_BASE_URL.trim();
                if (baseUrl.isEmpty()) {
                    throw new IllegalStateException(
                            "Add qrLoginFunctionsBaseUrl to android-app/local.properties.");
                }
                String normalizedBase = baseUrl.endsWith("/")
                        ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
                URL url = new URL(normalizedBase + "/" + endpoint);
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
                        throw new IllegalStateException(response.optString(
                                "error", "The browser sign-in request could not be completed."));
                    }
                    result = parser.parse(response);
                } finally {
                    connection.disconnect();
                }
            } catch (Exception error) {
                failure = error;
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
