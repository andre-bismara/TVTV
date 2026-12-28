package com.andrebismara.tvtv;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends BaseActivity {
    private SharedPreferences prefs;
    private Button languageButton;
    private Button themeButton;
    private Button formatButton;
    private Button bufferButton;
    private Button sortButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        prefs = getSharedPreferences("tvtv", MODE_PRIVATE);

        languageButton = findViewById(R.id.languageButton);
        themeButton = findViewById(R.id.themeButton);
        formatButton = findViewById(R.id.formatButton);
        bufferButton = findViewById(R.id.bufferButton);
        bufferButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int cur = prefs.getInt("buffer_s", 30);
                int next = cur < 30 ? 30 : cur < 45 ? 45 : cur < 60 ? 60 : 15;
                prefs.edit().putInt("buffer_s", next).apply();
                refreshLabels();
            }
        });
        sortButton = findViewById(R.id.sortButton);
        refreshLabels();

        languageButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(SettingsActivity.this, android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle(R.string.language)
                        .setSingleChoiceItems(LocaleHelper.NAMES, LocaleHelper.currentIndex(SettingsActivity.this),
                                new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        dialog.dismiss();
                                        LocaleHelper.save(SettingsActivity.this, LocaleHelper.CODES[which]);
                                        restartUi();
                                    }
                                })
                        .show();
            }
        });
        themeButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String[] names = new String[ThemeHelper.NAMES.length];
                for (int i = 0; i < names.length; i++) {
                    names[i] = getString(ThemeHelper.NAMES[i]);
                }
                new AlertDialog.Builder(SettingsActivity.this, android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle(R.string.theme_title)
                        .setSingleChoiceItems(names, ThemeHelper.currentIndex(SettingsActivity.this),
                                new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        dialog.dismiss();
                                        ThemeHelper.save(SettingsActivity.this, which);
                                        restartUi();
                                    }
                                })
                        .show();
            }
        });
        formatButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.edit().putBoolean("live_ts", !prefs.getBoolean("live_ts", true)).apply();
                refreshLabels();
            }
        });
        sortButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Session.nextSort(SettingsActivity.this);
                refreshLabels();
            }
        });
        findViewById(R.id.diagButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(SettingsActivity.this, android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle("Teste de rolagem")
                        .setItems(new String[]{
                                "1 - Lista simples",
                                "2 - Lista simples (camada de software)",
                                "3 - Lista com emojis e estrelas",
                                "4 - Lista simples (cor 16 bits)"},
                                new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        startActivity(new android.content.Intent(SettingsActivity.this, DiagActivity.class)
                                                .putExtra("variant", which + 1));
                                    }
                                })
                        .show();
            }
        });
        findViewById(R.id.updateButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Updater.check(SettingsActivity.this, true);
            }
        });
        findViewById(R.id.refreshButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Session.signedIn()) return;
                Toast.makeText(SettingsActivity.this, R.string.refresh_started, Toast.LENGTH_SHORT).show();
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final boolean ok = Loader.refreshNow(SettingsActivity.this);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(SettingsActivity.this,
                                        ok ? R.string.refresh_done : R.string.refresh_failed,
                                        Toast.LENGTH_SHORT).show();
                            }
                        });
                        if (ok) Session.postUpdated();
                    }
                }).start();
            }
        });
        findViewById(R.id.clearHistoryButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Library.clearHistory();
                Toast.makeText(SettingsActivity.this, R.string.clear_history, Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.clearFavButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Library.clearFavorites();
                Toast.makeText(SettingsActivity.this, R.string.clear_favorites, Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.logoutButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Session.clear();
                Cache.clear(getApplicationContext());
                prefs.edit().putBoolean("signed_in", false).apply();
                Intent i = new Intent(SettingsActivity.this, LoginActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            }
        });

        String version = "";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            // leave empty
        }
        ((TextView) findViewById(R.id.versionText)).setText(getString(R.string.version_fmt, version));
    }

    private void refreshLabels() {
        languageButton.setText(getString(R.string.language_fmt, LocaleHelper.NAMES[LocaleHelper.currentIndex(this)]));
        themeButton.setText(getString(R.string.theme_fmt, getString(ThemeHelper.NAMES[ThemeHelper.currentIndex(this)])));
        boolean ts = prefs.getBoolean("live_ts", true);
        formatButton.setText(getString(R.string.live_format_fmt,
                getString(ts ? R.string.format_ts : R.string.format_hls)));
        bufferButton.setText(getString(R.string.buffer_fmt, prefs.getInt("buffer_s", 30)));
        sortButton.setText(Session.sortLabel(this));
    }
}
