package git.artdeell.mojo.ui.glass;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;

/**
 * Optional real-time lens refraction pass for Liquid Glass surfaces.
 * Implementations are API-gated; when no implementation is available {@link GlassDrawable}
 * falls back to direct blurred-backdrop sampling.
 */
interface GlassLensEffect {
    boolean draw(Canvas canvas, Rect bounds, Bitmap backdrop,
                 int screenX, int screenY, int screenWidth, int screenHeight,
                 float radiusPx, float alpha,
                 float refractionHeight, float refractionAmount,
                 boolean chromaticAberration, boolean depthEffect, float saturation);
}
