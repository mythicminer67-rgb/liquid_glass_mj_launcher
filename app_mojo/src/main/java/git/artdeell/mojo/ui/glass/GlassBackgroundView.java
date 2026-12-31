package git.artdeell.mojo.ui.glass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Full-screen ambient backdrop drawn behind the Liquid Glass interface.
 * The same blurred bitmap is sampled by {@link GlassDrawable} panels at their screen positions.
 */
public class GlassBackgroundView extends View {
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    public GlassBackgroundView(Context context) {
        super(context);
        init();
    }

    public GlassBackgroundView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public GlassBackgroundView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setWillNotDraw(false);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        Bitmap backdrop = GlassBackdrop.getInstance(getContext()).getBlurred(getContext(), w, h);
        if (backdrop != null) {
            canvas.drawBitmap(backdrop, null, new android.graphics.Rect(0, 0, w, h), mPaint);
        } else {
            canvas.drawColor(0xFF070C18);
        }
    }
}
