package com.andrebismara.tvtv;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

/**
 * Shows the logo while the saved login is used and the lists are loaded (from the cache when
 * possible). The login screen only appears when there is no saved login or the login fails.
 */
public class SplashActivity extends BaseActivity {
    private static final long MIN_SHOW_MS = 1500;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean minTimePassed = false;
    private boolean finished = false;
    private boolean ready = false;
    private boolean failed = false;
    private String failMessage = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
        View logo = findViewById(R.id.splashLogo);
        logo.setAlpha(0f);
        logo.animate().alpha(1f).setDuration(600).start();

        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                minTimePassed = true;
                proceed();
            }
        }, MIN_SHOW_MS);

        Loader.start(this, new Loader.Callback() {
            @Override
            public void onReady() {
                ready = true;
                proceed();
            }

            @Override
            public void onFail(String message) {
                failed = true;
                failMessage = message;
                proceed();
            }
        });
    }

    private void proceed() {
        if (finished || !minTimePassed || (!ready && !failed)) return;
        finished = true;
        if (ready) {
            startActivity(new Intent(this, MainActivity.class));
        } else {
            Intent i = new Intent(this, LoginActivity.class);
            i.putExtra("error", failMessage);
            startActivity(i);
        }
        finish();
    }
}
