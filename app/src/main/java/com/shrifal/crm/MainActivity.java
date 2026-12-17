package com.shrifal.crm;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ContentProviderOperation;
import android.content.DialogInterface;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Environment;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.core.content.FileProvider;
import androidx.webkit.WebViewAssetLoader;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.FileOutputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {

    private WebView webView;
    private String pendingContacts;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        checkApkChange();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        webView = new WebView(this);
        setContentView(webView);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if ("appassets.androidplatform.net".equals(u.getHost()) && "/assets/index.html".equals(u.getPath())) {
                    File f = new File(getFilesDir(), "index.html");
                    if (f.exists() && f.length() > 20000) {
                        try {
                            return new WebResourceResponse("text/html", "utf-8", new FileInputStream(f));
                        } catch (Exception ignored) {
                        }
                    }
                }
                return loader.shouldInterceptRequest(u);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if ("appassets.androidplatform.net".equals(u.getHost())) {
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Exception ignored) {
                }
                return true;
            }
        });

        webView.addJavascriptInterface(new Bridge(), "Android");
        webView.loadUrl("https://appassets.androidplatform.net/assets/index.html");

        new Thread(new Runnable() {
            @Override
            public void run() {
                updateIndex();
            }
        }).start();
    }

    // If a new APK was installed, drop the downloaded copy so the newer built-in page is used.
    private void checkApkChange() {
        try {
            long vc = getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode();
            SharedPreferences sp = getSharedPreferences("upd", MODE_PRIVATE);
            if (sp.getLong("vc", -1) != vc) {
                new File(getFilesDir(), "index.html").delete();
                sp.edit().putLong("vc", vc).remove("hash").apply();
            }
        } catch (Exception ignored) {
        }
    }

    // Downloads the latest app page from GitHub Pages. It is used the next time the app opens.
    private void updateIndex() {
        try {
            URL url = new URL("https://shrifalnco-tech.github.io/shrifal-crm/index.html?t=" + System.currentTimeMillis());
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(15000);
            if (c.getResponseCode() != 200) {
                return;
            }
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
            }
            in.close();
            byte[] bytes = bo.toByteArray();
            String text = new String(bytes, "UTF-8");
            if (bytes.length < 20000 || !text.contains("Shrifal & Co. CRM") || !text.contains("</html>")) {
                return;
            }
            File tmp = new File(getFilesDir(), "index.tmp");
            FileOutputStream fo = new FileOutputStream(tmp);
            fo.write(bytes);
            fo.close();
            File dest = new File(getFilesDir(), "index.html");
            dest.delete();
            if (!tmp.renameTo(dest)) {
                return;
            }
            SharedPreferences sp = getSharedPreferences("upd", MODE_PRIVATE);
            String h = String.valueOf(Arrays.hashCode(bytes));
            String old = sp.getString("hash", null);
            sp.edit().putString("hash", h).apply();
            if (old != null && !old.equals(h)) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        webView.evaluateJavascript("if(window.toast)toast('App update ready. Close and open the app again.')", null);
                    }
                });
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    private String whatsappPackage() {
        String[] pkgs = {"com.whatsapp.w4b", "com.whatsapp"};
        for (String p : pkgs) {
            try {
                getPackageManager().getPackageInfo(p, 0);
                return p;
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private void js(final String code) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (webView != null) {
                    webView.evaluateJavascript(code, null);
                }
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 2) {
            boolean ok = grantResults.length >= 2
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED
                    && grantResults[1] == PackageManager.PERMISSION_GRANTED;
            String json = pendingContacts;
            pendingContacts = null;
            if (ok && json != null) {
                saveContacts(json);
            } else {
                js("if(window.toast)toast('Contacts permission was not given.')");
            }
        }
    }

    private boolean contactExists(String phone) {
        Cursor c = null;
        try {
            Uri u = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode("+" + phone));
            c = getContentResolver().query(u, new String[]{ContactsContract.PhoneLookup._ID}, null, null, null);
            return c != null && c.moveToFirst();
        } catch (Exception e) {
            return false;
        } finally {
            if (c != null) {
                c.close();
            }
        }
    }

    private void saveContacts(final String json) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                int added = 0;
                int skipped = 0;
                try {
                    JSONArray a = new JSONArray(json);
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject o = a.getJSONObject(i);
                        String name = o.optString("n");
                        String phone = o.optString("p");
                        if (name.length() == 0 || phone.length() == 0) {
                            continue;
                        }
                        if (contactExists(phone)) {
                            skipped++;
                            continue;
                        }
                        ArrayList<ContentProviderOperation> ops = new ArrayList<ContentProviderOperation>();
                        ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                                .build());
                        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                                .withValue(ContactsContract.Data.MIMETYPE,
                                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                                .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
                                .build());
                        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                                .withValue(ContactsContract.Data.MIMETYPE,
                                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                                .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, "+" + phone)
                                .withValue(ContactsContract.CommonDataKinds.Phone.TYPE,
                                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
                                .build());
                        getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
                        added++;
                    }
                } catch (Exception ignored) {
                }
                js("if(window.toast)toast('Contacts: " + added + " saved, " + skipped + " already there.')");
            }
        }).start();
    }

    private class Bridge {

        @JavascriptInterface
        public String sendFile(String phone, String base64, String mime, String name, String text) {
            try {
                String pkg = whatsappPackage();
                if (pkg == null) {
                    return "WhatsApp is not installed on this phone.";
                }
                byte[] data = Base64.decode(base64, Base64.DEFAULT);
                File dir = new File(getCacheDir(), "shared");
                dir.mkdirs();
                File f = new File(dir, name.replaceAll("[^A-Za-z0-9._-]", "_"));
                FileOutputStream fos = new FileOutputStream(f);
                fos.write(data);
                fos.close();

                Uri uri = FileProvider.getUriForFile(MainActivity.this, getPackageName() + ".fileprovider", f);
                final Intent i = new Intent(Intent.ACTION_SEND);
                i.setType(mime);
                i.putExtra(Intent.EXTRA_STREAM, uri);
                i.putExtra(Intent.EXTRA_TEXT, text);
                i.putExtra("jid", phone + "@s.whatsapp.net");
                i.setPackage(pkg);
                i.setClipData(ClipData.newRawUri("receipt", uri));
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            startActivity(i);
                        } catch (Exception ignored) {
                        }
                    }
                });
                return "ok";
            } catch (Exception e) {
                return "Could not open WhatsApp: " + e.getMessage();
            }
        }

        @JavascriptInterface
        public String addContacts(String json) {
            try {
                if (checkSelfPermission(Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED
                        && checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
                    saveContacts(json);
                    return "started";
                }
                pendingContacts = json;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        requestPermissions(new String[]{Manifest.permission.READ_CONTACTS,
                                Manifest.permission.WRITE_CONTACTS}, 2);
                    }
                });
                return "permission";
            } catch (Exception e) {
                return "error";
            }
        }

        @JavascriptInterface
        public String biometricAvailable() {
            try {
                BiometricManager bm = getSystemService(BiometricManager.class);
                return (bm != null && bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS) ? "yes" : "no";
            } catch (Exception e) {
                return "no";
            }
        }

        @JavascriptInterface
        public void authenticate() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        BiometricPrompt prompt = new BiometricPrompt.Builder(MainActivity.this)
                                .setTitle("Admin panel")
                                .setSubtitle("Use your fingerprint")
                                .setNegativeButton("Use passcode", getMainExecutor(), new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        js("if(window.onBio)onBio('cancel')");
                                    }
                                })
                                .build();
                        prompt.authenticate(new CancellationSignal(), getMainExecutor(),
                                new BiometricPrompt.AuthenticationCallback() {
                                    @Override
                                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                                        js("if(window.onBio)onBio('ok')");
                                    }

                                    @Override
                                    public void onAuthenticationError(int errorCode, CharSequence errString) {
                                        js("if(window.onBio)onBio('error')");
                                    }
                                });
                    } catch (Exception e) {
                        js("if(window.onBio)onBio('error')");
                    }
                }
            });
        }

        @JavascriptInterface
        public String saveContact(String name, String phone) {
            try {
                final Intent i = new Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI);
                i.putExtra(ContactsContract.Intents.Insert.NAME, name);
                i.putExtra(ContactsContract.Intents.Insert.PHONE, "+" + phone);
                i.putExtra(ContactsContract.Intents.Insert.PHONE_TYPE,
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            startActivity(i);
                        } catch (Exception ignored) {
                        }
                    }
                });
                return "ok";
            } catch (Exception e) {
                return "error";
            }
        }

        @JavascriptInterface
        public String setReminders(String json, int hour, int on) {
            try {
                Reminders.save(MainActivity.this, json, hour, on == 1);
                return "ok";
            } catch (Exception e) {
                return "error";
            }
        }

        @JavascriptInterface
        public String testNotification() {
            try {
                Reminders.show(MainActivity.this, "Orders to chase · test",
                        "Due today: Hotel Sayaji (every 2 d)\nComing: Mess Anand Thu");
                return "ok";
            } catch (Exception e) {
                return "error";
            }
        }

        @JavascriptInterface
        public String resetUpdate() {
            try {
                new File(getFilesDir(), "index.html").delete();
                getSharedPreferences("upd", MODE_PRIVATE).edit().remove("hash").apply();
                return "ok";
            } catch (Exception e) {
                return "error";
            }
        }

        @JavascriptInterface
        public String saveFile(String base64, String name, String mime) {
            try {
                byte[] data = Base64.decode(base64, Base64.DEFAULT);
                ContentResolver cr = getContentResolver();
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                Uri collection;
                if (mime != null && mime.startsWith("image/")) {
                    v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Shrifal");
                    collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                } else {
                    v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                }
                Uri u = cr.insert(collection, v);
                if (u == null) {
                    return "Could not create the file.";
                }
                OutputStream os = cr.openOutputStream(u);
                os.write(data);
                os.close();
                return "ok";
            } catch (Exception e) {
                return "Could not save: " + e.getMessage();
            }
        }
    }
}
