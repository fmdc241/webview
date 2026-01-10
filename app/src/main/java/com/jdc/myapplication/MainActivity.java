package com.jdc.myapplication;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.util.Base64;
import android.util.Log;
import android.view.WindowManager;
import android.view.View;
import android.webkit.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.Scope;
import com.google.android.gms.tasks.Task;
import okhttp3.*;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends AppCompatActivity {
    private static final String TAG = "MainActivity";
    private static final int PERMISSION_REQUEST_WRITE_EXTERNAL_STORAGE = 1;
    private static final int PERMISSION_REQUEST_READ_EXTERNAL_STORAGE = 2;
    private static final int FILE_CHOOSER_REQUEST_CODE = 1001;
    private static final int RC_SIGN_IN = 9001;

    private FrameLayout loadingOverlay;
    private WebView main;
    private View errorView;
    private View mCustomView;
    private FrameLayout mFullscreenContainer;
    private WebChromeClient.CustomViewCallback mCustomViewCallback;
    private int mOriginalSystemUiVisibility;
    private DownloadManager downloadManager;
    private BroadcastReceiver downloadCompleteReceiver;

    // File upload handling
    private ValueCallback<Uri> mUploadMessage;
    private ValueCallback<Uri[]> mFilePathCallback;
    private GoogleSignInClient mGoogleSignInClient;
    private String googleMode = "login";

    // JavaScript Interface for Google Sign-In, Downloads, and External URLs
    public class AndroidInterface {
        private Context mContext;

        AndroidInterface(Context c) {
            mContext = c;
        }

        @JavascriptInterface
        public void startGoogleSignIn() {
            runOnUiThread(() -> signInWithGoogle("login"));
        }

        @JavascriptInterface
        public void startGoogleSignUp() {
            runOnUiThread(() -> signInWithGoogle("register"));
        }

        @JavascriptInterface
        public void downloadWithAuth(String url, String authToken) {
            runOnUiThread(() -> handleAuthenticatedDownload(url, authToken));
        }

        @JavascriptInterface
        public void openExternalUrl(String url) {
            runOnUiThread(() -> openUrlInExternalBrowser(url));
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main); // Must be first

        main = findViewById(R.id.main);
        loadingOverlay = findViewById(R.id.loadingOverlay);
        main.setAlpha(0f); // Start WebView invisible

        // Disable screenshots
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
        );

        setupWebView();
        setupErrorView();

        // Configure Google Sign-In
        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken("781434423564-k6nftngkpnpc5k76r4dt48pkqbc455a5.apps.googleusercontent.com")
                .requestServerAuthCode("781434423564-k6nftngkpnpc5k76r4dt48pkqbc455a5.apps.googleusercontent.com")
                .requestEmail()
                .requestScopes(new Scope("https://www.googleapis.com/auth/youtube.readonly"))
                .build();
        mGoogleSignInClient = GoogleSignIn.getClient(this, gso);

        setupDownloadHandling();
        main.loadUrl("https://jdcelearn.com/");
    }

    private void setupWebView() {
        WebSettings settings = main.getSettings();

        // Core settings
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setAllowFileAccessFromFileURLs(true);

        // ===== PERFORMANCE OPTIMIZATIONS FOR FASTER STARTUP =====

        // Enable aggressive caching - loads from cache first, network second
        settings.setCacheMode(WebSettings.LOAD_CACHE_ELSE_NETWORK);

        // Enable database and app cache for offline/faster loading
        settings.setDatabaseEnabled(true);

        // Set render priority to high for faster page rendering
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN_MR2) {
            settings.setRenderPriority(WebSettings.RenderPriority.HIGH);
        }

        // Enable hardware acceleration for smoother rendering
        main.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        // Reduce initial layout passes
        settings.setLayoutAlgorithm(WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING);

        // Preload in background for faster interaction
        settings.setLoadsImagesAutomatically(true);
        settings.setBlockNetworkImage(false);

        // ===== END PERFORMANCE OPTIMIZATIONS =====

        // Enable zoom controls
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);

        // Disable wide viewport and overview mode to ensure mobile view
        settings.setUseWideViewPort(false);
        settings.setLoadWithOverviewMode(false);

        // Enable geolocation
        settings.setGeolocationEnabled(true);

        // Enable form data and autofill (for password saving/autofill)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            main.getSettings().setSaveFormData(true);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            main.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_YES);
        }

        // Set custom user agent to identify WebView in website
        String defaultUA = main.getSettings().getUserAgentString();
        main.getSettings().setUserAgentString(defaultUA + " DelaCruz");

        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cookieManager.setAcceptThirdPartyCookies(main, true);
        }

        main.addJavascriptInterface(new AndroidInterface(this), "AndroidInterface");
        setupWebViewClient();
        setupWebChromeClient();
    }

    private void setupErrorView() {
        // Main Container
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setBackgroundColor(Color.parseColor("#f8fafc")); // Light Slate background
        layout.setClickable(true);
        layout.setPadding(60, 60, 60, 60);

        // Title
        TextView title = new TextView(this);
        title.setText("Connection Failed");
        title.setGravity(Gravity.CENTER);
        title.setTextSize(24);
        title.setTextColor(Color.parseColor("#1f2937")); // Dark Gray
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setPadding(0, 0, 0, 16);

        // Subtitle
        TextView subtitle = new TextView(this);
        subtitle.setText("Please check your internet connection\nand try again.");
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setTextSize(16);
        subtitle.setTextColor(Color.parseColor("#64748b")); // Slate 500
        subtitle.setPadding(0, 0, 0, 48);

        // Button
        Button retryBtn = new Button(this);
        retryBtn.setText("Try Again");
        retryBtn.setTextColor(Color.BLACK); // Per CSS design
        retryBtn.setTextSize(15);
        retryBtn.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        retryBtn.setPadding(50, 20, 50, 20); // Horizontal padding

        // Create Gold Gradient Background for Button
        GradientDrawable btnBackground = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] { Color.parseColor("#C9A55C"), Color.parseColor("#E2C17C") });
        btnBackground.setCornerRadius(20f); // Rounded corners
        retryBtn.setBackground(btnBackground);

        // Add shadow effect (elevation)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            retryBtn.setElevation(8f);
        }

        retryBtn.setOnClickListener(v -> retryLoading());

        // Add views to layout
        layout.addView(title);
        layout.addView(subtitle);
        layout.addView(retryBtn);

        errorView = layout;

        addContentView(errorView, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        errorView.setVisibility(View.GONE);
    }

    private void retryLoading() {
        if (errorView != null) errorView.setVisibility(View.GONE);
        if (loadingOverlay != null) loadingOverlay.setVisibility(View.VISIBLE);
        if (main != null) {
            main.setVisibility(View.VISIBLE);
            main.setAlpha(0f);
            main.reload();
        }
    }

    private void showErrorView() {
        if (errorView != null) {
            errorView.setVisibility(View.VISIBLE);
            if (main != null) main.setVisibility(View.GONE);
            // Hide loading overlay if it's showing (e.g. if error happened during load)
            if (loadingOverlay != null) loadingOverlay.setVisibility(View.GONE);
        }
    }

    // Google Sign-In methods
    private void signInWithGoogle(String mode) {
        googleMode = mode;
        mGoogleSignInClient.signOut().addOnCompleteListener(this, task -> {
            Intent signInIntent = mGoogleSignInClient.getSignInIntent();
            startActivityForResult(signInIntent, RC_SIGN_IN);
        });
    }

    private void sendIdTokenToBackend(String idToken, String serverAuthCode) {
        new Thread(() -> {
            try {
                OkHttpClient client = new OkHttpClient();
                MediaType JSON = MediaType.parse("application/json; charset=utf-8");
                String json = "{\"idToken\":\"" + idToken + "\",\"mode\":\"" + googleMode + "\",\"serverAuthCode\":\"" + serverAuthCode + "\"}";
                RequestBody body = RequestBody.create(json, JSON);
                Request request = new Request.Builder()
                        .url("https://api.jdcelearn.com/api/auth/google/native")
                        .post(body)
                        .build();
                Response response = client.newCall(request).execute();
                String responseBody = response.body().string();

                if (response.isSuccessful() && responseBody != null) {
                    JSONObject obj = new JSONObject(responseBody);
                    String sessionToken = obj.getString("token");
                    runOnUiThread(() -> {
                        main.evaluateJavascript("window.handleNativeLogin && window.handleNativeLogin(" + JSONObject.quote(sessionToken) + ");", null);
                    });
                } else {
                    JSONObject obj = new JSONObject(responseBody != null ? responseBody : "{}");
                    String errorMsg;
                    if (obj.has("error")) {
                        errorMsg = obj.getString("error");
                    } else if (obj.has("pending")) {
                        errorMsg = obj.has("message") ? obj.getString("message") : "Account pending approval.";
                    } else {
                        errorMsg = "Login failed";
                    }

                    String js = "window.handleNativeLogin && window.handleNativeLogin({error: " + JSONObject.quote(errorMsg) + "});";
                    runOnUiThread(() -> {
                        main.evaluateJavascript(js, null);
                        Toast.makeText(MainActivity.this, errorMsg, Toast.LENGTH_LONG).show();
                    });
                }
            } catch (Exception e) {
                runOnUiThread(() -> {
                    Toast.makeText(MainActivity.this, "Login failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == FILE_CHOOSER_REQUEST_CODE) {
            if (mFilePathCallback != null) {
                Uri[] results = null;

                if (resultCode == RESULT_OK && data != null) {
                    if (data.getClipData() != null) {
                        // Multiple files selected
                        int count = data.getClipData().getItemCount();
                        results = new Uri[count];
                        for (int i = 0; i < count; i++) {
                            results[i] = data.getClipData().getItemAt(i).getUri();
                        }
                    } else if (data.getData() != null) {
                        // Single file selected
                        results = new Uri[]{data.getData()};
                    }
                }

                mFilePathCallback.onReceiveValue(results);
                mFilePathCallback = null;
            } else if (mUploadMessage != null) {
                Uri result = null;
                if (resultCode == RESULT_OK && data != null) {
                    result = data.getData();
                }
                mUploadMessage.onReceiveValue(result);
                mUploadMessage = null;
            }
        } else if (requestCode == RC_SIGN_IN) {
            Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(data);
            try {
                GoogleSignInAccount account = task.getResult(ApiException.class);
                String idToken = account.getIdToken();
                String serverAuthCode = account.getServerAuthCode();
                sendIdTokenToBackend(idToken, serverAuthCode);
            } catch (ApiException e) {
                Toast.makeText(this, "Google sign-in failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void setupDownloadHandling() {
        downloadManager = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);

        // Set download listener
        main.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            handleDownload(url, userAgent, contentDisposition, mimeType);
        });

        // Register broadcast receiver for download completion
        downloadCompleteReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                long downloadId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                if (downloadId != -1) {
                    DownloadManager.Query query = new DownloadManager.Query();
                    query.setFilterById(downloadId);
                    android.database.Cursor cursor = downloadManager.query(query);

                    if (cursor.moveToFirst()) {
                        int statusIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
                        int uriIndex = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI);
                        int mimeTypeIndex = cursor.getColumnIndex(DownloadManager.COLUMN_MEDIA_TYPE);
                        int titleIndex = cursor.getColumnIndex(DownloadManager.COLUMN_TITLE);

                        if (statusIndex != -1 && cursor.getInt(statusIndex) == DownloadManager.STATUS_SUCCESSFUL) {
                            String mimeType = mimeTypeIndex != -1 ? cursor.getString(mimeTypeIndex) : "";
                            String localUri = uriIndex != -1 ? cursor.getString(uriIndex) : "";
                            String title = titleIndex != -1 ? cursor.getString(titleIndex) : "";

                            // Check if it's an APK file
                            if ("application/vnd.android.package-archive".equals(mimeType) ||
                                    localUri.toLowerCase().endsWith(".apk")) {

                                // Check if this is an app update
                                boolean isUpdate = isUpdateForCurrentApp(Uri.parse(localUri));
                                if (isUpdate) {
                                    Toast.makeText(MainActivity.this, "App update downloaded successfully!", Toast.LENGTH_LONG).show();
                                } else {
                                    Toast.makeText(MainActivity.this, "APK downloaded successfully!", Toast.LENGTH_SHORT).show();
                                }

                                installApk(Uri.parse(localUri));
                            } else {
                                Toast.makeText(MainActivity.this, "Download completed: " + title, Toast.LENGTH_SHORT).show();
                            }
                        } else if (statusIndex != -1 && cursor.getInt(statusIndex) == DownloadManager.STATUS_FAILED) {
                            Toast.makeText(MainActivity.this, "Download failed", Toast.LENGTH_SHORT).show();
                        }
                    }
                    cursor.close();
                }
            }
        };

        IntentFilter intentFilter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(downloadCompleteReceiver, intentFilter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(downloadCompleteReceiver, intentFilter);
        }
    }
    private void handleAuthenticatedDownload(String url, String authToken) {
        try {
            // Generate filename from URL
            String fileName = URLUtil.guessFileName(url, null, "application/pdf");

            // Create download request
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));

            // Set MIME type for PDF
            request.setMimeType("application/pdf");

            // Add authorization header
            if (authToken != null && !authToken.isEmpty()) {
                request.addRequestHeader("Authorization", "Bearer " + authToken);
            }

            // Get cookies from current domain
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null) {
                request.addRequestHeader("Cookie", cookies);
            }

            // Set download destination
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);

            // Set download visibility and behavior
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setVisibleInDownloadsUi(true);
            request.setTitle(fileName);
            request.setDescription("Downloading PDF from JDCELearn");

            // Allow download on metered networks
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                request.setRequiresCharging(false);
                request.setAllowedOverMetered(true);
                request.setAllowedOverRoaming(true);
            }

            // Start download
            long downloadId = downloadManager.enqueue(request);

            Toast.makeText(this, "Download started: " + fileName, Toast.LENGTH_LONG).show();
            Log.d(TAG, "Authenticated download started with ID: " + downloadId + ", File: " + fileName);

        } catch (Exception e) {
            Log.e(TAG, "Authenticated download failed", e);
            Toast.makeText(this, "Download failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void openUrlInExternalBrowser(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            Log.d(TAG, "Opening URL in external browser: " + url);
        } catch (Exception e) {
            Log.e(TAG, "Failed to open URL in external browser", e);
            Toast.makeText(this, "Unable to open URL: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void handleDownload(String url, String userAgent, String contentDisposition, String mimeType) {
        Log.d(TAG, "Download requested: " + url);

        // Handle data URLs
        if (url.startsWith("data:")) {
            handleDataUrlDownload(url, contentDisposition, mimeType);
            return;
        }

        // Special handling for APK files
        if (url.toLowerCase().endsWith(".apk") || "application/vnd.android.package-archive".equals(mimeType)) {
            handleApkDownload(url, userAgent, contentDisposition);
            return;
        }

        // Check for storage permission for regular downloads
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {

                // Store download info for later use
                getSharedPreferences("pending_download", MODE_PRIVATE)
                        .edit()
                        .putString("url", url)
                        .putString("userAgent", userAgent)
                        .putString("contentDisposition", contentDisposition)
                        .putString("mimeType", mimeType)
                        .apply();

                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                        PERMISSION_REQUEST_WRITE_EXTERNAL_STORAGE);
                return;
            }
        }

        startDownload(url, userAgent, contentDisposition, mimeType);
    }

    private void handleApkDownload(String url, String userAgent, String contentDisposition) {
        try {
            // Generate filename
            String fileName = URLUtil.guessFileName(url, contentDisposition, "application/vnd.android.package-archive");

            // Create download request
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));

            // Set correct MIME type for APK
            request.setMimeType("application/vnd.android.package-archive");
            request.addRequestHeader("User-Agent", userAgent);

            // Get cookies from current domain
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null) {
                request.addRequestHeader("Cookie", cookies);
            }

            // Set download destination
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);

            // Set download visibility and behavior
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setVisibleInDownloadsUi(true);
            request.setTitle(fileName);
            request.setDescription("Downloading APK file");

            // Allow download on metered networks
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                request.setRequiresCharging(false);
                request.setAllowedOverMetered(true);
                request.setAllowedOverRoaming(true);
            }

            // Start download
            long downloadId = downloadManager.enqueue(request);

            Toast.makeText(this, "APK download started: " + fileName, Toast.LENGTH_LONG).show();
            Log.d(TAG, "APK download started with ID: " + downloadId + ", File: " + fileName);

        } catch (Exception e) {
            Log.e(TAG, "APK download failed", e);
            Toast.makeText(this, "APK download failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void installApk(Uri apkUri) {
        try {
            // Check if this is an update for the current app
            boolean isUpdate = isUpdateForCurrentApp(apkUri);

            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

            // For Android 7.0+ (API 24+), we need to use FileProvider
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }

            if (isUpdate) {
                Toast.makeText(this, "Update downloaded! Tap to install the new version.", Toast.LENGTH_LONG).show();
                // Show a dialog explaining the update process
                showUpdateDialog(apkUri);
            } else {
                startActivity(intent);
                Toast.makeText(this, "Opening APK installer", Toast.LENGTH_SHORT).show();
            }

        } catch (Exception e) {
            Log.e(TAG, "Failed to install APK", e);
            Toast.makeText(this, "Failed to install APK: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private boolean isUpdateForCurrentApp(Uri apkUri) {
        try {
            // Get current app package name
            String currentPackage = getPackageName();

            // Try to get package info from the APK
            android.content.pm.PackageInfo apkInfo = getPackageManager()
                    .getPackageArchiveInfo(apkUri.getPath(), android.content.pm.PackageManager.GET_ACTIVITIES);

            if (apkInfo != null) {
                return currentPackage.equals(apkInfo.packageName);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking if APK is update", e);
        }
        return false;
    }

    private void showUpdateDialog(Uri apkUri) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("App Update Available")
                .setMessage("A new version of the app has been downloaded. Would you like to install it now? The app will restart after installation.")
                .setPositiveButton("Install Now", (dialog, which) -> {
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    }

                    startActivity(intent);

                    // Show instructions for after installation
                    Toast.makeText(this, "After installation, please restart the app to complete the update.", Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Later", (dialog, which) -> {
                    Toast.makeText(this, "Update will be available in Downloads folder", Toast.LENGTH_SHORT).show();
                })
                .setCancelable(false)
                .show();
    }

    private void handleDataUrlDownload(String dataUrl, String contentDisposition, String mimeType) {
        Log.d(TAG, "Handling data URL download");

        try {
            // Parse data URL: data:mimeType;base64,data
            String[] parts = dataUrl.split(",");
            if (parts.length != 2) {
                throw new IllegalArgumentException("Invalid data URL format");
            }

            String header = parts[0];
            String data = parts[1];

            // Extract mime type if not provided
            String finalMimeType = mimeType;
            if (finalMimeType == null || finalMimeType.isEmpty()) {
                if (header.contains(":") && header.contains(";")) {
                    finalMimeType = header.substring(header.indexOf(":") + 1, header.indexOf(";"));
                } else {
                    finalMimeType = "application/octet-stream";
                }
            }

            // Generate filename
            String fileName = getFileNameFromDisposition(contentDisposition);
            if (fileName == null) {
                fileName = generateFileName(finalMimeType);
            }

            // Decode base64 and save
            byte[] decodedData;
            if (header.contains("base64")) {
                decodedData = Base64.decode(data, Base64.DEFAULT);
            } else {
                decodedData = data.getBytes();
            }
            saveFileToDownloads(decodedData, fileName, finalMimeType);

        } catch (Exception e) {
            Log.e(TAG, "Failed to handle data URL", e);
            Toast.makeText(this, "Failed to download file: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void saveFileToDownloads(byte[] data, String fileName, String mimeType) {
        try {
            File downloadsDir;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Android 10+ - use app-specific external storage
                downloadsDir = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "");
            } else {
                // Older versions - use public downloads directory
                downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            }

            if (!downloadsDir.exists()) {
                downloadsDir.mkdirs();
            }

            File file = new File(downloadsDir, fileName);

            // Ensure unique filename
            int counter = 1;
            String baseName;
            String extension;
            int lastDot = fileName.lastIndexOf('.');
            if (lastDot > 0) {
                baseName = fileName.substring(0, lastDot);
                extension = fileName.substring(lastDot);
            } else {
                baseName = fileName;
                extension = "";
            }

            while (file.exists()) {
                file = new File(downloadsDir, baseName + "(" + counter + ")" + extension);
                counter++;
            }

            FileOutputStream fos = new FileOutputStream(file);
            fos.write(data);
            fos.close();

            Toast.makeText(this, "File saved: " + file.getName(), Toast.LENGTH_LONG).show();
            Log.d(TAG, "File saved to: " + file.getAbsolutePath());

            // Notify media scanner about the new file
            Intent mediaScanIntent = new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE);
            mediaScanIntent.setData(Uri.fromFile(file));
            sendBroadcast(mediaScanIntent);

        } catch (IOException e) {
            Log.e(TAG, "Failed to save file", e);
            Toast.makeText(this, "Failed to save file: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private String getFileNameFromDisposition(String contentDisposition) {
        if (contentDisposition == null) return null;

        String[] parts = contentDisposition.split(";");
        for (String part : parts) {
            String trimmedPart = part.trim();
            if (trimmedPart.startsWith("filename=")) {
                String fileName = trimmedPart.substring(9);
                if (fileName.startsWith("\"") && fileName.endsWith("\"")) {
                    fileName = fileName.substring(1, fileName.length() - 1);
                }
                return fileName;
            }
        }
        return null;
    }

    private String generateFileName(String mimeType) {
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
        String extension = getExtensionFromMimeType(mimeType);
        return "download_" + timestamp + extension;
    }

    private String getExtensionFromMimeType(String mimeType) {
        if (mimeType == null) return ".bin";

        switch (mimeType.toLowerCase()) {
            case "application/pdf": return ".pdf";
            case "image/jpeg": return ".jpg";
            case "image/png": return ".png";
            case "image/gif": return ".gif";
            case "text/plain": return ".txt";
            case "application/zip": return ".zip";
            case "application/msword": return ".doc";
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document": return ".docx";
            case "application/vnd.ms-excel": return ".xls";
            case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet": return ".xlsx";
            case "video/mp4": return ".mp4";
            case "audio/mpeg": return ".mp3";
            case "application/vnd.android.package-archive": return ".apk";
            default: return ".bin";
        }
    }

    private void startDownload(String url, String userAgent, String contentDisposition, String mimeType) {
        try {
            // Generate filename
            String fileName = URLUtil.guessFileName(url, contentDisposition, mimeType);

            // Create download request
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));

            // Set request properties
            request.setMimeType(mimeType);
            request.addRequestHeader("User-Agent", userAgent);

            // Get cookies from current domain
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null) {
                request.addRequestHeader("Cookie", cookies);
            }

            // Set download destination
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);

            // Set download visibility and behavior
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setVisibleInDownloadsUi(true);
            request.setTitle(fileName);
            request.setDescription("Downloading file from " + Uri.parse(url).getHost());

            // Allow download on metered networks
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                request.setRequiresCharging(false);
                request.setAllowedOverMetered(true);
                request.setAllowedOverRoaming(true);
            }

            // Start download
            long downloadId = downloadManager.enqueue(request);

            Toast.makeText(this, "Download started: " + fileName, Toast.LENGTH_LONG).show();
            Log.d(TAG, "Download started with ID: " + downloadId + ", File: " + fileName);

        } catch (Exception e) {
            Log.e(TAG, "Download failed", e);
            Toast.makeText(this, "Download failed: " + e.getMessage(), Toast.LENGTH_LONG).show();

            // Fallback: try to open in browser
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                Toast.makeText(this, "Opened in browser for download", Toast.LENGTH_SHORT).show();
            } catch (Exception ex) {
                Log.e(TAG, "Failed to open browser", ex);
                Toast.makeText(this, "Unable to download file", Toast.LENGTH_SHORT).show();
            }
        }
    }

    // File upload handling methods
    private void openFileSelector() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");

        // Allow multiple file types including CSV
        String[] mimeTypes = {
                "image/*",
                "application/pdf",
                "application/msword",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.ms-excel",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "text/plain",
                "text/csv",
                "application/csv",
                "text/comma-separated-values",
                "video/*",
                "audio/*"
        };
        intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);

        try {
            startActivityForResult(Intent.createChooser(intent, "Choose File"), FILE_CHOOSER_REQUEST_CODE);
        } catch (android.content.ActivityNotFoundException ex) {
            Toast.makeText(this, "Please install a File Manager.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == PERMISSION_REQUEST_WRITE_EXTERNAL_STORAGE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Permission granted, start the pending download
                android.content.SharedPreferences prefs = getSharedPreferences("pending_download", MODE_PRIVATE);
                String url = prefs.getString("url", null);
                String userAgent = prefs.getString("userAgent", null);
                String contentDisposition = prefs.getString("contentDisposition", null);
                String mimeType = prefs.getString("mimeType", null);

                if (url != null) {
                    startDownload(url, userAgent, contentDisposition, mimeType);
                    // Clear pending download
                    prefs.edit().clear().apply();
                }
            } else {
                Toast.makeText(this, "Storage permission required for downloads", Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == PERMISSION_REQUEST_READ_EXTERNAL_STORAGE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openFileSelector();
            } else {
                Toast.makeText(this, "File access permission required for uploads", Toast.LENGTH_LONG).show();
                // Still try to open file selector as some devices might work without explicit permission
                openFileSelector();
            }
        }
    }

    private void setupWebViewClient() {
        main.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrlLoading(url);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    return handleUrlLoading(request.getUrl().toString());
                }
                return false;
            }

            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                showErrorView();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    showErrorView();
                }
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse errorResponse) {
                if (request.isForMainFrame()) {
                    // Check for 404, 500 etc if strict, but maybe just let it show?
                    // Usually users prefer seeing the site's 404.
                    // But if it's a connection refused or timeout, onReceivedError catches it.
                    // We will only block true network errors via onReceivedError.
                    // Uncomment below if you want to block HTTP errors too:
                    // showErrorView();
                }
            }

            @Override
            public void onPageCommitVisible(WebView view, String url) {
                // Show the WebView and hide the loading overlay as soon as DOM is ready
                loadingOverlay.setVisibility(View.GONE);
                view.animate().alpha(1f).setDuration(500).start();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                // Fade in WebView and hide loading overlay
                view.animate().alpha(1f).setDuration(500).withEndAction(() -> {
                    loadingOverlay.setVisibility(View.GONE);
                }).start();
            }

            private boolean handleUrlLoading(String url) {
                // Check if it's a direct file download URL
                if (isDownloadableFile(url)) {
                    // Let the download listener handle it
                    return false;
                }

                if (isYouTubeUrl(url)) {
                    openYouTube(url);
                    return true;
                }
                return false;
            }

            private boolean isDownloadableFile(String url) {
                if (url == null) return false;

                String lowerUrl = url.toLowerCase();
                return lowerUrl.endsWith(".pdf") || lowerUrl.endsWith(".doc") || lowerUrl.endsWith(".docx") ||
                        lowerUrl.endsWith(".xls") || lowerUrl.endsWith(".xlsx") || lowerUrl.endsWith(".ppt") ||
                        lowerUrl.endsWith(".pptx") || lowerUrl.endsWith(".zip") || lowerUrl.endsWith(".rar") ||
                        lowerUrl.endsWith(".apk") || lowerUrl.endsWith(".mp4") || lowerUrl.endsWith(".mp3") ||
                        lowerUrl.endsWith(".jpg") || lowerUrl.endsWith(".jpeg") || lowerUrl.endsWith(".png") ||
                        lowerUrl.endsWith(".gif") || lowerUrl.endsWith(".txt") || lowerUrl.contains("download") ||
                        lowerUrl.contains("application/vnd.android.package-archive");
            }

            private boolean isYouTubeUrl(String url) {
                return url != null && (url.contains("youtube.com") || url.contains("youtu.be"));
            }

            private void openYouTube(String url) {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                startActivity(intent);
            }
        });
    }

    private void setupWebChromeClient() {
        main.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        request.grant(request.getResources());
                    }
                });
            }

            // For file upload - Android 5.0+
            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> filePathCallback,
                                             FileChooserParams fileChooserParams) {
                Log.d(TAG, "onShowFileChooser called");

                if (mFilePathCallback != null) {
                    mFilePathCallback.onReceiveValue(null);
                }
                mFilePathCallback = filePathCallback;

                // Check for storage permission on older devices
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.READ_EXTERNAL_STORAGE)
                            != PackageManager.PERMISSION_GRANTED) {
                        ActivityCompat.requestPermissions(MainActivity.this,
                                new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                                PERMISSION_REQUEST_READ_EXTERNAL_STORAGE);
                        return true;
                    }
                }

                openFileSelector();
                return true;
            }

            // For file upload - Android 4.1-4.4
            public void openFileChooser(ValueCallback<Uri> uploadMsg, String acceptType, String capture) {
                Log.d(TAG, "openFileChooser called (4.1-4.4)");
                mUploadMessage = uploadMsg;

                // Check permission for older Android versions
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.READ_EXTERNAL_STORAGE)
                            != PackageManager.PERMISSION_GRANTED) {
                        ActivityCompat.requestPermissions(MainActivity.this,
                                new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                                PERMISSION_REQUEST_READ_EXTERNAL_STORAGE);
                        return;
                    }
                }

                openFileSelector();
            }

            // For file upload - Android 3.0+
            public void openFileChooser(ValueCallback<Uri> uploadMsg, String acceptType) {
                Log.d(TAG, "openFileChooser called (3.0+)");
                mUploadMessage = uploadMsg;
                openFileSelector();
            }

            // For file upload - Android 3.0
            public void openFileChooser(ValueCallback<Uri> uploadMsg) {
                Log.d(TAG, "openFileChooser called (3.0)");
                mUploadMessage = uploadMsg;
                openFileSelector();
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                WebView.HitTestResult result = view.getHitTestResult();
                String url = null;
                if (result != null) url = result.getExtra();

                // Fallback: try to get URL from the message if result is null
                if (url == null && resultMsg != null && resultMsg.obj instanceof WebView.WebViewTransport) {
                    WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                    WebView tempWebView = new WebView(MainActivity.this);
                    tempWebView.setWebViewClient(new WebViewClient() {
                        @Override
                        public boolean shouldOverrideUrlLoading(WebView view, String url) {
                            if (url.contains("youtube.com") || url.contains("youtu.be")) {
                                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                                startActivity(intent);
                                return true;
                            }
                            if (url.contains("video-viewer.html")) {
                                Intent intent = new Intent(MainActivity.this, VideoViewerActivity.class);
                                intent.putExtra("url", url);
                                startActivity(intent);
                                return true;
                            }
                            // For all other links, open in the main WebView
                            main.loadUrl(url);
                            return true;
                        }
                    });
                    transport.setWebView(tempWebView);
                    resultMsg.sendToTarget();
                    return true;
                }

                if (url != null) {
                    if (url.contains("youtube.com") || url.contains("youtu.be")) {
                        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                        startActivity(intent);
                        return true;
                    }
                    if (url.contains("video-viewer.html")) {
                        String token = CookieManager.getInstance().getCookie("https://api.jdcelearn.com/");
                        if (token != null && !token.isEmpty()) {
                            Uri uri = Uri.parse(url);
                            Uri.Builder builder = uri.buildUpon();
                            builder.appendQueryParameter("token", token);
                            url = builder.build().toString();
                        }
                        Intent intent = new Intent(MainActivity.this, VideoViewerActivity.class);
                        intent.putExtra("url", url);
                        startActivity(intent);
                        return true;
                    }
                    // For all other links, open in the main WebView
                    main.loadUrl(url);
                    return true;
                }
                return false;
            }
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (mCustomView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                mCustomView = view;
                mOriginalSystemUiVisibility = getWindow().getDecorView().getSystemUiVisibility();

                mFullscreenContainer = new FrameLayout(MainActivity.this);
                mFullscreenContainer.addView(mCustomView, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

                ((FrameLayout) getWindow().getDecorView()).addView(mFullscreenContainer,
                        new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT));
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
                mCustomViewCallback = callback;

                // Force landscape orientation in fullscreen
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
            }

            @Override
            public void onHideCustomView() {
                if (mCustomView == null) return;
                ((FrameLayout) getWindow().getDecorView()).removeView(mFullscreenContainer);
                mCustomView = null;
                getWindow().getDecorView().setSystemUiVisibility(mOriginalSystemUiVisibility);
                if (mCustomViewCallback != null) mCustomViewCallback.onCustomViewHidden();

                // Revert to default orientation
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (downloadCompleteReceiver != null) {
            try {
                unregisterReceiver(downloadCompleteReceiver);
            } catch (IllegalArgumentException e) {
                // Receiver was not registered
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Check if app was updated and needs restart
        checkForAppUpdate();
    }

    private void checkForAppUpdate() {
        // This method can be used to check if the app was updated
        // and prompt user to restart if needed
        android.content.SharedPreferences prefs = getSharedPreferences("app_update", MODE_PRIVATE);
        boolean updateInstalled = prefs.getBoolean("update_installed", false);

        if (updateInstalled) {
            // Clear the flag
            prefs.edit().putBoolean("update_installed", false).apply();

            // Show restart dialog
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Update Complete")
                    .setMessage("The app has been updated successfully. A restart is recommended to ensure all changes take effect.")
                    .setPositiveButton("Restart Now", (dialog, which) -> {
                        restartApp();
                    })
                    .setNegativeButton("Later", null)
                    .show();
        }
    }

    private void restartApp() {
        Intent intent = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        }
    }

    @Override
    public void onBackPressed() {
        if (mCustomView != null) {
            if (mCustomViewCallback != null) {
                mCustomViewCallback.onCustomViewHidden();
            }
        } else if (main.canGoBack()) {
            main.goBack();
        } else {
            super.onBackPressed();
        }
    }
}