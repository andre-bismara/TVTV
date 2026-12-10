package com.andrebismara.tvtv;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import java.util.List;

public class LoginActivity extends BaseActivity {
    private SharedPreferences prefs;
    private boolean m3uMode;
    private Button modeButton;
    private Button loginButton;
    private EditText serverField;
    private EditText userField;
    private EditText passField;
    private TextView statusText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        prefs = getSharedPreferences("tvtv", MODE_PRIVATE);
        modeButton = findViewById(R.id.modeButton);
        loginButton = findViewById(R.id.loginButton);
        serverField = findViewById(R.id.serverField);
        userField = findViewById(R.id.userField);
        passField = findViewById(R.id.passField);
        // Opaque backgrounds avoid stale text being drawn under new text on some TV GPUs.
        int fieldBg = ThemeHelper.color(this, android.R.attr.colorButtonNormal) | 0xFF000000;
        for (int id : new int[]{R.id.serverField, R.id.userField, R.id.passField}) {
            EditText f = findViewById(id);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setColor(fieldBg);
            g.setCornerRadius(6 * getResources().getDisplayMetrics().density);
            f.setBackground(g);
            f.setPadding(f.getPaddingLeft() + 12, f.getPaddingTop(), id == R.id.passField ? Math.round(52 * getResources().getDisplayMetrics().density) : f.getPaddingRight() + 12, f.getPaddingBottom());
        }
        final android.widget.ImageButton eye = findViewById(R.id.eyeButton);
        eye.setOnClickListener(new View.OnClickListener() {
            boolean shown;
            @Override
            public void onClick(View v) {
                shown = !shown;
                int sel = passField.getSelectionEnd();
                passField.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                        | (shown ? android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                                 : android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD));
                passField.setSelection(Math.max(0, sel));
            }
        });
        statusText = findViewById(R.id.statusText);

        m3uMode = prefs.getBoolean("m3u", false);
        serverField.setText(prefs.getString("server", ""));
        userField.setText(prefs.getString("user", ""));
        passField.setText(prefs.getString("pass", ""));
        applyMode();

        modeButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                m3uMode = !m3uMode;
                applyMode();
            }
        });
        loginButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doLogin();
            }
        });
        findViewById(R.id.settingsButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(LoginActivity.this, SettingsActivity.class));
            }
        });

        // The splash screen already tried the saved login; show why it failed.
        String error = getIntent().getStringExtra("error");
        if (error != null && !error.isEmpty()) {
            statusText.setText(getString(R.string.error_fmt, error));
        }
    }

    private void applyMode() {
        if (m3uMode) {
            modeButton.setText(R.string.mode_m3u);
            serverField.setHint(R.string.hint_m3u);
            userField.setVisibility(View.GONE);
            findViewById(R.id.passRow).setVisibility(View.GONE);
        } else {
            modeButton.setText(R.string.mode_xtream);
            serverField.setHint(R.string.hint_server);
            userField.setVisibility(View.VISIBLE);
            findViewById(R.id.passRow).setVisibility(View.VISIBLE);
        }
    }

    private void doLogin() {
        final String server = serverField.getText().toString().trim();
        final String user = userField.getText().toString().trim();
        final String pass = passField.getText().toString();
        if (server.isEmpty() || (!m3uMode && (user.isEmpty() || pass.isEmpty()))) {
            statusText.setText(R.string.fill_all);
            return;
        }
        final boolean m3u = m3uMode;
        loginButton.setEnabled(false);
        statusText.setText(R.string.loading);

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    List<Channel> live = null;
                    List<Channel> movies = null;
                    List<Channel> series = null;
                    if (m3u) {
                        IptvClient.M3uResult r = IptvClient.loadM3u(server);
                        live = r.live;
                        movies = r.movies;
                        series = r.series;
                    } else {
                        IptvClient.xtreamAuth(server, user, pass);
                        live = IptvClient.loadLive(server, user, pass);
                        // Movies and series are loaded on demand (they can be very large).
                    }
                    // Fresh login: replace whatever was cached for a previous account.
                    Cache.clear(getApplicationContext());
                    prefs.edit()
                            .putBoolean("m3u", m3u)
                            .putString("server", server)
                            .putString("user", user)
                            .apply();
                    Cache.save(getApplicationContext(), "live", live);
                    if (movies != null) Cache.save(getApplicationContext(), "movies", movies);
                    if (series != null) Cache.save(getApplicationContext(), "series", series);
                    Cache.markAccount(getApplicationContext());
                    Cache.touch(getApplicationContext());
                    final List<Channel> fLive = live;
                    final List<Channel> fMovies = movies;
                    final List<Channel> fSeries = series;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            prefs.edit()
                                    .putBoolean("m3u", m3u)
                                    .putString("server", server)
                                    .putString("user", user)
                                    .putString("pass", pass)
                                    .putBoolean("signed_in", true)
                                    .apply();
                            Session.m3u = m3u;
                            Session.server = server;
                            Session.user = user;
                            Session.pass = pass;
                            Session.live = fLive;
                            Session.movies = fMovies;
                            Session.series = fSeries;
                            startActivity(new Intent(LoginActivity.this, MainActivity.class));
                            finish();
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            loginButton.setEnabled(true);
                            statusText.setText(getString(R.string.error_fmt, e.getMessage()));
                        }
                    });
                }
            }
        }).start();
    }
}
