package ma.daret.app;

import android.content.res.Resources;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Rounded dark cards with a fine gold rim. */
public final class ZelligePanelDrawable extends Drawable {
    private final float density;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final Path clip = new Path();
    private final boolean featured;
    private int alpha = 255;

    public ZelligePanelDrawable(Resources resources, boolean featured) {
        density = resources.getDisplayMetrics().density;
        this.featured = featured;
    }

    @Override public void draw(Canvas canvas) {
        bounds.set(getBounds());
        if (bounds.isEmpty()) return;
        float radius = 20 * density;
        canvas.save();
        clip.reset();
        clip.addRoundRect(bounds, radius, radius, Path.Direction.CW);
        canvas.clipPath(clip);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                featured ? 0xff242017 : 0xff1c1c18, 0xff111310, Shader.TileMode.CLAMP));
        paint.setAlpha(alpha);
        canvas.drawRect(bounds, paint);
        paint.setShader(null);
        canvas.restore();
        bounds.inset(density / 2, density / 2);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(density);
        paint.setColor(featured ? 0xff80642c : 0xff514326);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(bounds, radius, radius, paint);
    }

    @Override public void setAlpha(int alpha) { this.alpha = alpha; invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
