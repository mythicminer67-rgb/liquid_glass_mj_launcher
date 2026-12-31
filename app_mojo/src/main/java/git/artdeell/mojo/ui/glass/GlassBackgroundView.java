package git.artdeell.mojo.ui.glass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Full-screen ambient backdrop drawn behind the Liquid Glass interface.
 * The same blurred bitmap is sampled by {@link GlassDrawable} panels at their screen positions.
 * The bitmap reference is cached per size so onDraw() does not touch the synchronized
 * backdrop provider on every frame.
 */
public class GlassBackgroundView extends View {
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect mDst = new Rect();
    private Bitmap mBackdrop;
    private int mBackdropW;
    private int mBackdropH;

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
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        mBackdrop = null;
        mBackdropW = 0;
        mBackdropH = 0;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (mBackdrop == null || mBackdropW != w || mBackdropH != h) {
            // The backdrop itself is drawn sharp; glass surfaces sample its genuinely blurred
            // counterpart so the frosting is clearly visible against this atmospheric scene.
            mBackdrop = GlassBackdrop.getInstance(getContext()).getSharp(getContext(), w, h);
            mBackdropW = w;
            mBackdropH = h;
        }
        if (mBackdrop != null) {
            mDst.set(0, 0, w, h);
            canvas.drawBitmap(mBackdrop, null, mDst, mPaint);
        } else {
            canvas.drawColor(0xFF050507);
        }
    }
}
