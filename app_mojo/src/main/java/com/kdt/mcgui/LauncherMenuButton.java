package com.kdt.mcgui;

import android.content.Context;
import android.content.res.Resources;
import android.os.Build;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;

import git.artdeell.mojo.R;
import git.artdeell.mojo.ui.glass.GlassDrawable;
import git.artdeell.mojo.ui.glass.GlassHelper;

import fr.spse.extended_view.ExtendedButton;

public class LauncherMenuButton extends ExtendedButton {

    public LauncherMenuButton(@NonNull Context context) {
        super(context);
        setSettings();
    }

    public LauncherMenuButton(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setSettings();
    }

    private void setSettings() {
        Resources resources = getContext().getResources();

        int paddingH = resources.getDimensionPixelSize(R.dimen._14sdp);
        int iconGap = resources.getDimensionPixelSize(R.dimen._10sdp);
        setCompoundDrawablePadding(iconGap);
        setPaddingRelative(paddingH, 0, paddingH, 0);
        setGravity(Gravity.CENTER_VERTICAL);
        setSingleLine(true);
        setMaxLines(1);
        setEllipsize(TextUtils.TruncateAt.END);

        setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimensionPixelSize(R.dimen._12ssp));
        setTextColor(resources.getColor(R.color.primary_text));
        setAllCaps(false);
        setTypeface(ResourcesCompat.getFont(getContext(), R.font.noto_sans_bold));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            setLetterSpacing(0.015f);
            setStateListAnimator(null);
        }

        GlassDrawable glass = new GlassDrawable(getContext(), GlassDrawable.Variant.MENU_ITEM, 18f);
        GlassHelper.bindGlass(this, glass);

        int[] sizes = getExtendedViewData().getSizeCompounds();
        sizes[0] = resources.getDimensionPixelSize(R.dimen._22sdp);
        getExtendedViewData().setSizeCompounds(sizes);
        postProcessDrawables();
    }
}
