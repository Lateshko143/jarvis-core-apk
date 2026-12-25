package com.latesh.jarvis;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.net.Uri;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

public class JarvisService extends AccessibilityService {
    private ServerSocket serverSocket;
    private volatile boolean running = false;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        running = true;
        new Thread(this::startServer).start();
    }

    private void startServer() {
        try {
            serverSocket = new ServerSocket(8765, 50, InetAddress.getByName("127.0.0.1"));
            while (running) {
                Socket client = serverSocket.accept();
                handleClient(client);
            }
        } catch (Exception ignored) {}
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

            if ("/home".equals(path)) {
                performGlobalAction(GLOBAL_ACTION_HOME);
            } else if ("/back".equals(path)) {
                performGlobalAction(GLOBAL_ACTION_BACK);
            } else if ("/open".equals(path)) {
                String pkg = uri.getQueryParameter("pkg");
                Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                    resp = "Opened " + pkg;
                } else {
                    resp = "App not found: " + pkg;
                }
            } else if ("/tap".equals(path)) {
                String xStr = uri.getQueryParameter("x");
                String yStr = uri.getQueryParameter("y");
                String text = uri.getQueryParameter("text");
                if (xStr != null && yStr != null) {
                    performTap(Float.parseFloat(xStr), Float.parseFloat(yStr));
                    resp = "Tapped " + xStr + "," + yStr;
                } else if (text != null) {
                    resp = tapByText(text) ? "Tapped " + text : "Not found: " + text;
                }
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
        } catch (Exception ignored) {}
    }

    private void performTap(float x, float y) {
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(path, 0, 50);
        dispatchGesture(new GestureDescription.Builder().addStroke(stroke).build(), null, null);
    }

    private boolean tapByText(String keyword) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo target = findNode(root, keyword.toLowerCase());
        if (target != null) {
            Rect r = new Rect();
            target.getBoundsInScreen(r);
            performTap(r.centerX(), r.centerY());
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
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (Exception ignored) {}
        super.onDestroy();
    }
}
