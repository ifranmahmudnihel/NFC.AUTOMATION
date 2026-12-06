package com.antigem.automationhub;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

public class ThemeActivity extends Activity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_theme);
        final TextView status = findViewById(R.id.themeStatus);
        status.setText("Current: " + AppStore.getTheme(this));
        View.OnClickListener l = new View.OnClickListener() {
            @Override public void onClick(View v) {
                String t = "blue_black";
                int id = v.getId();
                if (id == R.id.themeGreenBlack) t = "green_black";
                else if (id == R.id.themeRedBlack) t = "red_black";
                else if (id == R.id.themePurpleBlack) t = "purple_black";
                else t = "blue_black";
                AppStore.setTheme(ThemeActivity.this, t);
                status.setText("Current: " + t + " (restart app/bubble to fully apply)");
                Toast.makeText(ThemeActivity.this, "Theme saved: " + t, Toast.LENGTH_SHORT).show();
            }
        };
        findViewById(R.id.themeBlueBlack).setOnClickListener(l);
        findViewById(R.id.themeGreenBlack).setOnClickListener(l);
        findViewById(R.id.themeRedBlack).setOnClickListener(l);
        findViewById(R.id.themePurpleBlack).setOnClickListener(l);
    }
}
