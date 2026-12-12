package com.sastudio.app;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.webkit.WebViewAssetLoader;

import java.io.File;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_FILE = 1001;
    private static final int REQ_CAMERA = 1002;

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private WebChromeClient.FileChooserParams lastParams;
    private Uri cameraUri;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setDatabaseEnabled(true);
        web.getSettings().setSupportZoom(false);
        web.getSettings().setTextZoom(100);
        web.getSettings().setUserAgentString(web.getSettings().getUserAgentString() + " SAStudioApp/1.0");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return routeNavigation(request.getUrl(), request.isForMainFrame());
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return routeNavigation(Uri.parse(url), true);
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) {
                    fileCallback.onReceiveValue(null);
                }
                fileCallback = callback;
                lastParams = params;
                cameraUri = null;

                if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.CAMERA)
                        == PackageManager.PERMISSION_GRANTED) {
                    openChooser(true);
                } else {
                    ActivityCompat.requestPermissions(MainActivity.this,
                            new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
                }
                return true;
            }
        });

        setContentView(web);
        web.loadUrl("https://aadilahmad14154-oss.github.io/sa-studio/");
    }

    private boolean routeNavigation(Uri uri, boolean mainFrame) {
        String scheme = uri.getScheme();
        if (scheme == null) return true;
        scheme = scheme.toLowerCase(Locale.ROOT);
        boolean webLink = "https".equals(scheme) || "http".equals(scheme);
        boolean whatsAppLink = webLink && "wa.me".equalsIgnoreCase(uri.getHost());
        if (webLink && !whatsAppLink) return false;
        if (!mainFrame) return true;

        Uri target = uri.normalizeScheme();
        switch (scheme) {
            case "tel":
                openExternal(new Intent(Intent.ACTION_DIAL, target), "No phone app is available.");
                break;
            case "sms":
            case "smsto":
            case "mailto":
                openExternal(new Intent(Intent.ACTION_SENDTO, target), "No app can open this link.");
                break;
            case "upi":
                openExternal(new Intent(Intent.ACTION_VIEW, target).addCategory(Intent.CATEGORY_BROWSABLE),
                        "No UPI app is available.");
                break;
            case "whatsapp":
                openExternal(new Intent(Intent.ACTION_VIEW, target).addCategory(Intent.CATEGORY_BROWSABLE),
                        "WhatsApp is not available on this device.");
                break;
            case "https":
            case "http":
                // Send the same number and draft to WhatsApp without letting its redirect enter the WebView.
                String path = uri.getPath();
                String phone = path == null ? "" : path.replaceFirst("^/", "");
                if (phone.isEmpty() || phone.matches("[0-9]{7,15}")) {
                    Uri.Builder draft = Uri.parse("whatsapp://send").buildUpon();
                    if (!phone.isEmpty()) draft.appendQueryParameter("phone", phone);
                    String text = uri.getQueryParameter("text");
                    if (text != null) draft.appendQueryParameter("text", text);
                    if (openExternal(new Intent(Intent.ACTION_VIEW, draft.build())
                            .addCategory(Intent.CATEGORY_BROWSABLE), null)) break;
                }
                openExternal(new Intent(Intent.ACTION_VIEW, target).addCategory(Intent.CATEGORY_BROWSABLE),
                        "No browser is available to open WhatsApp.");
                break;
            default:
                // Do not open arbitrary schemes or parse externally supplied intent: URLs.
                break;
        }
        return true;
    }

    private boolean openExternal(Intent intent, String unavailableMessage) {
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            if (unavailableMessage != null) {
                Toast.makeText(this, unavailableMessage, Toast.LENGTH_SHORT).show();
            }
            return false;
        }
    }

    private void openChooser(boolean withCamera) {
        Intent content;
        try {
            content = lastParams != null ? lastParams.createIntent()
                    : new Intent(Intent.ACTION_GET_CONTENT).setType("image/*");
        } catch (Exception e) {
            content = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*");
        }
        content.addCategory(Intent.CATEGORY_OPENABLE);

        Intent capture = null;
        if (withCamera) {
            try {
                File dir = new File(getCacheDir(), "photos");
                if (!dir.exists()) dir.mkdirs();
                File f = File.createTempFile("sa_photo_", ".jpg", dir);
                cameraUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f);
                capture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                capture.putExtra(MediaStore.EXTRA_OUTPUT, cameraUri);
                capture.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception e) {
                capture = null;
                cameraUri = null;
            }
        }

        Intent chooser = Intent.createChooser(content, "Add photo");
        if (capture != null) {
            chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{capture});
        }
        startActivityForResult(chooser, REQ_FILE);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQ_CAMERA) return;
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        if (granted) {
            openChooser(true);
        } else {
            Toast.makeText(this, "Camera is off for this app - you can still pick a photo from the gallery",
                    Toast.LENGTH_LONG).show();
            jsToast("Camera is off - pick from gallery, or allow Camera in Settings > Apps > SA Studio");
            openChooser(false);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQ_FILE) {
            super.onActivityResult(requestCode, resultCode, data);
            return;
        }
        Uri[] result = null;
        if (resultCode == RESULT_OK) {
            if (data != null && data.getData() != null) {
                result = new Uri[]{data.getData()};
            } else if (cameraUri != null) {
                result = new Uri[]{cameraUri};
            }
        }
        if (fileCallback != null) {
            fileCallback.onReceiveValue(result);
            fileCallback = null;
        }
        cameraUri = null;
    }

    private void jsToast(final String msg) {
        if (web == null) return;
        String safe = msg.replace("'", "\\'");
        web.post(new Runnable() {
            @Override
            public void run() {
                web.evaluateJavascript("try{toast('" + safe + "')}catch(e){}", null);
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (web == null) {
            finish();
            return;
        }
        // Let the web app decide: it closes a sheet, steps back one screen,
        // and only reports "not handled" when it is already at the Home root.
        web.evaluateJavascript(
                "(function(){try{return (window.SAHandleBack&&window.SAHandleBack())?'1':'0'}catch(e){return '0'}})()",
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        if (value == null || !value.contains("1")) {
                            finish();
                        }
                    }
                });
    }
}
