package com.kdt.mcgui;

import android.content.Context;
import android.os.Build;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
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
		boolean primary = isPrimaryTag(attrs);
		setTypeface(ResourcesCompat.getFont(getContext(), R.font.noto_sans_bold));
		GlassDrawable.Variant variant = primary
				? GlassDrawable.Variant.PRIMARY
				: GlassDrawable.Variant.BUTTON;
		GlassDrawable glass = new GlassDrawable(getContext(), variant, primary ? 22f : 20f);
		GlassHelper.bindGlass(this, glass);
		setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimensionPixelSize(
				primary ? R.dimen._13ssp : R.dimen._12ssp));
		setTextColor(getResources().getColor(R.color.primary_text));
		setGravity(Gravity.CENTER);
		setAllCaps(false);
		setSingleLine(true);
		setMaxLines(1);
		setEllipsize(TextUtils.TruncateAt.END);
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
			setLetterSpacing(primary ? 0.04f : 0.02f);
			setStateListAnimator(null);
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
