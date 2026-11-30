package com.csc.followup;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CallLog;
import android.telephony.TelephonyManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final String APP_URL = "https://script.google.com/macros/s/AKfycbw7Fur23AK8EUPChJzkRy60-8hxipzcSBMF2TsdUnB1SCzphg6nGCtHGybJF4uNluqo/exec";
    private WebView webView;
    private String pendingCscId = "";
    private long callStartTime = 0;
    private boolean waitingForCallEnd = false;
    private String lastCallResult = "";
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        requestRequiredPermissions();

        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportMultipleWindows(false);

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        webView.addJavascriptInterface(new WebAppInterface(), "AndroidApp");
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (url.startsWith("tel:")) {
                    return true;
                }
                if (url.startsWith("whatsapp:") || url.contains("api.whatsapp.com") || url.contains("wa.me")) {
                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                        startActivity(intent);
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "WhatsApp not installed!", Toast.LENGTH_SHORT).show();
                    }
                    return true;
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                view.evaluateJavascript(
                    "(function() { " +
                    "var frames = document.getElementsByTagName('iframe'); " +
                    "if (frames.length > 0) { " +
                    "  frames[0].style.position = 'fixed'; " +
                    "  frames[0].style.top = '0'; " +
                    "  frames[0].style.left = '0'; " +
                    "  frames[0].style.width = '100%'; " +
                    "  frames[0].style.height = '100%'; " +
                    "  frames[0].style.zIndex = '999999'; " +
                    "  frames[0].style.border = 'none'; " +
                    "} " +
                    "})();", null
                );
            }
        });

        webView.loadUrl(APP_URL);
    }

    private void requestRequiredPermissions() {
        String[] perms = new String[]{
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.READ_PHONE_STATE
        };
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(perms, 101);
        }
    }

    public class WebAppInterface {
        @JavascriptInterface
        public void makeDirectCall(String mobile, String cscId) {
            runOnUiThread(() -> {
                if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
                    requestRequiredPermissions();
                    Toast.makeText(MainActivity.this, "Call Permission Allow చేయండి!", Toast.LENGTH_LONG).show();
                    return;
                }
                pendingCscId = cscId;
                callStartTime = System.currentTimeMillis();
                waitingForCallEnd = true;
                lastCallResult = "";

                Intent callIntent = new Intent(Intent.ACTION_CALL);
                callIntent.setData(Uri.parse("tel:" + mobile));
                startActivity(callIntent);
            });
        }

        @JavascriptInterface
        public String consumeCallResult() {
            String res = lastCallResult;
            lastCallResult = "";
            return res;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (waitingForCallEnd) {
            waitingForCallEnd = false;
            final String targetCscId = pendingCscId;

            handler.postDelayed(() -> {
                int durationSec = fetchLatestCallLog();
                lastCallResult = targetCscId + "|" + durationSec;
            }, 3000);
        }
    }

    private int fetchLatestCallLog() {
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "DEBUG: NO_CALL_LOG_PERM", Toast.LENGTH_LONG).show();
            return 0;
        }
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(
                CallLog.Calls.CONTENT_URI,
                new String[]{CallLog.Calls.DURATION, CallLog.Calls.NUMBER},
                null, null,
                CallLog.Calls.DATE + " DESC"
            );
            if (cursor != null && cursor.moveToFirst()) {
                int duration = cursor.getInt(0);
                String num = cursor.getString(1);
                Toast.makeText(this, "DEBUG: Dur=" + duration + "s | Num=" + num, Toast.LENGTH_LONG).show();
                return duration;
            } else {
                Toast.makeText(this, "DEBUG: CALL_LOG_EMPTY", Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "DEBUG ERR: " + e.getMessage(), Toast.LENGTH_LONG).show();
        } finally {
            if (cursor != null) cursor.close();
        }
        return 0;
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
