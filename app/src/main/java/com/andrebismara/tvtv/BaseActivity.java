package com.andrebismara.tvtv;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

/** Applies the chosen language and color scheme and prepares favorites / history storage. */
public class BaseActivity extends Activity {
    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.apply(this);
        super.onCreate(savedInstanceState);
        Library.init(this);
        Session.loadSort(this);
    }

    @Override
    public void setContentView(int layoutResID) {
        super.setContentView(layoutResID);
        ThemeHelper.styleTree(this, getWindow().getDecorView());
        if (!(this instanceof PlayerActivity)) {
            ThemeHelper.paintOpaque(this, findViewById(android.R.id.content));
        }
    }

    /** Rebuilds the screens after a language or theme change. */
    protected void restartUi() {
        Intent i = new Intent(this, Session.signedIn() ? MainActivity.class : LoginActivity.class);
        i.putExtra("noauto", true);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
        finish();
    }
}
