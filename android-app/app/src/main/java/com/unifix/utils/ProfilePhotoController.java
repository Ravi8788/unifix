package com.unifix.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.exifinterface.media.ExifInterface;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.unifix.R;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ProfilePhotoController {
    private static final int MAX_DIMENSION = 512;
    private static final int MAX_BYTES = 200 * 1024;

    public interface Listener {
        void onPhotoReady(@NonNull String base64);
        void onPhotoError(@NonNull String message);
    }

    private final Fragment fragment;
    private final Context applicationContext;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ActivityResultLauncher<PickVisualMediaRequest> picker;
    private ImageView image;
    private TextView initials;
    private MaterialButton chooseButton;
    private Listener listener;

    public ProfilePhotoController(@NonNull Fragment fragment) {
        this.fragment = fragment;
        applicationContext = fragment.requireContext().getApplicationContext();
        picker = fragment.registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(),
                uri -> {
                    if (uri != null) process(uri);
                });
    }

    public void bind(
            @NonNull ImageView imageView,
            @NonNull TextView initialsView,
            @NonNull MaterialButton button,
            @NonNull Listener photoListener
    ) {
        image = imageView;
        initials = initialsView;
        chooseButton = button;
        listener = photoListener;
        chooseButton.setOnClickListener(ignored -> choosePhoto());
    }

    public void setImageData(@Nullable String encoded) {
        if (image == null || initials == null) return;
        if (encoded == null || encoded.isEmpty()) {
            image.setImageDrawable(null);
            image.setVisibility(View.GONE);
            initials.setVisibility(View.VISIBLE);
            chooseButton.setText(R.string.profile_photo_add);
            return;
        }
        try {
            byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (bitmap == null) throw new IllegalArgumentException("Invalid profile image.");
            image.setImageBitmap(bitmap);
            image.setVisibility(View.VISIBLE);
            initials.setVisibility(View.GONE);
            chooseButton.setText(R.string.profile_photo_change);
        } catch (IllegalArgumentException error) {
            listener.onPhotoError(fragment.getString(R.string.profile_photo_load_error));
        }
    }

    public void unbind() {
        image = null;
        initials = null;
        chooseButton = null;
        listener = null;
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    private void choosePhoto() {
        if (chooseButton == null || !fragment.isAdded()) return;
        picker.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build());
    }

    private void process(@NonNull Uri uri) {
        if (chooseButton == null) return;
        chooseButton.setEnabled(false);
        executor.execute(() -> {
            try {
                byte[] compressed = compress(applicationContext, uri);
                String encoded = Base64.encodeToString(compressed, Base64.NO_WRAP);
                mainHandler.post(() -> {
                    if (image == null || listener == null) return;
                    Bitmap bitmap = BitmapFactory.decodeByteArray(compressed, 0, compressed.length);
                    if (bitmap == null) {
                        listener.onPhotoError(fragment.getString(R.string.profile_photo_load_error));
                    } else {
                        image.setImageBitmap(bitmap);
                        image.setVisibility(View.VISIBLE);
                        initials.setVisibility(View.GONE);
                        chooseButton.setText(R.string.profile_photo_change);
                        listener.onPhotoReady(encoded);
                    }
                    chooseButton.setEnabled(true);
                });
            } catch (IOException | IllegalArgumentException | OutOfMemoryError error) {
                mainHandler.post(() -> {
                    if (listener == null || chooseButton == null) return;
                    chooseButton.setEnabled(true);
                    listener.onPhotoError(fragment.getString(R.string.profile_photo_process_error));
                });
            }
        });
    }

    private static byte[] compress(Context context, Uri uri) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("Image source is unavailable.");
            BitmapFactory.decodeStream(input, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IOException("Image dimensions are invalid.");
        }
        int sampleSize = 1;
        while (Math.max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize)
                > MAX_DIMENSION) {
            sampleSize *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize;
        Bitmap bitmap;
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("Image source is unavailable.");
            bitmap = BitmapFactory.decodeStream(input, null, options);
        }
        if (bitmap == null) throw new IOException("Image could not be decoded.");

        Bitmap corrected;
        try {
            corrected = rotateFromExif(context, uri, bitmap);
        } catch (IOException | RuntimeException error) {
            bitmap.recycle();
            throw error;
        } catch (OutOfMemoryError error) {
            bitmap.recycle();
            throw error;
        }
        if (corrected != bitmap) bitmap.recycle();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            for (int quality = 90; quality >= 45; quality -= 5) {
                output.reset();
                corrected.compress(Bitmap.CompressFormat.JPEG, quality, output);
                if (output.size() <= MAX_BYTES) return output.toByteArray();
            }
            throw new IOException("The profile image is too large after compression.");
        } finally {
            corrected.recycle();
        }
    }

    private static Bitmap rotateFromExif(Context context, Uri uri, Bitmap source)
            throws IOException {
        int orientation;
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("Image source is unavailable.");
            orientation = new ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
        }
        Matrix matrix = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.postRotate(90);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.postRotate(180);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.postRotate(270);
                break;
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.postScale(1, -1);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.postRotate(90);
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.postRotate(270);
                matrix.postScale(-1, 1);
                break;
            default:
                return source;
        }
        return Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
    }
}
