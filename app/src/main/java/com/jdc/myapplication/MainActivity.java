package com.jdc.myapplication;

import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    WebView main;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Disable screenshots
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
        );

        setContentView(R.layout.activity_main);
        main = findViewById(R.id.main);

        WebSettings settings = main.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false); // Important for DRM
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW); // Allow mixed content if needed

<<<<<<< HEAD
        // Set custom user agent to identify WebView in website
        String defaultUA = settings.getUserAgentString();
        settings.setUserAgentString(defaultUA + " DelaCruz");
=======
>>>>>>> 04b40f3bb50791234a1689519b8d3b40173b1285
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(main, true);

        main.setWebViewClient(new WebViewClient());

        main.setWebChromeClient(new WebChromeClient() {
            // Grant permissions for DRM (Widevine) playback
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> {
                    // Grant all requested permissions
                    request.grant(request.getResources());
                });
            }
        });

        main.loadUrl("https://dclms.onrender.com/");
    }
<<<<<<< HEAD
}
=======
}
>>>>>>> 04b40f3bb50791234a1689519b8d3b40173b1285
