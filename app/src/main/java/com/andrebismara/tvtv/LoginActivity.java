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
            passField.setVisibility(View.GONE);
        } else {
            modeButton.setText(R.string.mode_xtream);
            serverField.setHint(R.string.hint_server);
            userField.setVisibility(View.VISIBLE);
            passField.setVisibility(View.VISIBLE);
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
