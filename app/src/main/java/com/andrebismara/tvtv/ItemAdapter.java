package com.andrebismara.tvtv;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/** RecyclerView rows: compact text on TVs (more items per screen), normal text on phones. */
public class ItemAdapter<T> extends RecyclerView.Adapter<ItemAdapter.Holder> {
    private final List<T> items;
    private final float textSp;
    private final int minHeightPx;
    private TvList list;
    private boolean poster;
    private int marked = -1;

    /** Row shown as "selected" even when it has no focus (the chosen category). */
    public void setMarked(int position) {
        int old = marked;
        marked = position;
        if (old >= 0 && old < getItemCount()) notifyItemChanged(old);
        if (position >= 0 && position < getItemCount()) notifyItemChanged(position);
    }
    private int span = 4;

    public void setPoster(boolean p, int span) {
        this.poster = p;
        this.span = span;
    }

    @Override
    public int getItemViewType(int position) {
        return poster ? 1 : 0;
    }

    public ItemAdapter(Context context, List<T> items) {
        this.items = items;
        boolean tv = Device.isTv(context);
        textSp = tv ? 22f : 22f;
        minHeightPx = Math.round((tv ? 52f : 52f) * context.getResources().getDisplayMetrics().density);
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView text;
        final android.widget.ImageView image;
        Holder(View root, TextView t, android.widget.ImageView img) {
            super(root);
            text = t;
            image = img;
        }
    }

    void attach(TvList l) {
        list = l;
    }

    public T getItem(int i) {
        return items.get(i);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @Override
    public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
        Context c = parent.getContext();
        if (viewType == 1) return createPoster(c, parent);
        final TextView t = (TextView) LayoutInflater.from(c).inflate(R.layout.list_item, parent, false);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
        t.setMinHeight(minHeightPx);
        t.setMinimumHeight(minHeightPx);
        int foc = ThemeHelper.color(c, R.attr.selFocused), pre = ThemeHelper.color(c, R.attr.selPressed);
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(pre));
        d.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(foc));
        int bgc = ThemeHelper.color(c, android.R.attr.colorBackground) | 0xFF000000;
        int acc = ThemeHelper.color(c, android.R.attr.colorAccent) | 0xFF000000;
        int mix = 0xFF000000 | (((((bgc >> 16) & 255) + ((acc >> 16) & 255)) / 2) << 16)
                | (((((bgc >> 8) & 255) + ((acc >> 8) & 255)) / 2) << 8)
                | ((((bgc) & 255) + ((acc) & 255)) / 2);
        d.addState(new int[]{android.R.attr.state_activated}, new ColorDrawable(mix));
        d.addState(new int[]{}, new ColorDrawable(bgc));
        t.setBackground(d);
        t.setFocusable(true);
        t.setClickable(true);
        t.setLongClickable(true);
        final Holder h = new Holder(t, t, null);
        wire(t, h);
        return h;
    }

    private void wire(final View t, final Holder h) {
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int p = h.getBindingAdapterPosition();
                if (list != null && p >= 0) list.fireClick(v, p);
            }
        });
        t.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                int p = h.getBindingAdapterPosition();
                return list != null && p >= 0 && list.fireLongClick(v, p);
            }
        });
        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                int p = h.getBindingAdapterPosition();
                if (h.image == null) marquee(h.text, hasFocus);
                if (hasFocus && list != null && p >= 0) list.fireSelected(p);
            }
        });
    }

    /** A long title scrolls sideways while its row has focus, and goes back to "..." afterwards. */
    private static void marquee(TextView t, boolean on) {
        if (on) {
            t.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
            t.setMarqueeRepeatLimit(-1);
            t.setSelected(true);
        } else {
            t.setSelected(false);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }
    }

    private Holder createPoster(Context c, ViewGroup parent) {
        float d = c.getResources().getDisplayMetrics().density;
        int bg = ThemeHelper.color(c, android.R.attr.colorBackground) | 0xFF000000;
        int foc = ThemeHelper.color(c, R.attr.selFocused), pre = ThemeHelper.color(c, R.attr.selPressed);
        android.widget.LinearLayout root = new android.widget.LinearLayout(c);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        int w = parent.getWidth() > 0 ? parent.getWidth() / span : c.getResources().getDisplayMetrics().widthPixels / span;
        root.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int pad = Math.round(5 * d);
        root.setPadding(pad, pad, pad, pad);
        StateListDrawable sl = new StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(pre));
        sl.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(foc));
        sl.addState(new int[]{}, new ColorDrawable(bg));
        root.setBackground(sl);
        root.setFocusable(true);
        root.setClickable(true);
        root.setLongClickable(true);
        android.widget.ImageView img = new android.widget.ImageView(c);
        img.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        img.setBackgroundColor(ThemeHelper.color(c, android.R.attr.colorButtonNormal) | 0xFF000000);
        int imgW = Math.max(1, w - 2 * pad);
        root.addView(img, new android.widget.LinearLayout.LayoutParams(imgW, Math.round(imgW * 1.5f)));
        TextView t = new TextView(c);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        t.setTextColor(ThemeHelper.color(c, android.R.attr.textColorPrimary));
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setMinLines(2);
        t.setPadding(0, Math.round(3 * d), 0, 0);
        root.addView(t, new android.widget.LinearLayout.LayoutParams(imgW, ViewGroup.LayoutParams.WRAP_CONTENT));
        Holder h = new Holder(root, t, img);
        wire(root, h);
        return h;
    }

    @Override
    public void onBindViewHolder(Holder h, int position) {
        T item = items.get(position);
        if (h.image == null) marquee(h.text, false);
        h.text.setText(String.valueOf(item));
        if (h.image == null) h.itemView.setActivated(position == marked);
        if (h.image != null) {
            Posters.load(h.image, item instanceof Channel ? ((Channel) item).icon : null);
        }
    }
}
