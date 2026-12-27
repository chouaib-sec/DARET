package ma.daret.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** A repeatable octagon-and-square zellige tile with an eight-point khatam. */
final class ZelligeTile {
    static final float SIZE = 64f;
    private static Bitmap bitmap;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    private ZelligeTile() {}
    private static synchronized Bitmap bitmap() {
        if (bitmap == null) {
            bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bitmap);
            c.scale(4, 4);
            new ZelligeTile().draw(c);
        }
        return bitmap;
    }
    static void stamp(Canvas canvas, float x, float y, float size, int opacity, Paint paint, RectF bounds) {
        if (opacity <= 0) return;
        bounds.set(x, y, x + size, y + size);
        paint.setAlpha(Math.min(255, opacity));
        canvas.drawBitmap(bitmap(), null, bounds, paint);
    }
    private void polygon(Canvas c, float cx, float cy, float radius, int sides, double offset) {
        path.reset();
        for (int i = 0; i < sides; i++) {
            double a = offset + i * Math.PI * 2 / sides;
            float x = cx + radius * (float)Math.cos(a), y = cy + radius * (float)Math.sin(a);
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        path.close(); c.drawPath(path, ink);
    }
    private void star(Canvas c, float cx, float cy, float outer, float inner) {
        path.reset();
        for (int i = 0; i < 16; i++) {
            double a = -Math.PI / 2 + i * Math.PI / 8;
            float r = (i & 1) == 0 ? outer : inner;
            float x = cx + r * (float)Math.cos(a), y = cy + r * (float)Math.sin(a);
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        path.close(); c.drawPath(path, ink);
    }
    private void draw(Canvas c) {
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeJoin(Paint.Join.ROUND);
        ink.setStrokeWidth(1.15f);
        ink.setColor(0xffc5a354);
        float oct = (float)(32 / Math.cos(Math.PI / 8));
        polygon(c, 32, 32, oct, 8, Math.PI / 8);
        ink.setStrokeWidth(.65f); ink.setColor(0xffa68a49);
        polygon(c, 32, 32, oct * .93f, 8, Math.PI / 8);
        // The central khatam and its eight interwoven kite facets.
        ink.setColor(0xffd8b65d); ink.setStrokeWidth(1.35f);
        star(c, 32, 32, 26, 17.5f);
        ink.setColor(0xffb99749); ink.setStrokeWidth(.7f);
        star(c, 32, 32, 17, 8.7f);
        polygon(c, 32, 32, 5.5f, 8, Math.PI / 8);
        for (int i = 0; i < 8; i++) {
            double a = -Math.PI / 2 + i * Math.PI / 4;
            double mid = a + Math.PI / 8;
            path.reset();
            path.moveTo(32 + 26 * (float)Math.cos(a), 32 + 26 * (float)Math.sin(a));
            path.lineTo(32 + 17 * (float)Math.cos(mid), 32 + 17 * (float)Math.sin(mid));
            path.lineTo(32 + 8.7f * (float)Math.cos(a), 32 + 8.7f * (float)Math.sin(a));
            c.drawPath(path, ink);
            path.reset();
            path.moveTo(32 + 17.5f * (float)Math.cos(mid), 32 + 17.5f * (float)Math.sin(mid));
            path.lineTo(32 + oct * (float)Math.cos(mid), 32 + oct * (float)Math.sin(mid));
            c.drawPath(path, ink);
        }
        // Small square tiles occupy the gaps where four octagons meet.
        for (int x = 0; x <= 64; x += 64) for (int y = 0; y <= 64; y += 64) {
            ink.setColor(0xffc5a354); ink.setStrokeWidth(.8f);
            polygon(c, x, y, 12.8f, 4, 0);
            ink.setColor(0xffa68a49); ink.setStrokeWidth(.65f);
            polygon(c, x, y, 6.2f, 4, 0);
        }
    }
}
