package com.andrebismara.tvtv;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/** Graphics diagnostic: a bare scrolling list, in variants, to find what makes the TV glitch. */
public class DiagActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        final int variant = getIntent().getIntExtra("variant", 1);
        if (variant == 4) getWindow().setFormat(PixelFormat.RGB_565);
        super.onCreate(b);
        RecyclerView rv = new RecyclerView(this);
        rv.setBackgroundColor(Color.BLACK);
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setItemAnimator(null);
        rv.setPadding(40, 40, 40, 40);
        if (variant == 2) rv.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        final boolean fancy = variant == 3;
        rv.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup p, int t) {
                TextView tv = new TextView(DiagActivity.this);
                tv.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 60));
                tv.setTextColor(Color.WHITE);
                tv.setTextSize(20);
                tv.setGravity(Gravity.CENTER_VERTICAL);
                tv.setFocusable(true);
                tv.setBackgroundColor(Color.BLACK);
                return new RecyclerView.ViewHolder(tv) {};
            }

            @Override
            public void onBindViewHolder(RecyclerView.ViewHolder h, int i) {
                TextView tv = (TextView) h.itemView;
                tv.setText(fancy ? "\u2605 \u23F0 (" + i + ") 14:45 \u2022 Canal de teste " + i + " HD"
                                 : "Linha de teste " + i + " - ABCDEFGHIJ abcdefghij");
            }

            @Override
            public int getItemCount() {
                return 400;
            }
        });
        setContentView(rv);
    }
}
