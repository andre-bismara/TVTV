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
    private Button formatButton;
    private Button sortButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        prefs = getSharedPreferences("tvtv", MODE_PRIVATE);

        languageButton = findViewById(R.id.languageButton);
        formatButton = findViewById(R.id.formatButton);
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
                                        // Rebuild the screens so every text uses the new language.
                                        boolean signedIn = Session.live != null
                                                || Session.movies != null || Session.series != null;
                                        Intent i = new Intent(SettingsActivity.this,
                                                signedIn ? MainActivity.class : LoginActivity.class);
                                        i.putExtra("noauto", true);
                                        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                                        startActivity(i);
                                        finish();
                                    }
                                })
                        .show();
            }
        });
        formatButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.edit().putBoolean("live_ts", !prefs.getBoolean("live_ts", false)).apply();
                refreshLabels();
            }
        });
        sortButton = findViewById(R.id.sortButton);
        sortButton.setText(Session.sortLabel(this));
        sortButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Session.nextSort(SettingsActivity.this);
                sortButton.setText(Session.sortLabel(SettingsActivity.this));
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
                Intent i = new Intent(SettingsActivity.this, LoginActivity.class);
                i.putExtra("noauto", true);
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
        boolean ts = prefs.getBoolean("live_ts", false);
        formatButton.setText(getString(R.string.live_format_fmt,
                getString(ts ? R.string.format_ts : R.string.format_hls)));
    }
}
