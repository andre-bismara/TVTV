package com.andrebismara.tvtv;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import java.util.List;

public class LoginActivity extends Activity {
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

        boolean noAuto = getIntent().getBooleanExtra("noauto", false);
        if (!noAuto && prefs.getString("server", "").length() > 0) {
            doLogin();
        }
    }

    private void applyMode() {
        if (m3uMode) {
            modeButton.setText("Mode: M3U playlist URL (tap to switch)");
            serverField.setHint("M3U playlist URL");
            userField.setVisibility(View.GONE);
            passField.setVisibility(View.GONE);
        } else {
            modeButton.setText("Mode: Xtream Codes (tap to switch)");
            serverField.setHint("Server URL (http://host:port)");
            userField.setVisibility(View.VISIBLE);
            passField.setVisibility(View.VISIBLE);
        }
    }

    private void doLogin() {
        final String server = serverField.getText().toString().trim();
        final String user = userField.getText().toString().trim();
        final String pass = passField.getText().toString();
        if (server.isEmpty() || (!m3uMode && (user.isEmpty() || pass.isEmpty()))) {
            statusText.setText("Please fill in all fields");
            return;
        }
        final boolean m3u = m3uMode;
        loginButton.setEnabled(false);
        statusText.setText("Loading channels...");

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<Channel> list = m3u
                            ? IptvClient.loadM3u(server)
                            : IptvClient.loadXtream(server, user, pass);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            prefs.edit()
                                    .putBoolean("m3u", m3u)
                                    .putString("server", server)
                                    .putString("user", user)
                                    .putString("pass", pass)
                                    .apply();
                            Session.channels = list;
                            startActivity(new Intent(LoginActivity.this, MainActivity.class));
                            finish();
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            loginButton.setEnabled(true);
                            statusText.setText("Error: " + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }
}
