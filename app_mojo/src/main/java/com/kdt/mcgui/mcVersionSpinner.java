package com.kdt.mcgui;

import android.content.Context;
import android.content.res.Resources;
import android.os.Build;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ListView;
import android.widget.PopupWindow;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;
import androidx.fragment.app.FragmentActivity;

import git.artdeell.mojo.MojoApplication;
import git.artdeell.mojo.R;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.extra.ExtraConstants;
import git.artdeell.mojo.extra.ExtraCore;
import git.artdeell.mojo.extra.ExtraListener;
import git.artdeell.mojo.fragments.InstanceEditorFragment;
import git.artdeell.mojo.fragments.ProfileTypeSelectFragment;
import git.artdeell.mojo.instances.DisplayInstance;
import git.artdeell.mojo.instances.InstanceAdapter;
import git.artdeell.mojo.instances.InstanceAdapterExtra;
import git.artdeell.mojo.instances.Instances;
import git.artdeell.mojo.ui.glass.GlassHelper;

import java.io.IOException;

import fr.spse.extended_view.ExtendedTextView;

/**
 * Custom instance selector spinner with a floating Liquid Glass popup list.
 */
public class mcVersionSpinner extends ExtendedTextView {
    private static final int VERSION_SPINNER_PROFILE_CREATE = 0;

    public mcVersionSpinner(@NonNull Context context) {
        super(context);
        init();
    }

    public mcVersionSpinner(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public mcVersionSpinner(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private ListView mListView = null;
    private PopupWindow mPopupWindow = null;
    private int mSelectedIndex;

    private final InstanceAdapter mProfileAdapter = new InstanceAdapter(new InstanceAdapterExtra[]{
            new InstanceAdapterExtra(VERSION_SPINNER_PROFILE_CREATE,
                    R.string.create_instance,
                    ResourcesCompat.getDrawable(getResources(), R.drawable.ic_add, null)),
    });

    /** Set the selection AND saves it as a shared preference */
    public void setProfileSelection(int position) {
        setSelection(position);
        Instances.setSelectedInstance((DisplayInstance) mProfileAdapter.getItem(position));
    }

    public void setSelection(int position) {
        if (mListView != null) mListView.setSelection(position);
        mProfileAdapter.setView(this, position, false);
        mSelectedIndex = position;
        mProfileAdapter.applySelectionIndex(mSelectedIndex);
    }

    public void openProfileEditor(FragmentActivity fragmentActivity) {
        Object currentSelection = mProfileAdapter.getItem(mSelectedIndex);
        if (currentSelection instanceof InstanceAdapterExtra) {
            performExtraAction((InstanceAdapterExtra) currentSelection);
        } else {
            Tools.swapFragment(fragmentActivity, InstanceEditorFragment.class, InstanceEditorFragment.TAG, null);
        }
    }

    private void applyInstances(Instances instances) {
        mProfileAdapter.applyInstances(instances);
        setSelection(instances.selectedIndex);
    }

    /** Reload profiles from the file, forcing the spinner to consider the new data */
    public void reloadProfiles() {
        MojoApplication.sExecutorService.execute(() -> {
            try {
                final Instances instances = Instances.loadDisplay();
                Tools.runOnUiThread(() -> applyInstances(instances));
            } catch (final IOException e) {
                Tools.runOnUiThread(() -> Tools.showError(getContext(), e));
            }
        });
    }

    /** Initialize various behaviors */
    private void init() {
        Resources res = getContext().getResources();
        setTextSize(TypedValue.COMPLEX_UNIT_PX, res.getDimensionPixelSize(R.dimen._12ssp));
        setTextColor(res.getColor(R.color.primary_text));
        setGravity(Gravity.CENTER_VERTICAL);
        setSingleLine(true);
        setMaxLines(1);
        setEllipsize(TextUtils.TruncateAt.END);

        int startPadding = res.getDimensionPixelOffset(R.dimen._10sdp);
        int endPadding = res.getDimensionPixelOffset(R.dimen._8sdp);
        int drawableGap = res.getDimensionPixelOffset(R.dimen._8sdp);
        setPaddingRelative(startPadding, 0, endPadding, 0);
        setCompoundDrawablePadding(drawableGap);

        addOnAttachStateChangeListener(new ExtraAttachListener());
        setSelection(0);

        setOnClickListener(new OnClickListener() {
            final int offset = res.getDimensionPixelOffset(R.dimen._6sdp);

            @Override
            public void onClick(View v) {
                if (mPopupWindow == null) getPopupWindow();

                if (mPopupWindow.isShowing()) {
                    mPopupWindow.dismiss();
                    return;
                }
                int screenW = res.getDisplayMetrics().widthPixels;
                int margin = res.getDimensionPixelOffset(R.dimen._12sdp);
                int popupW = Math.max(getWidth(), screenW - margin * 2);
                mPopupWindow.setWidth(popupW);
                GlassHelper.applyToPopupWindow(mPopupWindow, getContext());

                int xOff = -(getLeft() + margin / 2);
                mPopupWindow.showAsDropDown(mcVersionSpinner.this, xOff, -offset);
                post(() -> mListView.setSelection(mSelectedIndex));
            }
        });
    }

    private void performExtraAction(InstanceAdapterExtra extra) {
        if (extra.id == VERSION_SPINNER_PROFILE_CREATE) {
            Tools.swapFragment((FragmentActivity) getContext(), ProfileTypeSelectFragment.class,
                    ProfileTypeSelectFragment.TAG, null);
        }
    }

    /** Create the listView and popup window for the interface, and set up the click behavior */
    private void getPopupWindow() {
        Resources res = getContext().getResources();
        mListView = (ListView) inflate(getContext(), R.layout.spinner_mc_version, null);
        mListView.setAdapter(mProfileAdapter);
        mListView.setOnItemClickListener((parent, view, position, id) -> {
            Object item = mProfileAdapter.getItem(position);
            if (item instanceof DisplayInstance) {
                mPopupWindow.dismiss();
                setProfileSelection(position);
            } else if (item instanceof InstanceAdapterExtra) {
                mPopupWindow.dismiss();
                performExtraAction((InstanceAdapterExtra) item);
            }
        });

        int screenW = res.getDisplayMetrics().widthPixels;
        int margin = res.getDimensionPixelOffset(R.dimen._12sdp);
        int popupW = Math.max(getWidth(), screenW - margin * 2);
        int popupH = res.getDimensionPixelOffset(R.dimen._196sdp);

        mPopupWindow = new PopupWindow(mListView, popupW, popupH);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            mPopupWindow.setElevation(12f * res.getDisplayMetrics().density);
        }
        mPopupWindow.setClippingEnabled(false);
        mPopupWindow.setOutsideTouchable(true);
        mPopupWindow.setFocusable(true);
        mPopupWindow.setTouchInterceptor((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_OUTSIDE) {
                mPopupWindow.dismiss();
                return true;
            }
            return false;
        });
    }

    class ExtraAttachListener implements OnAttachStateChangeListener, ExtraListener<Void> {
        @Override
        public void onViewAttachedToWindow(@NonNull View view) {
            reloadProfiles();
            ExtraCore.addExtraListener(ExtraConstants.REFRESH_VERSION_SPINNER, this);
        }

        @Override
        public void onViewDetachedFromWindow(@NonNull View view) {
            ExtraCore.removeExtraListenerFromValue(ExtraConstants.REFRESH_VERSION_SPINNER, this);
        }

        @Override
        public boolean onValueSet(String key, @NonNull Void value) {
            post(mcVersionSpinner.this::reloadProfiles);
            ExtraCore.consumeValue(key);
            return false;
        }
    }
}
