package git.artdeell.mojo.ui.glass;

import android.content.Context;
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
import android.graphics.drawable.StateListDrawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Lightweight neutral glass tint used as a fallback where sampling the per-view blurred
 * backdrop is not possible (e.g. dialogs floating in their own window). It shares the Liquid
 * Glass palette: smoky translucent body, top gloss, diagonal sheen and reflective rim.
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
        mStrokePaint.setStrokeWidth(Math.max(1f, 1.1f * density));
        mTopLightPaint.setColor(0x8CFFFFFF);
        mTopLightPaint.setStrokeWidth(Math.max(1f, 1.5f * density));
    }

    public static GlassTintDrawable createPanel(Context context) {
        return new GlassTintDrawable(context, 24f, 0x66171A21, 0x470B0C10, 0x80FFFFFF, true);
    }

    public static GlassTintDrawable createCard(Context context) {
        return new GlassTintDrawable(context, 22f, 0x5E16191F, 0x420B0C10, 0x54FFFFFF, true);
    }

    public static GlassTintDrawable createRow(Context context) {
        return new GlassTintDrawable(context, 18f, 0x3D171A21, 0x2B0E1015, 0x38FFFFFF, false);
    }

    public static GlassTintDrawable createBar(Context context) {
        return new GlassTintDrawable(context, 22f, 0x66171A21, 0x470B0C10, 0x80FFFFFF, true);
    }

    private void updateShaders(Rect bounds) {
        mFillPaint.setShader(new LinearGradient(bounds.left, bounds.top,
                bounds.left + bounds.width() * 0.38f, bounds.bottom,
                new int[]{mColorTop, mColorBottom}, null, Shader.TileMode.CLAMP));
        mSheenPaint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{0x33FFFFFF, 0x0AFFFFFF, 0x00FFFFFF, 0x14E4D6FF},
                new float[]{0f, 0.3f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        mStrokePaint.setShader(new LinearGradient(0, bounds.top, 0, bounds.bottom,
                new int[]{mStrokeColor, mStrokeColor & 0x40FFFFFF, mStrokeColor & 0x24FFFFFF},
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
        mTopLightPaint.setAlpha((int) (0x8C * (alpha / 255f)));
        float inset = Math.min(mCornerPx * 0.6f + 4f, bounds.width() * 0.25f);
        canvas.drawLine(bounds.left + inset, bounds.top + 1.5f,
                bounds.right - inset, bounds.top + 1.5f, mTopLightPaint);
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
        states.setExitFadeDuration(220);
        return states;
    }

    private static GlassTintDrawable createPressedRow(Context context) {
        return new GlassTintDrawable(context, 18f, 0x5E8FDFFF, 0x473B85C4, 0x99FFFFFF, false);
    }
}
