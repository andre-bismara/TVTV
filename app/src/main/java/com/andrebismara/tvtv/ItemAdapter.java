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

    public ItemAdapter(Context context, List<T> items) {
        this.items = items;
        boolean tv = Device.isTv(context);
        textSp = tv ? 22f : 22f;
        minHeightPx = Math.round((tv ? 52f : 52f) * context.getResources().getDisplayMetrics().density);
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView text;
        Holder(TextView t) {
            super(t);
            text = t;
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
        final TextView t = (TextView) LayoutInflater.from(c).inflate(R.layout.list_item, parent, false);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
        t.setMinHeight(minHeightPx);
        t.setMinimumHeight(minHeightPx);
        int foc = ThemeHelper.color(c, R.attr.selFocused), pre = ThemeHelper.color(c, R.attr.selPressed);
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(pre));
        d.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(foc));
        d.addState(new int[]{}, new ColorDrawable(ThemeHelper.color(c, android.R.attr.colorBackground) | 0xFF000000));
        t.setBackground(d);
        t.setFocusable(true);
        t.setClickable(true);
        t.setLongClickable(true);
        final Holder h = new Holder(t);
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
                if (hasFocus && list != null && p >= 0) list.fireSelected(p);
            }
        });
        return h;
    }

    @Override
    public void onBindViewHolder(Holder h, int position) {
        h.text.setText(String.valueOf(items.get(position)));
    }
}
