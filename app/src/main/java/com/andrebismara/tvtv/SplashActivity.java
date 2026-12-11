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
    private boolean blocked = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
        final java.io.File crash = new java.io.File(getFilesDir(), "crash.txt");
        if (crash.exists()) {
            String txt = "";
            try {
                java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(crash));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = r.readLine()) != null) sb.append(line).append('\n');
                r.close();
                txt = sb.toString();
            } catch (Exception ignored) {
                // ignore
            }
            crash.delete();
            blocked = true;
            android.widget.TextView tv = new android.widget.TextView(this);
            tv.setText(txt);
            tv.setTextSize(11);
            tv.setPadding(30, 20, 30, 20);
            android.widget.ScrollView sv = new android.widget.ScrollView(this);
            sv.addView(tv);
            new android.app.AlertDialog.Builder(this).setTitle("Erro anterior").setView(sv)
                    .setPositiveButton("OK", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int w) {
                            blocked = false;
                            proceed();
                        }
                    }).setCancelable(false).show();
        }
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
        if (finished || blocked || !minTimePassed || (!ready && !failed)) return;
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
