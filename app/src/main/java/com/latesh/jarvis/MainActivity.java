package com.latesh.jarvis;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    private TextView statusText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0B0F14"));

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setPadding(50, 70, 50, 70);

        TextView title = new TextView(this);
        title.setText("JARVIS CORE PRO");
        title.setTextColor(Color.parseColor("#00FF99"));
        title.setTextSize(26);
        title.setGravity(Gravity.CENTER);
        layout.addView(title);

        statusText = new TextView(this);
        statusText.setTextColor(Color.WHITE);
        statusText.setTextSize(15);
        statusText.setPadding(0, 30, 0, 50);
        statusText.setGravity(Gravity.CENTER);
        layout.addView(statusText);

        addButton(layout, "1. ACCESSIBILITY ON KAREIN (Zaroori)", v ->
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        addButton(layout, "2. BATTERY UNRESTRICTED KAREIN", v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
            }
        });

        addButton(layout, "3. SYSTEM SETTINGS (Brightness) ALLOW", v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Intent i = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
            }
        });

        addButton(layout, "4. STATUS REFRESH KAREIN", v -> updateStatus());

        TextView info = new TextView(this);
        info.setTextColor(Color.parseColor("#8899AA"));
        info.setTextSize(13);
        info.setPadding(0, 50, 0, 0);
        info.setText(
            "Server: http://127.0.0.1:8765\n\n" +
            "Active Commands:\n" +
            "• /ping, /scan\n" +
            "• /home, /back, /recents, /notif, /qs, /lock, /screenshot\n" +
            "• /open?pkg=...\n" +
            "• /tap?x=..&y=..  ya  /tap?text=...\n" +
            "• /longpress?x=..&y=...\n" +
            "• /swipe?x1=..&y1=..&x2=..&y2=...\n" +
            "• /scroll?dir=up|down\n" +
            "• /type?text=... , /clear\n" +
            "• /volume?action=up|down|mute\n" +
            "• /brightness?val=0..255\n" +
            "• /clip_set?text=... , /clip_get\n" +
            "• /speak?text=... , /call?num=..."
        );
        layout.addView(info);

        scroll.addView(layout);
        setContentView(scroll);
    }

    private void addButton(LinearLayout parent, String label, android.view.View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, 24);
        b.setLayoutParams(lp);
        b.setOnClickListener(listener);
        parent.addView(b);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatus();
    }

    private void updateStatus() {
        boolean alive = JarvisService.isRunning;
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        boolean batOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || pm.isIgnoringBatteryOptimizations(getPackageName());
        boolean writeOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.System.canWrite(this);

        statusText.setText(
            "Jarvis Engine: " + (alive ? "RUNNING (127.0.0.1:8765)" : "OFF") + "\n" +
            "Battery Unrestricted: " + (batOk ? "YES" : "NO") + "\n" +
            "Brightness Control: " + (writeOk ? "YES" : "NO")
        );
    }
}
