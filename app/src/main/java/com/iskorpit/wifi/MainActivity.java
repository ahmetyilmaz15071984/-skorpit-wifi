package com.iskorpit.wifi;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebSettings;
import android.webkit.WebViewClient;

import java.util.List;

public class MainActivity extends Activity {

    private WebView web;
    private WifiManager wifi;
    private BroadcastReceiver scanReceiver;
    private boolean receiverRegistered = false;
    private boolean scanPending = false;
    private static final int REQ_PERM = 101;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        web.setWebViewClient(new WebViewClient());
        web.addJavascriptInterface(new Bridge(), "Android");

        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    // ---- JS bridge ----
    public class Bridge {

        @JavascriptInterface
        public void startScan() {
            runOnUiThread(new Runnable() {
                public void run() { ensurePermissionThenScan(); }
            });
        }

        @JavascriptInterface
        public void openTermux() {
            runOnUiThread(new Runnable() {
                public void run() { launchTermux(); }
            });
        }

        // Only whitelisted, non-attack commands can be run. Anything not in
        // this map is ignored on purpose.
        @JavascriptInterface
        public void runTool(final String id) {
            runOnUiThread(new Runnable() {
                public void run() {
                    String cmd = null;
                    if ("iperf3".equals(id)) {
                        cmd = "iperf3 -s";            // host a throughput server (benign)
                    } else if ("tshark-list".equals(id)) {
                        cmd = "tshark -D";           // list capture interfaces (benign)
                    }
                    if (cmd == null) { return; }
                    runInTermux(cmd);
                }
            });
        }
    }

    // ---- WiFi scan ----
    private void ensurePermissionThenScan() {
        if (Build.VERSION.SDK_INT >= 23) {
            boolean loc = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED;
            boolean nearby = true;
            if (Build.VERSION.SDK_INT >= 33) {
                nearby = checkSelfPermission("android.permission.NEARBY_WIFI_DEVICES")
                        == PackageManager.PERMISSION_GRANTED;
            }
            if (!loc || !nearby) {
                scanPending = true;
                if (Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            "android.permission.NEARBY_WIFI_DEVICES"}, REQ_PERM);
                } else {
                    requestPermissions(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION}, REQ_PERM);
                }
                return;
            }
        }
        doScan();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms, results);
        if (req == REQ_PERM) {
            boolean granted = results.length > 0
                    && results[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                if (scanPending) { scanPending = false; doScan(); }
            } else {
                callJs("window.onWifiError && onWifiError('perm')");
            }
        }
    }

    private void doScan() {
        try {
            registerScanReceiver();
            boolean started = false;
            try { started = wifi.startScan(); } catch (Exception e) { started = false; }
            // Deliver cached results immediately so the UI is never empty while
            // a fresh scan (which the OS throttles) comes in via the receiver.
            deliverResults();
        } catch (Exception e) {
            callJs("window.onWifiError && onWifiError('err')");
        }
    }

    private void registerScanReceiver() {
        if (receiverRegistered) return;
        scanReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { deliverResults(); }
        };
        registerReceiver(scanReceiver, new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION));
        receiverRegistered = true;
    }

    private void deliverResults() {
        List<ScanResult> results;
        try { results = wifi.getScanResults(); }
        catch (Exception e) { callJs("window.onWifiError && onWifiError('perm')"); return; }

        StringBuilder sb = new StringBuilder("[");
        if (results != null) {
            boolean first = true;
            for (ScanResult r : results) {
                if (!first) sb.append(",");
                first = false;
                String ssid = r.SSID == null ? "" : r.SSID;
                int ch = freqToChannel(r.frequency);
                String band = r.frequency >= 5925 ? "6 GHz"
                        : (r.frequency >= 4900 ? "5 GHz" : "2.4 GHz");
                String sec = security(r.capabilities);
                sb.append("{\"ssid\":\"").append(esc(ssid)).append("\"")
                  .append(",\"bssid\":\"").append(esc(r.BSSID == null ? "" : r.BSSID)).append("\"")
                  .append(",\"ch\":").append(ch)
                  .append(",\"band\":\"").append(band).append("\"")
                  .append(",\"rssi\":").append(r.level)
                  .append(",\"sec\":\"").append(esc(sec)).append("\"}");
            }
        }
        sb.append("]");
        final String json = sb.toString();
        callJs("window.onWifiResults && onWifiResults(" + json + ")");
    }

    private int freqToChannel(int f) {
        if (f == 2484) return 14;
        if (f >= 2412 && f <= 2472) return (f - 2412) / 5 + 1;
        if (f >= 5160 && f <= 5885) return (f - 5000) / 5;
        if (f >= 5955 && f <= 7115) return (f - 5950) / 5;  // 6 GHz
        return 0;
    }

    private String security(String cap) {
        if (cap == null) return "Open";
        if (cap.contains("SAE") || cap.contains("WPA3")) return "WPA3";
        if (cap.contains("WPA2") || cap.contains("RSN")) return "WPA2";
        if (cap.contains("WPA")) return "WPA";
        if (cap.contains("WEP")) return "WEP";
        return "Open";
    }

    private String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", " ").replace("\r", " ");
    }

    // ---- Termux ----
    private void launchTermux() {
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage("com.termux");
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } else {
                callJs("window.onTermuxMissing && onTermuxMissing()");
            }
        } catch (Exception e) {
            callJs("window.onTermuxMissing && onTermuxMissing()");
        }
    }

    private void runInTermux(String cmd) {
        try {
            Intent i = new Intent();
            i.setClassName("com.termux", "com.termux.app.RunCommandService");
            i.setAction("com.termux.RUN_COMMAND");
            i.putExtra("com.termux.RUN_COMMAND_PATH",
                    "/data/data/com.termux/files/usr/bin/bash");
            i.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", new String[]{"-c", cmd});
            i.putExtra("com.termux.RUN_COMMAND_BACKGROUND", false);
            i.putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0");
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(i);
            } else {
                startService(i);
            }
        } catch (Exception e) {
            // Falls back to just opening Termux; user runs the copied command.
            launchTermux();
        }
    }

    private void callJs(final String js) {
        if (web == null) return;
        web.post(new Runnable() {
            public void run() { web.evaluateJavascript(js, null); }
        });
    }

    @Override
    protected void onDestroy() {
        if (receiverRegistered && scanReceiver != null) {
            try { unregisterReceiver(scanReceiver); } catch (Exception ignored) {}
            receiverRegistered = false;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
