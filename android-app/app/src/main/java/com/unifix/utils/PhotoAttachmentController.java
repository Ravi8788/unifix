package com.unifix.utils;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.exifinterface.media.ExifInterface;
import androidx.fragment.app.Fragment;

import com.unifix.R;
import com.unifix.databinding.ComponentPhotoAttachmentBinding;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PhotoAttachmentController {
    private static final String STATE_SELECTED_FILE = "photo_selected_file";
    private static final String STATE_CAMERA_FILE = "photo_camera_file";
    private static final String STATE_PROCESSING_URI = "photo_processing_uri";
    private static final String STATE_PROCESSING_FILE = "photo_processing_file";
    private static final int MAX_DIMENSION = 1024;
    private static final int TARGET_BYTES = 150 * 1024;
    private static final int MAX_BYTES = 200 * 1024;

    private final Fragment fragment;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ActivityResultLauncher<Uri> cameraLauncher;
    private final ActivityResultLauncher<PickVisualMediaRequest> galleryLauncher;
    private ComponentPhotoAttachmentBinding binding;
    private File selectedFile;
    private File cameraFile;
    private Uri processingUri;
    private File processingFile;
    private String base64;
    private String thumbnailBase64;
    private boolean processing;
    private Runnable onPhotoChanged = () -> { };

    public PhotoAttachmentController(@NonNull Fragment fragment) {
        this.fragment = fragment;
        cameraLauncher = fragment.registerForActivityResult(
                new ActivityResultContracts.TakePicture(),
                saved -> {
                    if (saved && cameraFile != null) {
                        onPhotoChanged.run();
                        process(Uri.fromFile(cameraFile));
                    } else {
                        delete(cameraFile);
                        cameraFile = null;
                        render();
                    }
                });
        galleryLauncher = fragment.registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(),
                uri -> {
                    if (uri != null) {
                        onPhotoChanged.run();
                        process(uri);
                    }
                });
    }

    public void restoreState(@Nullable Bundle state) {
        if (state == null) return;
        String selectedPath = state.getString(STATE_SELECTED_FILE);
        String cameraPath = state.getString(STATE_CAMERA_FILE);
        String processingUriValue = state.getString(STATE_PROCESSING_URI);
        String processingPath = state.getString(STATE_PROCESSING_FILE);
        selectedFile = selectedPath == null ? null : new File(selectedPath);
        cameraFile = cameraPath == null ? null : new File(cameraPath);
        processingUri = processingUriValue == null ? null : Uri.parse(processingUriValue);
        processingFile = processingPath == null ? null : new File(processingPath);
    }

    public void saveState(@NonNull Bundle state) {
        if (selectedFile != null && selectedFile.exists()) {
            state.putString(STATE_SELECTED_FILE, selectedFile.getAbsolutePath());
        }
        if (cameraFile != null) state.putString(STATE_CAMERA_FILE, cameraFile.getAbsolutePath());
        if (processingUri != null) {
            state.putString(STATE_PROCESSING_URI, processingUri.toString());
        }
        if (processingFile != null) {
            state.putString(STATE_PROCESSING_FILE, processingFile.getAbsolutePath());
        }
    }

    public void bind(@NonNull ComponentPhotoAttachmentBinding photoBinding) {
        binding = photoBinding;
        binding.takePhotoButton.setOnClickListener(ignored -> takePhoto());
        binding.choosePhotoButton.setOnClickListener(ignored -> choosePhoto());
        binding.retakePhotoButton.setOnClickListener(ignored -> takePhoto());
        binding.removePhotoButton.setOnClickListener(ignored -> clear());
        if (processingUri != null && processingFile != null) {
            process(processingUri, processingFile);
        } else if (selectedFile != null && selectedFile.exists()) {
            restoreSelectedFile();
        } else {
            render();
        }
    }

    public void unbind() {
        binding = null;
    }

    public void setOnPhotoChangedListener(@NonNull Runnable listener) {
        onPhotoChanged = listener;
    }

    public boolean hasPhoto() {
        return base64 != null && !processing;
    }

    public boolean isProcessing() {
        return processing;
    }

    @Nullable
    public String getBase64() {
        return hasPhoto() ? base64 : null;
    }

    @Nullable
    public String getThumbnailBase64() {
        return hasPhoto() ? thumbnailBase64 : null;
    }

    public void showRequiredError() {
        if (binding == null) return;
        binding.photoError.setText(processing
                ? R.string.photo_processing_wait
                : R.string.photo_required_error);
        binding.photoError.setVisibility(View.VISIBLE);
    }

    public void clearError() {
        if (binding == null) return;
        binding.photoError.setVisibility(View.GONE);
    }

    public void clear() {
        onPhotoChanged.run();
        delete(selectedFile);
        selectedFile = null;
        base64 = null;
        thumbnailBase64 = null;
        clearError();
        render();
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    private void takePhoto() {
        if (processing) return;
        try {
            File directory = new File(fragment.requireContext().getCacheDir(), "photos");
            if (!directory.exists() && !directory.mkdirs()) {
                showError(R.string.photo_unavailable_error);
                return;
            }
            cameraFile = File.createTempFile("capture_", ".jpg", directory);
            Uri output = FileProvider.getUriForFile(
                    fragment.requireContext(),
                    fragment.requireContext().getPackageName() + ".fileprovider",
                    cameraFile);
            cameraLauncher.launch(output);
        } catch (ActivityNotFoundException | IOException | IllegalArgumentException error) {
            delete(cameraFile);
            cameraFile = null;
            showError(R.string.photo_camera_error);
        }
    }

    private void choosePhoto() {
        if (processing) return;
        galleryLauncher.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build());
    }

    private void process(@NonNull Uri uri) {
        File output = newPhotoFile();
        if (output == null) return;
        process(uri, output);
    }

    private void process(@NonNull Uri uri, @NonNull File output) {
        if (binding == null) return;
        processing = true;
        processingUri = uri;
        processingFile = output;
        clearError();
        render();
        Context context = fragment.requireContext().getApplicationContext();
        executor.execute(() -> {
            try {
                CompressedPhoto compressed = compress(context, uri, output);
                String encoded = Base64.encodeToString(compressed.fullImage, Base64.NO_WRAP);
                String thumbnail = Base64.encodeToString(compressed.thumbnail, Base64.NO_WRAP);
                mainHandler.post(() -> {
                    if (processingFile != output) return;
                    File previous = selectedFile;
                    selectedFile = output;
                    base64 = encoded;
                    thumbnailBase64 = thumbnail;
                    processing = false;
                    processingUri = null;
                    processingFile = null;
                    if (previous != output) delete(previous);
                    delete(cameraFile);
                    cameraFile = null;
                    render();
                });
            } catch (IOException | IllegalArgumentException | OutOfMemoryError error) {
                delete(output);
                mainHandler.post(() -> {
                    if (processingFile != output) return;
                    processing = false;
                    processingUri = null;
                    processingFile = null;
                    showError(R.string.photo_processing_error);
                    render();
                });
            }
        });
    }

    private void restoreSelectedFile() {
        processing = true;
        render();
        File restoreFile = selectedFile;
        executor.execute(() -> {
            try {
                byte[] bytes = readFile(restoreFile);
                String encoded = Base64.encodeToString(bytes, Base64.NO_WRAP);
                Bitmap restoredBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (restoredBitmap == null) throw new IOException("Image could not be decoded.");
                byte[] thumbnailBytes;
                try {
                    thumbnailBytes = createThumbnail(restoredBitmap);
                } finally {
                    restoredBitmap.recycle();
                }
                String thumbnail = Base64.encodeToString(thumbnailBytes, Base64.NO_WRAP);
                mainHandler.post(() -> {
                    if (selectedFile != restoreFile) return;
                    base64 = encoded;
                    thumbnailBase64 = thumbnail;
                    processing = false;
                    render();
                });
            } catch (IOException error) {
                mainHandler.post(() -> {
                    if (selectedFile != restoreFile) return;
                    selectedFile = null;
                    base64 = null;
                    thumbnailBase64 = null;
                    processing = false;
                    showError(R.string.photo_processing_error);
                    render();
                });
            }
        });
    }

    @Nullable
    private File newPhotoFile() {
        try {
            File directory = new File(fragment.requireContext().getCacheDir(), "photos");
            if (!directory.exists() && !directory.mkdirs()) {
                showError(R.string.photo_unavailable_error);
                return null;
            }
            return File.createTempFile("compressed_", ".jpg", directory);
        } catch (IOException error) {
            showError(R.string.photo_unavailable_error);
            return null;
        }
    }

    private CompressedPhoto compress(Context context, Uri uri, File outputFile)
            throws IOException {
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

        Bitmap corrected = rotateFromExif(context, uri, bitmap);
        if (corrected != bitmap) bitmap.recycle();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int quality = 92;
        do {
            bytes.reset();
            corrected.compress(Bitmap.CompressFormat.JPEG, quality, bytes);
            if (bytes.size() <= TARGET_BYTES || quality <= 57) break;
            quality -= 5;
        } while (true);
        if (bytes.size() > MAX_BYTES) {
            corrected.recycle();
            throw new IOException("The compressed photo is too large.");
        }
        byte[] result = bytes.toByteArray();
        byte[] thumbnail;
        try {
            thumbnail = createThumbnail(corrected);
        } finally {
            corrected.recycle();
        }
        try (FileOutputStream stream = new FileOutputStream(outputFile, false)) {
            stream.write(result);
            stream.flush();
        }
        return new CompressedPhoto(result, thumbnail);
    }

    private byte[] createThumbnail(Bitmap source) throws IOException {
        Bitmap thumbnail = source;
        int maxDimension = Math.max(source.getWidth(), source.getHeight());
        if (maxDimension > 256) {
            float scale = 256f / maxDimension;
            thumbnail = Bitmap.createScaledBitmap(
                    source,
                    Math.max(1, Math.round(source.getWidth() * scale)),
                    Math.max(1, Math.round(source.getHeight() * scale)),
                    true);
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        for (int quality = 82; quality >= 47; quality -= 5) {
            bytes.reset();
            thumbnail.compress(Bitmap.CompressFormat.JPEG, quality, bytes);
            if (bytes.size() <= 15 * 1024) break;
        }
        if (thumbnail != source) thumbnail.recycle();
        if (bytes.size() > 20 * 1024) {
            throw new IOException("The photo preview could not be compressed.");
        }
        return bytes.toByteArray();
    }

    private Bitmap rotateFromExif(Context context, Uri uri, Bitmap source) throws IOException {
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

    private byte[] readFile(File file) throws IOException {
        try (java.io.FileInputStream input = new java.io.FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toByteArray();
        }
    }

    private void render() {
        if (binding == null) return;
        boolean hasPreview = selectedFile != null && selectedFile.exists();
        binding.photoSelection.setVisibility(hasPreview ? View.GONE : View.VISIBLE);
        binding.photoPreviewContainer.setVisibility(hasPreview ? View.VISIBLE : View.GONE);
        binding.photoProgress.setVisibility(processing ? View.VISIBLE : View.GONE);
        binding.photoProgress.setContentDescription(
                fragment.getString(R.string.photo_processing_description));
        if (hasPreview) binding.photoPreview.setImageURI(Uri.fromFile(selectedFile));
        binding.takePhotoButton.setEnabled(!processing);
        binding.choosePhotoButton.setEnabled(!processing);
        binding.retakePhotoButton.setEnabled(!processing);
        binding.removePhotoButton.setEnabled(!processing);
    }

    private void showError(int message) {
        if (binding == null) return;
        binding.photoError.setText(message);
        binding.photoError.setVisibility(View.VISIBLE);
    }

    private static void delete(@Nullable File file) {
        if (file != null && file.exists()) file.delete();
    }

    private static final class CompressedPhoto {
        private final byte[] fullImage;
        private final byte[] thumbnail;

        private CompressedPhoto(byte[] fullImage, byte[] thumbnail) {
            this.fullImage = fullImage;
            this.thumbnail = thumbnail;
        }
    }
}
