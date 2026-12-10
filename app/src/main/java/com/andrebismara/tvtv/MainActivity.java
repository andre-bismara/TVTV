package com.andrebismara.tvtv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {
    private static final String ALL = "All channels";

    private final List<String> categoryNames = new ArrayList<>();
    private final List<Channel> visible = new ArrayList<>();
    private ArrayAdapter<String> categoryAdapter;
    private ArrayAdapter<Channel> channelAdapter;
    private String selectedGroup = ALL;
    private String query = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Session.channels == null) {
            // Process was restarted; go back through login (auto-login).
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        setContentView(R.layout.activity_main);

        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Channel c : Session.channels) {
            Integer n = counts.get(c.group);
            counts.put(c.group, n == null ? 1 : n + 1);
        }
        categoryNames.add(ALL);
        categoryNames.addAll(counts.keySet());

        ListView categoryList = findViewById(R.id.categoryList);
        ListView channelList = findViewById(R.id.channelList);
        EditText searchField = findViewById(R.id.searchField);
        Button logout = findViewById(R.id.logoutButton);

        categoryAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, categoryNames);
        categoryList.setAdapter(categoryAdapter);
        channelAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, visible);
        channelList.setAdapter(channelAdapter);

        categoryList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                selectedGroup = categoryNames.get(position);
                refresh();
            }
        });
        channelList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Session.playlist = new ArrayList<>(visible);
                Intent i = new Intent(MainActivity.this, PlayerActivity.class);
                i.putExtra("index", position);
                startActivity(i);
            }
        });
        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                query = s.toString().trim().toLowerCase(Locale.ROOT);
                refresh();
            }
        });
        logout.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Session.channels = null;
                Intent i = new Intent(MainActivity.this, LoginActivity.class);
                i.putExtra("noauto", true);
                startActivity(i);
                finish();
            }
        });

        refresh();
        channelList.requestFocus();
    }

    private void refresh() {
        visible.clear();
        for (Channel c : Session.channels) {
            if (!ALL.equals(selectedGroup) && !selectedGroup.equals(c.group)) continue;
            if (!query.isEmpty() && !c.name.toLowerCase(Locale.ROOT).contains(query)) continue;
            visible.add(c);
        }
        channelAdapter.notifyDataSetChanged();
    }
}
