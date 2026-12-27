package ma.daret.app;

import android.content.res.Resources;
import android.graphics.*;

/** Seamless tile artwork with a continuous elliptical fade. */
final class ZelligeTexture {
    private static Bitmap bitmap;
    private final BitmapShader tile;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix tileMatrix = new Matrix();
    private final Matrix fadeMatrix = new Matrix();

    ZelligeTexture(Resources resources) {
        synchronized (ZelligeTexture.class) {
            if (bitmap == null) bitmap = BitmapFactory.decodeResource(resources, R.drawable.zellige_tile);
        }
        tile = new BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
    }

    void draw(Canvas canvas, RectF area, float density, float cx, float cy, float radius, int opacity) {
        draw(canvas, area, density, cx, cy, radius, radius, opacity);
    }

    void draw(Canvas canvas, RectF area, float density, float cx, float cy,
              float radiusX, float radiusY, int opacity) {
        if (area.isEmpty() || radiusX <= 0 || radiusY <= 0 || opacity <= 0) return;
        // The original artwork repeats every 360 pixels in both directions.
        // One fixed origin keeps the pattern continuous across all fade regions.
        float scale = 90 * density / bitmap.getWidth();
        tileMatrix.setScale(scale, scale);
        tileMatrix.postTranslate(area.left, area.top);
        tile.setLocalMatrix(tileMatrix);
        RadialGradient fade = new RadialGradient(0, 0, 1,
                new int[] { Color.argb(opacity, 255, 255, 255),
                        Color.argb(opacity / 2, 255, 255, 255), Color.TRANSPARENT },
                new float[] { 0f, .55f, 1f }, Shader.TileMode.CLAMP);
        fadeMatrix.setScale(radiusX, radiusY);
        fadeMatrix.postTranslate(cx, cy);
        fade.setLocalMatrix(fadeMatrix);
        paint.setShader(new ComposeShader(tile, fade, PorterDuff.Mode.DST_IN));
        canvas.drawRect(area, paint);
        paint.setShader(null);
    }
}
