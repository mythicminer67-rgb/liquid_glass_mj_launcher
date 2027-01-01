package git.artdeell.mojo.ui.glass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Lightweight neutral-crystal glass drawable used for fallback rows, list selections, and
 * surfaces outside the main backdrop coordinate space. Matches the true Liquid Glass palette:
 * high-clarity translucent tint, delicate iridescent refraction, and thin reflective rim.
 */
public class GlassTintDrawable extends Drawable {
    private final float mCornerPx;
    private final int mColorTop;
    private final int mColorBottom;
    private final int mStrokeColor;

    private final Paint mFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mSheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mTopLightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final RectF mRect = new RectF();
    private int mAlpha = 255;

    public GlassTintDrawable(Context context, float cornerDp, int colorTop, int colorBottom,
                             int strokeColor, boolean elevated) {
        float density = context.getResources().getDisplayMetrics().density;
        mCornerPx = cornerDp * density;
        mColorTop = colorTop;
        mColorBottom = colorBottom;
        mStrokeColor = strokeColor;
        mStrokePaint.setStyle(Paint.Style.STROKE);
        mStrokePaint.setStrokeWidth(Math.max(1f, 0.85f * density));
        mTopLightPaint.setColor(0x38FFFFFF);
        mTopLightPaint.setStrokeWidth(Math.max(0.8f, 0.7f * density));
    }

    public static GlassTintDrawable createPanel(Context context) {
        return new GlassTintDrawable(context, 22f, 0x30101624, 0x200B0F1A, 0x52FFFFFF, true);
    }

    public static GlassTintDrawable createCard(Context context) {
        return new GlassTintDrawable(context, 20f, 0x26101624, 0x1A0B0F1A, 0x45FFFFFF, true);
    }

    public static GlassTintDrawable createRow(Context context) {
        return new GlassTintDrawable(context, 16f, 0x1E121826, 0x140C101B, 0x38FFFFFF, false);
    }

    public static GlassTintDrawable createSelectedRow(Context context) {
        return new GlassTintDrawable(context, 16f, 0x3D38BDF8, 0x2E6366F1, 0x6E7DD3FC, false);
    }

    public static GlassTintDrawable createBar(Context context) {
        return new GlassTintDrawable(context, 20f, 0x2E101624, 0x200B0F1A, 0x4DFFFFFF, true);
    }

    public static GlassTintDrawable createDialogFallback(Context context) {
        return new GlassTintDrawable(context, 24f, 0xD90E1422, 0xD40A0E18, 0x52FFFFFF, true);
    }

    private void updateShaders(Rect bounds) {
        mFillPaint.setShader(new LinearGradient(bounds.left, bounds.top,
                bounds.left + bounds.width() * 0.4f, bounds.bottom,
                new int[]{mColorTop, mColorBottom}, null, Shader.TileMode.CLAMP));
        mSheenPaint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{0x167DD3FC, 0x06FFFFFF, 0x00FFFFFF, 0x12A78BFA},
                new float[]{0f, 0.28f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        mStrokePaint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{mStrokeColor, 0x287DD3FC, 0x14FFFFFF, 0x28A78BFA},
                new float[]{0f, 0.30f, 0.64f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onBoundsChange(@NonNull Rect bounds) {
        mRect.set(bounds);
        mPath.reset();
        mPath.addRoundRect(mRect, mCornerPx, mCornerPx, Path.Direction.CW);
        updateShaders(bounds);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) return;
        int alpha = mAlpha;
        canvas.save();
        canvas.clipPath(mPath);
        mFillPaint.setAlpha(alpha);
        canvas.drawRect(bounds, mFillPaint);
        mSheenPaint.setAlpha(alpha);
        canvas.drawRect(bounds, mSheenPaint);
        mTopLightPaint.setAlpha((int) (0x38 * (alpha / 255f)));
        float inset = Math.min(mCornerPx * 0.6f + 4f, bounds.width() * 0.25f);
        canvas.drawLine(bounds.left + inset, bounds.top + 1.1f,
                bounds.right - inset, bounds.top + 1.1f, mTopLightPaint);
        canvas.restore();
        mStrokePaint.setAlpha(alpha);
        canvas.drawPath(mPath, mStrokePaint);
    }

    @Override
    public void getOutline(@NonNull Outline outline) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) {
            outline.setEmpty();
            return;
        }
        outline.setRoundRect(bounds, mCornerPx);
    }

    @Override
    public void setAlpha(int alpha) {
        if (mAlpha != alpha) {
            mAlpha = alpha;
            invalidateSelf();
        }
    }

    @Override
    public int getAlpha() {
        return mAlpha;
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        mFillPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    /** Builds a fading, press-responsive background for clickable rows. */
    public static StateListDrawable createInteractiveRow(Context context) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, createSelectedRow(context));
        states.addState(new int[]{android.R.attr.state_focused}, createSelectedRow(context));
        states.addState(new int[]{}, createRow(context));
        states.setEnterFadeDuration(110);
        states.setExitFadeDuration(200);
        return states;
    }
}
