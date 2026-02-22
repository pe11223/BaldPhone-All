/*
 * Replacement for com.yqritc:recyclerview-flexibledivider library
 * Simple horizontal divider implementation for RecyclerView
 */

package com.yqritc.recyclerviewflexibledivider;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

public class HorizontalDividerItemDecoration extends RecyclerView.ItemDecoration {
    private Drawable divider;
    private int dividerHeight = 1;
    private boolean showAfterLastItem = true;
    private int marginStart = 0;
    private int marginEnd = 0;

    public HorizontalDividerItemDecoration(@NonNull Context context) {
        int[] attrs = new int[]{android.R.attr.listDivider};
        android.content.res.TypedArray ta = context.obtainStyledAttributes(attrs);
        divider = ta.getDrawable(0);
        ta.recycle();
    }

    public HorizontalDividerItemDecoration(@NonNull Context context, int resId) {
        divider = ContextCompat.getDrawable(context, resId);
    }

    @Override
    public void onDraw(@NonNull Canvas canvas, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        int left = parent.getPaddingLeft() + marginStart;
        int right = parent.getWidth() - parent.getPaddingRight() - marginEnd;

        int childCount = showAfterLastItem ? parent.getChildCount() : parent.getChildCount() - 1;

        for (int i = 0; i < childCount; i++) {
            View child = parent.getChildAt(i);
            RecyclerView.LayoutParams params = (RecyclerView.LayoutParams) child.getLayoutParams();

            int top = child.getBottom() + params.bottomMargin;
            int bottom = top + (divider != null ? divider.getIntrinsicHeight() : dividerHeight);

            if (divider != null) {
                divider.setBounds(left, top, right, bottom);
                divider.draw(canvas);
            }
        }
    }

    @Override
    public void getItemOffsets(@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        int position = parent.getChildAdapterPosition(view);
        int itemCount = state.getItemCount();

        if (showAfterLastItem || position < itemCount - 1) {
            outRect.set(0, 0, 0, divider != null ? divider.getIntrinsicHeight() : dividerHeight);
        } else {
            outRect.set(0, 0, 0, 0);
        }
    }

    public static class Builder {
        private final HorizontalDividerItemDecoration decoration;
        private final Context context;

        public Builder(@NonNull Context context) {
            this.context = context;
            decoration = new HorizontalDividerItemDecoration(context);
        }

        public Builder drawable(@NonNull Drawable drawable) {
            decoration.divider = drawable;
            return this;
        }

        public Builder drawable(int resId) {
            decoration.divider = ContextCompat.getDrawable(context, resId);
            return this;
        }

        public Builder size(int height) {
            decoration.dividerHeight = height;
            return this;
        }

        public Builder showAfterLastItem(boolean show) {
            decoration.showAfterLastItem = show;
            return this;
        }

        public Builder margin(int start, int end) {
            decoration.marginStart = start;
            decoration.marginEnd = end;
            return this;
        }

        public Builder marginResId(int startResId, int endResId) {
            // Simplified implementation
            return this;
        }

        public HorizontalDividerItemDecoration build() {
            return decoration;
        }
    }
}
