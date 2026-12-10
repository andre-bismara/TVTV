package com.andrebismara.tvtv;

import android.content.Context;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import java.util.List;

/** List rows with compact text on TVs (more items per screen) and normal text on phones. */
public class ItemAdapter<T> extends ArrayAdapter<T> {
    private final float textSp;
    private final int minHeightPx;

    public ItemAdapter(Context context, List<T> items) {
        super(context, R.layout.list_item, items);
        boolean tv = Device.isTv(context);
        textSp = tv ? 15f : 18f;
        minHeightPx = Math.round((tv ? 34f : 46f) * context.getResources().getDisplayMetrics().density);
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View v = super.getView(position, convertView, parent);
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
            t.setMinHeight(minHeightPx);
            t.setMinimumHeight(minHeightPx);
        }
        return v;
    }
}
