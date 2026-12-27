package ma.daret.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.ImageFormat;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.*;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.*;
import android.widget.FrameLayout;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** In-screen Camera2 preview with on-device ML Kit QR decoding. */
public final class QrScannerDialog {
    private final Activity activity;
    private final Consumer<String> result;
    private final Consumer<String> error;
    private final AtomicBoolean processing = new AtomicBoolean(false);
    private final BarcodeScanner scanner = BarcodeScanning.getClient(
            new BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build());
    private HandlerThread thread;
    private Handler handler;
    private AlertDialog dialog;
    private TextureView texture;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private ImageReader reader;
    private Surface previewSurface;
    private volatile boolean closed;
    private int sensorRotation;
    private boolean front;

    public QrScannerDialog(Activity activity, Consumer<String> result, Consumer<String> error) {
        this.activity = activity; this.result = result; this.error = error;
    }

    public void show() {
        thread = new HandlerThread("DARET-QR-camera");
        thread.start(); handler = new Handler(thread.getLooper());
        FrameLayout frame = new FrameLayout(activity);
        int height = Math.round(340 * activity.getResources().getDisplayMetrics().density);
        frame.setLayoutParams(new ViewGroup.LayoutParams(-1, height));
        frame.setMinimumHeight(height);
        texture = new TextureView(activity);
        frame.addView(texture, new FrameLayout.LayoutParams(-1, -1));
        frame.addView(new Finder(activity), new FrameLayout.LayoutParams(-1, -1));
        dialog = new AlertDialog.Builder(activity).setTitle("Scanner une invitation").setView(frame)
                .setNegativeButton("Annuler", null).create();
        dialog.setOnDismissListener(d -> close());
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) { open(s, w, h); }
            public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}
            public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
            public void onSurfaceTextureUpdated(SurfaceTexture s) {}
        });
        dialog.show();
    }

    @SuppressLint("MissingPermission")
    private void open(SurfaceTexture surface, int width, int height) {
        if (closed) return;
        try {
            CameraManager manager = (CameraManager)activity.getSystemService(Context.CAMERA_SERVICE);
            String id = null;
            for (String candidate : manager.getCameraIdList()) {
                CameraCharacteristics c = manager.getCameraCharacteristics(candidate);
                if (id == null) id = candidate;
                if (Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(c.get(CameraCharacteristics.LENS_FACING))) { id = candidate; break; }
            }
            if (id == null) { fail("Aucune caméra disponible."); return; }
            CameraCharacteristics chars = manager.getCameraCharacteristics(id);
            Integer orientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION);
            sensorRotation = orientation == null ? 90 : orientation;
            front = Integer.valueOf(CameraCharacteristics.LENS_FACING_FRONT).equals(chars.get(CameraCharacteristics.LENS_FACING));
            android.hardware.camera2.params.StreamConfigurationMap map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) { fail("Configuration de caméra indisponible."); return; }
            android.util.Size[] sizes = map.getOutputSizes(ImageFormat.YUV_420_888);
            android.util.Size[] previews = map.getOutputSizes(SurfaceTexture.class);
            if (sizes == null || previews == null) { fail("Format de caméra indisponible."); return; }
            android.util.Size size = Arrays.stream(sizes).filter(s -> s.getWidth() <= 1280 && s.getHeight() <= 1280)
                    .min((a,b) -> Integer.compare(score(a), score(b))).orElse(sizes[0]);
            android.util.Size preview = Arrays.stream(previews).filter(s -> s.getWidth() <= 1920 && s.getHeight() <= 1920)
                    .min((a,b) -> Integer.compare(Math.abs(a.getWidth()-size.getWidth()) + Math.abs(a.getHeight()-size.getHeight()),
                            Math.abs(b.getWidth()-size.getWidth()) + Math.abs(b.getHeight()-size.getHeight()))).orElse(previews[0]);
            surface.setDefaultBufferSize(preview.getWidth(), preview.getHeight());
            previewSurface = new Surface(surface);
            transform(width, height, preview.getWidth(), preview.getHeight());
            reader = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.YUV_420_888, 3);
            reader.setOnImageAvailableListener(r -> analyze(r), handler);
            manager.openCamera(id, new CameraDevice.StateCallback() {
                public void onOpened(CameraDevice device) {
                    if (closed) { device.close(); return; }
                    camera = device;
                    try {
                        CaptureRequest.Builder request = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                        request.addTarget(previewSurface); request.addTarget(reader.getSurface());
                        request.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                        device.createCaptureSession(Arrays.asList(previewSurface, reader.getSurface()), new CameraCaptureSession.StateCallback() {
                            public void onConfigured(CameraCaptureSession s) {
                                if (closed) { s.close(); return; }
                                session = s;
                                try { s.setRepeatingRequest(request.build(), null, handler); }
                                catch (CameraAccessException | IllegalStateException e) { fail("Impossible de démarrer la caméra."); }
                            }
                            public void onConfigureFailed(CameraCaptureSession s) { s.close(); fail("Configuration de caméra impossible."); }
                        }, handler);
                    } catch (CameraAccessException | IllegalStateException e) { fail("Caméra indisponible."); }
                }
                public void onDisconnected(CameraDevice device) { device.close(); fail("Caméra déconnectée."); }
                public void onError(CameraDevice device, int code) { device.close(); fail("Erreur de caméra (" + code + ")."); }
            }, handler);
        } catch (CameraAccessException | SecurityException | IllegalArgumentException e) { fail("Impossible d’accéder à la caméra."); }
    }

    private int score(android.util.Size size) {
        return Math.abs(size.getWidth()-640) + Math.abs(size.getHeight()-480);
    }
    private int rotation() {
        int rotation = activity.getWindowManager().getDefaultDisplay().getRotation();
        int degrees = rotation == Surface.ROTATION_90 ? 90 : rotation == Surface.ROTATION_180 ? 180 : rotation == Surface.ROTATION_270 ? 270 : 0;
        return front ? (sensorRotation + degrees) % 360 : (sensorRotation - degrees + 360) % 360;
    }
    private void transform(int w, int h, int bw, int bh) {
        if (w == 0 || h == 0) return;
        Matrix m = new Matrix();
        float cx = w / 2f, cy = h / 2f;
        int angle = rotation();
        boolean swap = angle == 90 || angle == 270;
        float scale = Math.max(w / (float)(swap ? bh : bw), h / (float)(swap ? bw : bh));
        m.postTranslate(-cx, -cy);
        m.postScale((swap ? bh : bw) * scale / w, (swap ? bw : bh) * scale / h);
        m.postRotate(angle);
        m.postTranslate(cx, cy);
        texture.setTransform(m);
    }
    private void analyze(ImageReader r) {
        Image image;
        try { image = r.acquireLatestImage(); } catch (IllegalStateException e) { return; }
        if (image == null) return;
        if (closed || !processing.compareAndSet(false, true)) { image.close(); return; }
        try {
            InputImage input = InputImage.fromMediaImage(image, rotation());
            scanner.process(input)
                .addOnSuccessListener(activity, codes -> {
                    if (closed) return;
                    for (Barcode barcode : codes) {
                        String raw = barcode.getRawValue();
                        if (raw == null) continue;
                        String code = raw.trim();
                        if (code.startsWith("daret://")) {
                            try { code = JoinGroupActivity.invitationCode(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(code))); }
                            catch (RuntimeException ignored) { continue; }
                        }
                        if (code != null && code.matches("[A-Z2-9]{8}")) {
                            closed = true;
                            String accepted = code;
                            activity.runOnUiThread(() -> { if (dialog != null) dialog.dismiss(); result.accept(accepted); });
                            break;
                        }
                    }
                })
                .addOnCompleteListener(task -> { image.close(); processing.set(false); });
        } catch (RuntimeException e) { image.close(); processing.set(false); }
    }
    private void fail(String message) {
        activity.runOnUiThread(() -> {
            if (closed) return;
            if (dialog != null) dialog.dismiss();
            error.accept(message);
        });
    }
    public void dismiss() { if (dialog != null) dialog.dismiss(); else close(); }
    private void close() {
        closed = true;
        if (session != null) { session.close(); session = null; }
        if (camera != null) { camera.close(); camera = null; }
        if (reader != null) { reader.close(); reader = null; }
        if (previewSurface != null) { previewSurface.release(); previewSurface = null; }
        scanner.close();
        if (thread != null) { thread.quitSafely(); thread = null; }
    }

    private static class Finder extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Finder(Context c) { super(c); paint.setColor(0xfff5c518); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(4); }
        @Override protected void onDraw(Canvas c) {
            float side = Math.min(getWidth(), getHeight()) * .62f, x = (getWidth()-side)/2, y = (getHeight()-side)/2, d = side*.2f;
            c.drawLine(x,y,x+d,y,paint); c.drawLine(x,y,x,y+d,paint);
            c.drawLine(x+side,y,x+side-d,y,paint); c.drawLine(x+side,y,x+side,y+d,paint);
            c.drawLine(x,y+side,x+d,y+side,paint); c.drawLine(x,y+side,x,y+side-d,paint);
            c.drawLine(x+side,y+side,x+side-d,y+side,paint); c.drawLine(x+side,y+side,x+side,y+side-d,paint);
        }
    }
}
