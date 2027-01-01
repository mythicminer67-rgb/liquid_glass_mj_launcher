package git.artdeell.mojo.ui.glass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.HardwareRenderer;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.RecordingCanvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.hardware.HardwareBuffer;
import android.media.Image;
import android.media.ImageReader;
import android.os.Build;
import android.util.DisplayMetrics;

import androidx.annotation.RequiresApi;

import java.util.Random;

/**
 * MJ Liquid Glass ambient backdrop.
 *
 * <p>A deep obsidian atmospheric canvas with luminous cyan, ice-blue, soft violet, and pearl
 * depth fields plus a subtle architectural micro-grid so translucent glass surfaces visibly blur,
 * refract, and bend the scene behind them.</p>
 *
 * <ul>
 *     <li><b>sharp</b> — drawn by {@link GlassBackgroundView} behind the interface;</li>
 *     <li><b>blurred</b> — blurred with {@link RenderEffect#createBlurEffect} on Android 12+
 *     (API 31+) via offscreen hardware rendering, with smooth Gaussian {@link BlurMaskFilter}
 *     fallback on older Android versions.</li>
 * </ul>
 */
public final class GlassBackdrop {
    private static GlassBackdrop sInstance;

    private Bitmap mSharp;
    private Bitmap mBlurred;
    private int mWidth;
    private int mHeight;

    private GlassBackdrop() {}

    public static synchronized GlassBackdrop getInstance(Context context) {
        if (sInstance == null) sInstance = new GlassBackdrop();
        return sInstance;
    }

    public synchronized Bitmap getBlurred(Context context, int width, int height) {
        ensure(context, width, height);
        return mBlurred;
    }

    public synchronized Bitmap getSharp(Context context, int width, int height) {
        ensure(context, width, height);
        return mSharp;
    }

    private void ensure(Context context, int width, int height) {
        if (width <= 0 || height <= 0) return;
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        float scale = Math.min(1f, 960f / Math.max(width, height));
        int targetW = Math.max(1, (int) (width * scale));
        int targetH = Math.max(1, (int) (height * scale));
        if (mBlurred != null && mWidth == targetW && mHeight == targetH) return;

        recycle();
        mWidth = targetW;
        mHeight = targetH;
        mSharp = renderSharp(targetW, targetH, metrics.density * scale);
        mBlurred = blur(mSharp, Math.max(18f, Math.min(targetW, targetH) * 0.045f));
    }

    private void recycle() {
        if (mSharp != null) { mSharp.recycle(); mSharp = null; }
        if (mBlurred != null) { mBlurred.recycle(); mBlurred = null; }
    }

