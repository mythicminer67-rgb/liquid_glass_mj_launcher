package git.artdeell.mojo.ui.glass;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.content.Context;
import android.graphics.drawable.StateListDrawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Lightweight glass tint used for list rows and large scroll containers where sampling a
 * per-view blurred backdrop would be too expensive. It shares the Liquid Glass palette,
 * edge light, inner highlight and refraction gradient without the bitmap blur pass.
 */
public class GlassTintDrawable extends Drawable {
    private final float mCornerPx;
    private final int mColorTop;
    private final int mColorBottom;
    private final int mStrokeColor;
    private final boolean mElevated;

    private final Paint mFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mSheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mTopLightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final RectF mRect = new RectF();

    public GlassTintDrawable(Context context, float cornerDp, int colorTop, int colorBottom,
                             int strokeColor, boolean elevated) {
        float density = context.getResources().getDisplayMetrics().density;
        mCornerPx = cornerDp * density;
        mColorTop = colorTop;
        mColorBottom = colorBottom;
        mStrokeColor = strokeColor;
        mElevated = elevated;
        mStrokePaint.setStyle(Paint.Style.STROKE);
        mStrokePaint.setStrokeWidth(Math.max(1f, density));
        mTopLightPaint.setColor(0x38FFFFFF);
        mTopLightPaint.setStrokeWidth(Math.max(1f, 1.5f * density));
    }

    public static GlassTintDrawable createPanel(Context context) {
        return new GlassTintDrawable(context, 20f, 0xB81D3050, 0xA20E182C, 0x3CFFFFFF, true);
    }

    public static GlassTintDrawable createCard(Context context) {
        return new GlassTintDrawable(context, 16f, 0xB41C2D4A, 0xA0101B30, 0x33FFFFFF, true);
    }

    public static GlassTintDrawable createRow(Context context) {
        return new GlassTintDrawable(context, 14f, 0xA6172842, 0x98111D33, 0x2AFFFFFF, false);
    }

    public static GlassTintDrawable createBar(Context context) {
        return new GlassTintDrawable(context, 22f, 0xC21B2D4B, 0xAE0D1729, 0x38FFFFFF, true);
    }

    private void updateShaders(Rect bounds) {
        mFillPaint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{mColorTop, mColorBottom}, null, Shader.TileMode.CLAMP));
        mSheenPaint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{0x1EFFFFFF, 0x00FFFFFF, 0x04FFFFFF, 0x14B8A6FF},
                new float[]{0f, 0.36f, 0.74f, 1f}, Shader.TileMode.CLAMP));
        mStrokePaint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.left, bounds.bottom,
                new int[]{0x55FFFFFF, 0x2CFFFFFF, 0x1CFFFFFF},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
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
        int alpha = getAlpha();
        canvas.save();
        canvas.clipPath(mPath);
        mFillPaint.setAlpha(alpha);
        canvas.drawRect(bounds, mFillPaint);
        mSheenPaint.setAlpha(alpha);
        canvas.drawRect(bounds, mSheenPaint);
        mTopLightPaint.setAlpha((int) (0x38 * (alpha / 255f)));
        canvas.drawLine(bounds.left + mCornerPx * 0.6f, bounds.top + 1.5f,
                bounds.right - mCornerPx * 0.6f, bounds.top + 1.5f, mTopLightPaint);
        canvas.restore();
        mStrokePaint.setAlpha(alpha);
        canvas.drawPath(mPath, mStrokePaint);
    }

    @Override
    public void setAlpha(int alpha) {
        invalidateSelf();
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
        states.addState(new int[]{android.R.attr.state_pressed}, createPressedRow(context));
        states.addState(new int[]{android.R.attr.state_focused}, createPressedRow(context));
        states.addState(new int[]{}, createRow(context));
        states.setEnterFadeDuration(120);
        states.setExitFadeDuration(200);
        return states;
    }

    private static GlassTintDrawable createPressedRow(Context context) {
        return new GlassTintDrawable(context, 14f, 0xCE3B8ECB, 0xBA2E69A8, 0x60FFFFFF, false);
    }
}
