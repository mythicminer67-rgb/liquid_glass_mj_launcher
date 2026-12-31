package com.kdt.mcgui;

import android.content.*;
import android.graphics.*;
import android.os.Build;
import android.util.*;
import android.view.Gravity;

import androidx.core.content.res.ResourcesCompat;

import git.artdeell.mojo.R;
import git.artdeell.mojo.ui.glass.GlassDrawable;
import git.artdeell.mojo.ui.glass.GlassHelper;

public class MineButton extends androidx.appcompat.widget.AppCompatButton {

	private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";

	public MineButton(Context ctx) {
		this(ctx, null);
	}

	public MineButton(Context ctx, AttributeSet attrs) {
		super(ctx, attrs);
		init(attrs);
	}

	public void init(AttributeSet attrs) {
		// MJ Liquid Glass: glossy translucent pill; primary variant for the Play button.
		boolean primary = isPrimaryTag(attrs);
		setTypeface(ResourcesCompat.getFont(getContext(), R.font.noto_sans_bold));
		GlassDrawable.Variant variant = primary
				? GlassDrawable.Variant.PRIMARY
				: GlassDrawable.Variant.BUTTON;
		GlassDrawable glass = new GlassDrawable(getContext(), variant, primary ? 30f : 24f);
		GlassHelper.bindGlass(this, glass);
		setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimensionPixelSize(R.dimen._13ssp));
		setTextColor(getResources().getColor(primary ? R.color.primary_text : R.color.primary_text));
		setGravity(Gravity.CENTER);
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
			setLetterSpacing(primary ? 0.09f : 0.035f);
			setStateListAnimator(null);
		}
		if (primary) {
			setShadowLayer(14f, 0f, 3f, 0x80C8F2FF);
		}
	}

	private boolean isPrimaryTag(AttributeSet attrs) {
		Object tag = getTag();
		if (tag instanceof String) {
			if (((String) tag).startsWith("mjglass:primary")) return true;
			if (((String) tag).startsWith("mjglass:")) return false;
		}
		if (attrs != null) {
			int resId = attrs.getAttributeResourceValue(ANDROID_NS, "tag", 0);
			String raw = resId != 0 ? getContext().getString(resId)
					: attrs.getAttributeValue(ANDROID_NS, "tag");
			if (raw != null) return raw.startsWith("mjglass:primary");
		}
		return false;
	}
}