    private static Bitmap renderSharp(int w, int h, float scaledDensity) {
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float maxDim = Math.max(w, h);

        // Deep obsidian base with a subtle midnight gradient for depth.
        paint.setShader(new LinearGradient(0, 0, w * 0.3f, h,
                new int[]{0xFF070A12, 0xFF05070D, 0xFF030408, 0xFF070914},
                new float[]{0f, 0.38f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        // Rich yet tasteful light fields (ice blue, cyan, soft violet, white) so refraction is alive.
        drawGlow(canvas, w * 0.14f, h * 0.10f, maxDim * 0.56f, 0x7838BDF8, 0x0038BDF8);
        drawGlow(canvas, w * 0.88f, h * 0.16f, maxDim * 0.52f, 0x627DD3FC, 0x007DD3FC);
        drawGlow(canvas, w * 0.78f, h * 0.54f, maxDim * 0.54f, 0x588B5CF6, 0x008B5CF6);
        drawGlow(canvas, w * 0.14f, h * 0.78f, maxDim * 0.52f, 0x4E22D3EE, 0x0022D3EE);
        drawGlow(canvas, w * 0.86f, h * 0.90f, maxDim * 0.48f, 0x4CA78BFA, 0x00A78BFA);
        drawGlow(canvas, w * 0.48f, h * 0.34f, maxDim * 0.30f, 0x2AE0F2FE, 0x00E0F2FE);
        drawGlow(canvas, w * 0.54f, h * 0.76f, maxDim * 0.26f, 0x3293C5FD, 0x0093C5FD);

        // Subtle architectural micro-grid (inspired by the reference video's refractive backdrop).
        drawMicroGrid(canvas, w, h, Math.max(18f, 28f * scaledDensity));

        // Diagonal prism light wash for dynamic refraction behind floating cards.
        paint.setShader(null);
        canvas.save();
        canvas.translate(w * 0.5f, h * 0.5f);
        canvas.rotate(-26f);
        paint.setShader(new LinearGradient(-w, -h * 0.30f, w, h * 0.30f,
                new int[]{0x00000000, 0x167DD3FC, 0x00000000, 0x16A78BFA, 0x00000000},
                new float[]{0f, 0.26f, 0.50f, 0.74f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(-w, -h, w, h, paint);

        paint.setShader(new LinearGradient(-w * 0.75f, -h * 0.04f, w * 0.75f, h * 0.04f,
                new int[]{0x00000000, 0x1EE0F2FE, 0x00000000},
                new float[]{0.15f, 0.5f, 0.85f}, Shader.TileMode.CLAMP));
        canvas.drawRect(-w, -h * 0.06f, w, h * 0.06f, paint);
        canvas.restore();

        // Gentle edge vignette so floating glass surfaces stay crisp.
        paint.setShader(new RadialGradient(w * 0.5f, h * 0.45f, maxDim * 0.84f,
                0x00000000, 0x9E020307, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        // Fine dither grain to eliminate 8-bit gradient banding.
        paint.setShader(null);
        Random random = new Random(20261231L);
        int grains = Math.min(3600, (w * h) / 140);
        paint.setColor(0x09FFFFFF);
        for (int i = 0; i < grains; i++) {
            canvas.drawPoint(random.nextInt(w), random.nextInt(h), paint);
        }
        return bitmap;
    }

    private static void drawMicroGrid(Canvas canvas, int w, int h, float step) {
        Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setColor(0x0DFFFFFF);
        linePaint.setStrokeWidth(Math.max(1f, step * 0.032f));

        Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotPaint.setColor(0x18A9E9FF);

        for (float x = step * 0.5f; x < w; x += step) {
            canvas.drawLine(x, 0, x, h, linePaint);
        }
        for (float y = step * 0.5f; y < h; y += step) {
            canvas.drawLine(0, y, w, y, linePaint);
        }
        float dotRadius = Math.max(0.8f, step * 0.045f);
        for (float x = step * 0.5f; x < w; x += step) {
            for (float y = step * 0.5f; y < h; y += step) {
                canvas.drawCircle(x, y, dotRadius, dotPaint);
            }
        }
    }

    private static void drawGlow(Canvas canvas, float cx, float cy, float radius, int center, int edge) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new RadialGradient(cx, cy, radius,
                new int[]{center, center & 0x66FFFFFF, edge},
                new float[]{0f, 0.44f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, canvas.getWidth(), canvas.getHeight(), paint);
    }

    public static Bitmap blur(Bitmap source, float radiusPx) {
        if (source == null || source.isRecycled()) return null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Bitmap gpuBlurred = blurWithRenderEffect(source, radiusPx);
            if (gpuBlurred != null) return gpuBlurred;
        }
        return blurWithMaskFilter(source);
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private static Bitmap blurWithRenderEffect(Bitmap source, float radiusPx) {
        int w = source.getWidth();
        int h = source.getHeight();
        // Downsample 2x for fast, silky-smooth wide Gaussian blur via RenderEffect.
        int bw = Math.max(1, w / 2);
        int bh = Math.max(1, h / 2);
        Bitmap scaled = Bitmap.createScaledBitmap(source, bw, bh, true);
        ImageReader reader = null;
        HardwareRenderer renderer = null;
        Image image = null;
        try {
            reader = ImageReader.newInstance(bw, bh, PixelFormat.RGBA_8888, 1,
                    HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE | HardwareBuffer.USAGE_GPU_COLOR_OUTPUT);
            renderer = new HardwareRenderer();
            renderer.setSurface(reader.getSurface());

            RenderNode node = new RenderNode("glass_backdrop_blur");
            node.setPosition(0, 0, bw, bh);
            float r = Math.max(4f, radiusPx * 0.5f);
            node.setRenderEffect(RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP));

            RecordingCanvas rc = node.beginRecording(bw, bh);
            rc.drawBitmap(scaled, 0, 0, null);
            node.endRecording();

            renderer.setContentRoot(node);
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw();

            image = reader.acquireNextImage();
            if (image == null) return null;
            HardwareBuffer hb = image.getHardwareBuffer();
            if (hb == null) return null;
            try {
                Bitmap hw = Bitmap.wrapHardwareBuffer(hb, null);
                if (hw == null) return null;
                Bitmap soft = hw.copy(Bitmap.Config.ARGB_8888, false);
                hw.recycle();
                if (soft == null) return null;
                Bitmap upscaled = Bitmap.createScaledBitmap(soft, w, h, true);
                soft.recycle();
                return upscaled;
            } finally {
                hb.close();
            }
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (image != null) image.close();
            if (renderer != null) renderer.destroy();
            if (reader != null) reader.close();
            scaled.recycle();
        }
    }

    private static Bitmap blurWithMaskFilter(Bitmap source) {
        int smallW = Math.max(1, source.getWidth() / 5);
        int smallH = Math.max(1, source.getHeight() / 5);
        Bitmap small = Bitmap.createScaledBitmap(source, smallW, smallH, true);
        Bitmap blurredSmall = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(blurredSmall);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setMaskFilter(new BlurMaskFilter(Math.max(4f, Math.min(smallW, smallH) * 0.055f),
                BlurMaskFilter.Blur.NORMAL));
        c.drawBitmap(small, 0, 0, p);

        Bitmap result = Bitmap.createScaledBitmap(blurredSmall, source.getWidth(), source.getHeight(), true);
        small.recycle();
        blurredSmall.recycle();
        return result;
    }
}
