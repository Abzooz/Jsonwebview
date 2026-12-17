package com.lottie.gallery;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * جسر بين صفحة HTML (WebView) ونظام أندرويد.
 * كل طريقة تُستدعى مباشرة من JavaScript عبر AndroidApp.<method>(...).
 */
public class AndroidBridge {

    private static final int REQ_PICK_FOLDER = 1001;
    private static final int REQ_COPY_FOLDER = 1002;
    private static final int REQ_PICK_SAVE = 1003;
    private static final int REQ_WRITE_PICKER = 1004;

    private final Activity activity;
    private final WebView webView;

    private int pendingId = -1;
    private String pendingAction = null;
    private List<String> pendingUris = null;
    private String pendingName = null;
    private String pendingContent = null;

    public AndroidBridge(Activity activity, WebView webView) {
        this.activity = activity;
        this.webView = webView;
    }

    /* ---------- واجهة JavaScript ---------- */

    @JavascriptInterface
    public boolean isNativeApp() {
        return true;
    }

    // Compatibility marker: the HTML checks AndroidApp.call() before using the native bridge.
    // Actual native operations continue to use the methods below.
    @JavascriptInterface
    public void call() {
        // Intentionally empty.
    }

    @JavascriptInterface
    public void pickFolder(int cbId) {
        pendingId = cbId;
        pendingAction = "pickFolder";
        pendingUris = null;
        pendingName = null;
        pendingContent = null;
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                activity.startActivityForResult(intent, REQ_PICK_FOLDER);
            }
        });
    }

    @JavascriptInterface
    public void listTree(String uriStr, int cbId) {
        try {
            JSONObject payload = listTreePayload(Uri.parse(uriStr));
            deliver(cbId, true, JSONObject.quote(payload.toString()));
        } catch (Exception e) {
            deliver(cbId, false, quoteSafe(e.getMessage()));
        }
    }

    @JavascriptInterface
    public void readText(String uriStr, int cbId) {
        try {
            String text = readText(Uri.parse(uriStr));
            deliver(cbId, true, JSONObject.quote(text));
        } catch (Exception e) {
            deliver(cbId, false, quoteSafe(e.getMessage()));
        }
    }

    @JavascriptInterface
    public void writeText(String uriStr, String content, int cbId) {
        try {
            writeText(Uri.parse(uriStr), content);
            deliver(cbId, true, "{\"ok\":true}");
        } catch (Exception e) {
            deliver(cbId, false, quoteSafe(e.getMessage()));
        }
    }

    @JavascriptInterface
    public void deleteFiles(String urisJSON, int cbId) {
        try {
            JSONArray arr = new JSONArray(urisJSON);
            int count = 0;
            for (int i = 0; i < arr.length(); i++) {
                try {
                    if (DocumentsContract.deleteDocument(
                            activity.getContentResolver(), Uri.parse(arr.getString(i)))) {
                        count++;
                    }
                } catch (Exception ignored) {}
            }
            JSONObject o = new JSONObject();
            o.put("count", count);
            deliver(cbId, true, JSONObject.quote(o.toString()));
        } catch (Exception e) {
            deliver(cbId, false, quoteSafe(e.getMessage()));
        }
    }

    @JavascriptInterface
    public void copyToFolder(String urisJSON, int cbId) {
        try {
            JSONArray arr = new JSONArray(urisJSON);
            List<String> uris = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) uris.add(arr.getString(i));
            pendingId = cbId;
            pendingAction = "copyToFolder";
            pendingUris = uris;
            activity.runOnUiThread(new Runnable() {
                @Override public void run() {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                    activity.startActivityForResult(intent, REQ_COPY_FOLDER);
                }
            });
        } catch (Exception e) {
            deliver(cbId, false, quoteSafe(e.getMessage()));
        }
    }

    @JavascriptInterface
    public void shareFiles(String urisJSON, int cbId) {
        try {
            JSONArray arr = new JSONArray(urisJSON);
            List<Uri> uris = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) uris.add(Uri.parse(arr.getString(i)));
            shareUris(uris);
            deliver(cbId, true, "{\"ok\":true}");
        } catch (Exception e) {
            deliver(cbId, false, quoteSafe(e.getMessage()));
        }
    }

    @JavascriptInterface
    public void shareTextFile(String name, String content, int cbId) {
        try {
            Uri uri = writeCacheFile(name == null ? "edited.json" : name, content);
            shareUris(singleton(uri));
            deliver(cbId, true, "{\"ok\":true}");
        } catch (Exception e) {
            deliver(cbId, false, quoteSafe(e.getMessage()));
        }
    }

    @JavascriptInterface
    public void pickSaveFolder(int cbId) {
        pendingId = cbId;
        pendingAction = "pickSaveFolder";
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                activity.startActivityForResult(intent, REQ_PICK_SAVE);
            }
        });
    }

    @JavascriptInterface
    public void writeToFolder(String folderUri, String name, String content, int cbId) {
        try {
            String finalName = writeNewFile(Uri.parse(folderUri), name, content);
            JSONObject o = new JSONObject();
            o.put("name", finalName);
            deliver(cbId, true, JSONObject.quote(o.toString()));
        } catch (Exception e) {
            deliver(cbId, false, quoteSafe(e.getMessage()));
        }
    }

    @JavascriptInterface
    public void writeToFolderPicker(String name, String content, int cbId) {
        pendingId = cbId;
        pendingAction = "writeToFolderPicker";
        pendingName = name;
        pendingContent = content;
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                activity.startActivityForResult(intent, REQ_WRITE_PICKER);
            }
        });
    }

    @JavascriptInterface
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (pendingId == -1) return;
        int id = pendingId;
        String action = pendingAction;
        List<String> uris = pendingUris;
        String name = pendingName;
        String content = pendingContent;
        pendingId = -1;
        pendingAction = null;
        pendingUris = null;
        pendingName = null;
        pendingContent = null;

        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            deliver(id, false, quoteSafe("cancelled"));
            return;
        }
        try {
            Uri treeUri = data.getData();
            takePersist(treeUri);
            if ("pickFolder".equals(action)) {
                JSONObject payload = listTreePayload(treeUri);
                deliver(id, true, JSONObject.quote(payload.toString()));
            } else if ("copyToFolder".equals(action)) {
                int count = copyUrisToTree(uris, treeUri);
                JSONObject o = new JSONObject();
                o.put("count", count);
                deliver(id, true, JSONObject.quote(o.toString()));
            } else if ("pickSaveFolder".equals(action)) {
                JSONObject o = new JSONObject();
                o.put("uri", treeUri.toString());
                o.put("name", treeName(treeUri));
                deliver(id, true, JSONObject.quote(o.toString()));
            } else if ("writeToFolderPicker".equals(action)) {
                String finalName = writeNewFile(treeUri, name, content);
                JSONObject o = new JSONObject();
                o.put("name", finalName);
                deliver(id, true, JSONObject.quote(o.toString()));
            }
        } catch (Exception e) {
            deliver(id, false, quoteSafe(e.getMessage()));
        }
    }

    /* ---------- نتيجة استدعاء أصلي تعود للصفحة ---------- */

    private void deliver(final int id, final boolean ok, final String payloadLiteral) {
        webView.post(new Runnable() {
            @Override public void run() {
                String js = "window.__nativeResult(" + id + "," + (ok ? "true" : "false")
                        + "," + payloadLiteral + ")";
                webView.evaluateJavascript(js, null);
            }
        });
    }

    /* ---------- اختيار مجلد ----------
     */

    private void takePersist(Uri treeUri) {
        try {
            activity.getContentResolver().takePersistableUriPermission(treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Exception ignored) {}
    }

    private JSONObject listTreePayload(Uri treeUri) throws Exception {
        JSONObject payload = new JSONObject();
        payload.put("uri", treeUri.toString());
        payload.put("name", treeName(treeUri));
        JSONArray files = new JSONArray();
        walk(treeUri, DocumentsContract.getTreeDocumentId(treeUri), "", files);
        payload.put("files", files);
        return payload;
    }

    private void walk(Uri treeUri, String parentDocId, String prefix, JSONArray out) throws Exception {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId);
        Cursor c = activity.getContentResolver().query(children, null, null, null, null);
        if (c == null) return;
        try {
            int iId = c.getColumnIndexOrThrow(Document.COLUMN_DOCUMENT_ID);
            int iName = c.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME);
            int iMime = c.getColumnIndexOrThrow(Document.COLUMN_MIME_TYPE);
            int iSize = c.getColumnIndex(Document.COLUMN_SIZE);
            int iMod = c.getColumnIndex(Document.COLUMN_LAST_MODIFIED);
            while (c.moveToNext()) {
                String docId = c.getString(iId);
                String name = c.getString(iName);
                String mime = c.getString(iMime);
                if (name == null || docId == null) continue;
                String rel = prefix.isEmpty() ? name : prefix + "/" + name;
                Uri docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId);
                if (Document.MIME_TYPE_DIR.equals(mime)) {
                    walk(treeUri, docId, rel, out);
                } else if (name.toLowerCase(Locale.US).endsWith(".json")) {
                    JSONObject o = new JSONObject();
                    o.put("name", name);
                    o.put("relPath", rel);
                    o.put("uri", docUri.toString());
                    o.put("size", iSize >= 0 ? c.getLong(iSize) : 0L);
                    o.put("modified", iMod >= 0 ? c.getLong(iMod) : 0L);
                    out.put(o);
                }
            }
        } finally {
            c.close();
        }
    }

    private String treeName(Uri treeUri) {
        String docId = DocumentsContract.getTreeDocumentId(treeUri);
        int slash = docId.lastIndexOf('/');
        String last = slash >= 0 ? docId.substring(slash + 1) : docId;
        try {
            return URLDecoder.decode(last, "UTF-8");
        } catch (Exception e) {
            return last;
        }
    }

    /* ---------- قراءة وكتابة ---------- */

    private String readText(Uri uri) throws Exception {
        InputStream in = activity.getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("cannot open input");
        try {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int n;
            while ((n = in.read(chunk)) != -1) buf.write(chunk, 0, n);
            return new String(buf.toByteArray(), "UTF-8");
        } finally {
            in.close();
        }
    }

    private void writeText(Uri uri, String content) throws Exception {
        OutputStream out = activity.getContentResolver().openOutputStream(uri, "wt");
        if (out == null) throw new Exception("cannot open output");
        try {
            out.write(content.getBytes("UTF-8"));
            out.flush();
        } finally {
            out.close();
        }
    }

    private String queryDisplayName(Uri uri) {
        Cursor c = null;
        try {
            c = activity.getContentResolver().query(uri,
                    new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0) return c.getString(i);
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return null;
    }

    private Set<String> childNames(Uri treeUri, String parentDocId) throws Exception {
        Set<String> names = new HashSet<>();
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId);
        Cursor c = activity.getContentResolver().query(children,
                new String[]{Document.COLUMN_DISPLAY_NAME}, null, null, null);
        if (c == null) return names;
        try {
            int i = c.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME);
            while (c.moveToNext()) {
                String n = c.getString(i);
                if (n != null) names.add(n);
            }
        } finally {
            c.close();
        }
        return names;
    }

    private String uniqueName(Set<String> existing, String name) {
        if (!existing.contains(name)) return name;
        String base = name, ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) { base = name.substring(0, dot); ext = name.substring(dot); }
        int n = 1;
        String candidate;
        do {
            candidate = base + " (" + n + ")" + ext;
            n++;
        } while (existing.contains(candidate));
        return candidate;
    }

    private int copyUrisToTree(List<String> uris, Uri destTree) throws Exception {
        if (uris == null || uris.isEmpty()) return 0;
        String destDocId = DocumentsContract.getTreeDocumentId(destTree);
        Uri destParent = DocumentsContract.buildDocumentUriUsingTree(destTree, destDocId);
        Set<String> existing = childNames(destTree, destDocId);
        int count = 0;
        for (String u : uris) {
            Uri src = Uri.parse(u);
            String name = queryDisplayName(src);
            if (name == null) name = "file.json";
            String finalName = uniqueName(existing, name);
            existing.add(finalName);
            Uri created = DocumentsContract.createDocument(
                    activity.getContentResolver(), destParent, "application/json", finalName);
            if (created == null) continue;
            InputStream in = activity.getContentResolver().openInputStream(src);
            OutputStream out = activity.getContentResolver().openOutputStream(created, "wt");
            if (in == null || out == null) {
                if (in != null) in.close();
                if (out != null) out.close();
                continue;
            }
            try {
                byte[] chunk = new byte[8192];
                int n;
                while ((n = in.read(chunk)) != -1) out.write(chunk, 0, n);
                out.flush();
                count++;
            } finally {
                in.close();
                out.close();
            }
        }
        return count;
    }

    private String writeNewFile(Uri destTree, String name, String content) throws Exception {
        String destDocId = DocumentsContract.getTreeDocumentId(destTree);
        Uri destParent = DocumentsContract.buildDocumentUriUsingTree(destTree, destDocId);
        Set<String> existing = childNames(destTree, destDocId);
        String finalName = uniqueName(existing, name);
        Uri created = DocumentsContract.createDocument(
                activity.getContentResolver(), destParent, "application/json", finalName);
        if (created == null) throw new Exception("cannot create file");
        writeText(created, content);
        return finalName;
    }

    /* ---------- مشاركة ---------- */

    private List<Uri> singleton(Uri uri) {
        List<Uri> list = new ArrayList<>();
        list.add(uri);
        return list;
    }

    private Uri writeCacheFile(String name, String content) throws Exception {
        String safe = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (safe.isEmpty()) safe = "edited.json";
        File dir = new File(activity.getCacheDir(), "shared");
        if (!dir.exists()) dir.mkdirs();
        File file = new File(dir, safe);
        FileOutputStream out = new FileOutputStream(file);
        try {
            out.write(content.getBytes("UTF-8"));
            out.flush();
        } finally {
            out.close();
        }
        return Uri.parse("content://" + activity.getPackageName()
                + ".fileprovider/shared/" + Uri.encode(safe));
    }

    private void shareUris(final List<Uri> uris) {
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                Intent intent = uris.size() == 1
                        ? new Intent(Intent.ACTION_SEND)
                        : new Intent(Intent.ACTION_SEND_MULTIPLE);
                intent.setType("application/json");
                if (uris.size() == 1) {
                    intent.putExtra(Intent.EXTRA_STREAM, uris.get(0));
                } else {
                    intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<Uri>(uris));
                }
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                activity.startActivity(Intent.createChooser(intent, "مشاركة"));
            }
        });
    }

    /* ---------- أدوات ---------- */

    private String quoteSafe(String s) {
        if (s == null) return "null";
        return JSONObject.quote(s);
    }
}
