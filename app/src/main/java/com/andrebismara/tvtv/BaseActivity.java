package com.andrebismara.tvtv;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;

/** Applies the chosen language and prepares favorites / history storage. */
public class BaseActivity extends Activity {
    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Library.init(this);
        Session.loadSort(this);
    }
}
