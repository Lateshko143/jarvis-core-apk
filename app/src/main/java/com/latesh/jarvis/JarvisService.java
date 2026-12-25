package com.latesh.jarvis;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Locale;

public class JarvisService extends AccessibilityService {
    public static volatile boolean isRunning = false;
    private ServerSocket serverSocket;
    private TextToSpeech tts;
    private Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        isRunning = true;
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("hi", "IN"));
            }
        });
        new Thread(this::startServer).start();
    }

    private void startServer() {
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
            serverSocket = new ServerSocket(8765, 50, InetAddress.getByName("127.0.0.1"));
            while (isRunning) {
                Socket client = serverSocket.accept();
                handleClient(client);
            }
        } catch (Exception ignored) {
            isRunning = false;
        }
    }

    private void handleClient(Socket client) {
        try {
            BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream()));
            String line = in.readLine();
            if (line == null) { client.close(); return; }

            String[] parts = line.split(" ");
            String urlPath = parts.length > 1 ? parts[1] : "/";
            Uri uri = Uri.parse("http://127.0.0.1:8765" + urlPath);
            String path = uri.getPath();
            String resp = "OK";

            if ("/ping".equals(path)) {
                resp = "JARVIS_PRO_ALIVE";
            } else if ("/home".equals(path)) {
                performGlobalAction(GLOBAL_ACTION_HOME);
            } else if ("/back".equals(path)) {
                performGlobalAction(GLOBAL_ACTION_BACK);
            } else if ("/recents".equals(path)) {
                performGlobalAction(GLOBAL_ACTION_RECENTS);
            } else if ("/notif".equals(path)) {
                performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
            } else if ("/qs".equals(path)) {
                performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
            } else if ("/lock".equals(path)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
                } else {
                    resp = "Android 9+ required";
                }
            } else if ("/screenshot".equals(path)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT);
                } else {
                    resp = "Android 9+ required";
                }
            } else if ("/open".equals(path)) {
                String pkg = uri.getQueryParameter("pkg");
                Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                    resp = "Opened " + pkg;
                } else {
                    resp = "Not found: " + pkg;
                }
            } else if ("/tap".equals(path)) {
                String xStr = uri.getQueryParameter("x");
                String yStr = uri.getQueryParameter("y");
                String text = uri.getQueryParameter("text");
                if (xStr != null && yStr != null) {
                    performTap(Float.parseFloat(xStr), Float.parseFloat(yStr), 60);
                    resp = "Tapped " + xStr + "," + yStr;
                } else if (text != null) {
                    resp = tapByText(text) ? "Tapped " + text : "Not found: " + text;
                }
            } else if ("/longpress".equals(path)) {
                float x = Float.parseFloat(uri.getQueryParameter("x"));
                float y = Float.parseFloat(uri.getQueryParameter("y"));
                performTap(x, y, 700);
                resp = "Long pressed " + x + "," + y;
            } else if ("/swipe".equals(path)) {
                float x1 = Float.parseFloat(uri.getQueryParameter("x1"));
                float y1 = Float.parseFloat(uri.getQueryParameter("y1"));
                float x2 = Float.parseFloat(uri.getQueryParameter("x2"));
                float y2 = Float.parseFloat(uri.getQueryParameter("y2"));
                performSwipe(x1, y1, x2, y2, 300);
                resp = "Swiped";
            } else if ("/scroll".equals(path)) {
                String dir = uri.getQueryParameter("dir");
                if ("down".equalsIgnoreCase(dir)) {
                    performSwipe(540, 1700, 540, 600, 350);
                } else {
                    performSwipe(540, 600, 540, 1700, 350);
                }
                resp = "Scrolled " + dir;
            } else if ("/type".equals(path)) {
                String text = uri.getQueryParameter("text");
                resp = setInputText(text) ? "Typed: " + text : "No input box focused";
            } else if ("/clear".equals(path)) {
                resp = setInputText("") ? "Cleared" : "No input box focused";
            } else if ("/volume".equals(path)) {
                String act = uri.getQueryParameter("action");
                AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                if ("up".equalsIgnoreCase(act)) {
                    am.adjustVolume(AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
                } else if ("down".equalsIgnoreCase(act)) {
                    am.adjustVolume(AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
                } else if ("mute".equalsIgnoreCase(act)) {
                    am.adjustVolume(AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI);
                }
                resp = "Volume " + act;
            } else if ("/brightness".equals(path)) {
                int val = Integer.parseInt(uri.getQueryParameter("val"));
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.System.canWrite(this)) {
                    Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, Math.max(0, Math.min(255, val)));
                    resp = "Brightness " + val;
                } else {
                    resp = "Grant System Settings permission in app";
                }
            } else if ("/clip_set".equals(path)) {
                String text = uri.getQueryParameter("text");
                mainHandler.post(() -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("jarvis", text));
                });
                resp = "Clipboard set";
            } else if ("/clip_get".equals(path)) {
                final String[] outClip = {""};
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence c = cm.getPrimaryClip().getItemAt(0).getText();
                    if (c != null) outClip[0] = c.toString();
                }
                resp = outClip[0];
            } else if ("/speak".equals(path)) {
                String text = uri.getQueryParameter("text");
                if (tts != null && text != null) {
                    tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_tts");
                    resp = "Speaking";
                }
            } else if ("/call".equals(path)) {
                String num = uri.getQueryParameter("num");
                Intent ci = new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + num));
                ci.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(ci);
                resp = "Calling " + num;
            } else if ("/scan".equals(path)) {
                StringBuilder sb = new StringBuilder();
                scanNode(getRootInActiveWindow(), sb);
                resp = sb.toString();
            }

            OutputStream out = client.getOutputStream();
            String httpResp = "HTTP/1.1 200 OK\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: "
                    + resp.getBytes().length + "\r\nConnection: close\r\n\r\n" + resp;
            out.write(httpResp.getBytes());
            out.flush();
            client.close();
        } catch (Exception e) {
            try {
                OutputStream out = client.getOutputStream();
                String err = "ERR: " + e.getMessage();
                out.write(("HTTP/1.1 500 ERROR\r\nContent-Length: " + err.getBytes().length + "\r\n\r\n" + err).getBytes());
                out.flush();
                client.close();
            } catch (Exception ignored) {}
        }
    }

    private void performTap(float x, float y, long duration) {
        Path p = new Path();
        p.moveTo(x, y);
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, duration)).build(), null, null);
    }

    private void performSwipe(float x1, float y1, float x2, float y2, long duration) {
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, duration)).build(), null, null);
    }

    private boolean setInputText(String text) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (focused == null) return false;
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
    }

    private boolean tapByText(String keyword) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo target = findNode(root, keyword.toLowerCase());
        if (target != null) {
            Rect r = new Rect();
            target.getBoundsInScreen(r);
            performTap(r.centerX(), r.centerY(), 60);
            return true;
        }
        return false;
    }

    private AccessibilityNodeInfo findNode(AccessibilityNodeInfo node, String kw) {
        if (node == null) return null;
        CharSequence t = node.getText();
        CharSequence d = node.getContentDescription();
        if ((t != null && t.toString().toLowerCase().contains(kw)) ||
            (d != null && d.toString().toLowerCase().contains(kw))) {
            return node;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findNode(node.getChild(i), kw);
            if (found != null) return found;
        }
        return null;
    }

    private void scanNode(AccessibilityNodeInfo node, StringBuilder sb) {
        if (node == null) return;
        CharSequence t = node.getText();
        CharSequence d = node.getContentDescription();
        String label = t != null ? t.toString().trim() : (d != null ? d.toString().trim() : "");
        if (!label.isEmpty()) {
            Rect r = new Rect();
            node.getBoundsInScreen(r);
            sb.append(label).append(" --> (").append(r.centerX()).append(", ").append(r.centerY()).append(")\n");
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            scanNode(node.getChild(i), sb);
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
    @Override public void onDestroy() {
        isRunning = false;
        if (tts != null) tts.shutdown();
        try { if (serverSocket != null) serverSocket.close(); } catch (Exception ignored) {}
        super.onDestroy();
    }
}
