package com.andrebismara.tvtv;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.AdapterView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/** RecyclerView with a small ListView-like API (click, long click, selection, D-pad focus). */
public class TvList extends RecyclerView {
    private AdapterView.OnItemClickListener click;
    private AdapterView.OnItemLongClickListener longClick;
    private AdapterView.OnItemSelectedListener selected;
    private int lastSelected = -1;

    public TvList(Context c) { this(c, null); }

    public TvList(Context c, AttributeSet a) {
        super(c, a);
        setLayoutManager(new LinearLayoutManager(c));
        setItemAnimator(null);
        setBackgroundColor(ThemeHelper.color(c, android.R.attr.colorBackground) | 0xFF000000);
        setVerticalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
    }

    @Override
    public void setAdapter(Adapter adapter) {
        super.setAdapter(adapter);
        if (adapter instanceof ItemAdapter) ((ItemAdapter<?>) adapter).attach(this);
    }

    /** span 1 = plain list, more = grid of posters. */
    public void setGridSpan(int span) {
        if (span <= 1) {
            setLayoutManager(new LinearLayoutManager(getContext()));
        } else {
            setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(getContext(), span));
        }
    }

    public void setOnItemClickListener(AdapterView.OnItemClickListener l) { click = l; }
    public void setOnItemLongClickListener(AdapterView.OnItemLongClickListener l) { longClick = l; }
    public void setOnItemSelectedListener(AdapterView.OnItemSelectedListener l) { selected = l; }

    void fireClick(View v, int p) {
        if (click != null) click.onItemClick(null, v, p, p);
    }

    boolean fireLongClick(View v, int p) {
        return longClick != null && longClick.onItemLongClick(null, v, p, p);
    }

    void fireSelected(int p) {
        lastSelected = p;
        if (selected != null) selected.onItemSelected(null, null, p, p);
    }

    /** Position of the row that has focus (or the last one that had it), -1 if none. */
    public int getSelectedItemPosition() {
        View f = getFocusedChild();
        if (f != null) {
            int p = getChildAdapterPosition(f);
            if (p >= 0) return p;
        }
        return lastSelected;
    }

    public void cancelPress() {
        View f = getFocusedChild();
        if (f != null) f.setPressed(false);
    }

    public void setSelection(final int position) {
        scrollToPosition(position);
        post(new Runnable() {
            @Override
            public void run() {
                ViewHolder h = findViewHolderForAdapterPosition(position);
                if (h != null) h.itemView.requestFocus();
            }
        });
    }
}
