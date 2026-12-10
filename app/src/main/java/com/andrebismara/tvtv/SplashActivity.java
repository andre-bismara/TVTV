package com.andrebismara.tvtv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

public class SplashActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable next = new Runnable() {
        @Override
        public void run() {
            startActivity(new Intent(SplashActivity.this, LoginActivity.class));
            finish();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
        View logo = findViewById(R.id.splashLogo);
        logo.setAlpha(0f);
        logo.animate().alpha(1f).setDuration(600).start();
    }

    @Override
    protected void onStart() {
        super.onStart();
        handler.postDelayed(next, 1800);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(next);
    }
}
