package com.jdc.myapplication;

import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.appcompat.app.AppCompatActivity;

public class VideoViewerActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WebView webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        // Set custom user agent to match MainActivity
        String defaultUA = settings.getUserAgentString();
        settings.setUserAgentString(defaultUA + " DelaCruz");

        // Enable cookies (important for auth/session)
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(webView, true);

        // Support fullscreen video
        webView.setWebChromeClient(new WebChromeClient());

        // Handle page navigation in-app
        webView.setWebViewClient(new WebViewClient());

        String url = getIntent().getStringExtra("url");

        // --- ADD THIS: Append token as URL param if not present ---
        String token = null;
        // Try to get the token from cookies (if stored as a cookie)
        String cookies = cookieManager.getCookie("https://jdcelearn.com");
        if (cookies != null) {
            for (String cookie : cookies.split(";")) {
                cookie = cookie.trim();
                if (cookie.startsWith("token=")) {
                    token = cookie.substring("token=".length());
                    break;
                }
            }
        }
        // If token is found and not already in the URL, append it
        if (url != null && token != null && !url.contains("token=")) {
            if (url.contains("?")) {
                url += "&token=" + token;
            } else {
                url += "?token=" + token;
            }
        }

        if (url != null) {
            webView.loadUrl(url);
        }
    }
}