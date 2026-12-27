package ma.daret.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** Gold Zellige artwork concentrated around the edges of the screen. */
public class ZelligeView extends View {
    private final ZelligeTexture texture;
    private final RectF area = new RectF();
    private final float density;

    public ZelligeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        texture = new ZelligeTexture(getResources());
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        area.set(0, 0, w, h);
        // Both fades cover the entire view and share the same tile origin.
        texture.draw(canvas, area, density, w, h, w * .86f, 290 * density, 105);
        texture.draw(canvas, area, density, w, 0, w * .62f, 185 * density, 72);
    }
}
