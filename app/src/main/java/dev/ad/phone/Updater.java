package dev.ad.phone;

import android.app.*;
import android.content.*;
import android.content.pm.PackageInfo;
import android.graphics.*;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

final class Updater {
 static final String REPO = "Allen-Ajith8/AD-dial";
 static final String LATEST_API = "https://api.github.com/repos/" + REPO + "/releases/latest";
 static final String LATEST_WEB = "https://github.com/" + REPO + "/releases/latest";
 static final String OPEN_ACTION = "dev.ad.phone.OPEN_UPDATE";
 static final String CHANNEL = "updates";
 static final int NOTIF_ID = 40;
 static final long CHECK_INTERVAL_MS = 12L * 60 * 60 * 1000;
 static final ExecutorService worker = Executors.newSingleThreadExecutor();
 static final Handler main = new Handler(Looper.getMainLooper());
 static volatile boolean checking, downloading;
 static volatile String lastStatus = ""; // "", "up_to_date", "update", "error"
 static volatile String lastStatusText = "";

 record Release(String tag, String notes, String apkUrl, String assetName, long sizeBytes) {
  String cleanVersion() {
   return tag == null ? "" : tag.replaceFirst("^[vV]", "").trim();
  }
 }

 static SharedPreferences prefs(Context ctx) {
  return ctx.getSharedPreferences("updates", 0);
 }

 static File apkFile(Context ctx) {
  File dir = new File(ctx.getCacheDir(), "updates");
  if (!dir.exists()) dir.mkdirs();
  return new File(dir, "AD-Phone-update.apk");
 }

 static String currentVersion(Context ctx) {
  try {
   PackageInfo info = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
   return info.versionName == null ? "0.0.0" : info.versionName;
  } catch (Exception e) {
   return "0.0.0";
  }
 }

 static int compareVersions(String a, String b) {
  String[] pa = a.replaceFirst("^[vV]", "").split("[^0-9]+");
  String[] pb = b.replaceFirst("^[vV]", "").split("[^0-9]+");
  int len = Math.max(pa.length, pb.length);
  for (int i = 0; i < len; i++) {
   int va = i < pa.length && !pa[i].isEmpty() ? parseIntSafe(pa[i]) : 0;
   int vb = i < pb.length && !pb[i].isEmpty() ? parseIntSafe(pb[i]) : 0;
   if (va != vb) return Integer.compare(va, vb);
  }
  return 0;
 }

 private static int parseIntSafe(String s) {
  try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; }
 }

 static Release cached(Context ctx) {
  var sp = prefs(ctx);
  String tag = sp.getString("tag", "");
  String url = sp.getString("apkUrl", "");
  if (tag.isEmpty() || url.isEmpty()) return null;
  return new Release(tag, sp.getString("notes", ""), url,
    sp.getString("assetName", "AD-Phone.apk"), sp.getLong("sizeBytes", 0));
 }

 static boolean hasUpdate(Context ctx) {
  Release r = cached(ctx);
  return r != null && compareVersions(r.cleanVersion(), currentVersion(ctx)) > 0;
 }

 static boolean allowedHost(URL url) {
  if (!"https".equalsIgnoreCase(url.getProtocol())) return false;
  String h = url.getHost().toLowerCase(Locale.ROOT);
  return h.equals("api.github.com") || h.equals("github.com")
    || h.endsWith(".github.com") || h.endsWith(".githubusercontent.com");
 }

 private static HttpURLConnection open(String rawUrl, String accept) throws IOException {
  return open(rawUrl, accept, "GET");
 }

 private static HttpURLConnection open(String rawUrl, String accept, String method) throws IOException {
  String target = rawUrl;
  for (int redirects = 0; redirects < 6; redirects++) {
   URL url = new URL(target);
   if (!allowedHost(url)) throw new IOException("Blocked untrusted host: " + url.getHost());
   var conn = (HttpURLConnection) url.openConnection();
   conn.setRequestMethod(method);
   conn.setInstanceFollowRedirects(false);
   conn.setConnectTimeout(10000);
   conn.setReadTimeout(20000);
   conn.setRequestProperty("User-Agent", "AD-Phone-Updater");
   if (accept != null) conn.setRequestProperty("Accept", accept);
   int code = conn.getResponseCode();
   if (code >= 300 && code < 400) {
    String loc = conn.getHeaderField("Location");
    conn.disconnect();
    if (loc == null || loc.isEmpty()) throw new IOException("Empty redirect");
    target = loc;
    continue;
   }
   return conn;
  }
  throw new IOException("Too many redirects");
 }

 static void checkInBackground(Context ctx) {
  long last = prefs(ctx).getLong("checkedAt", 0);
  if (System.currentTimeMillis() - last < CHECK_INTERVAL_MS) return;
  check(ctx.getApplicationContext(), false, null);
 }

 private static Release fetchViaWebRedirect() throws IOException {
  URL url = new URL(LATEST_WEB);
  if (!allowedHost(url)) throw new IOException("Blocked untrusted host: " + url.getHost());
  var conn = (HttpURLConnection) url.openConnection();
  try {
   conn.setInstanceFollowRedirects(false);
   conn.setConnectTimeout(10000);
   conn.setReadTimeout(15000);
   conn.setRequestProperty("User-Agent", "AD-Phone-Updater");
   int code = conn.getResponseCode();
   if (code < 300 || code >= 400) throw new IOException("Unexpected HTTP " + code);
   String loc = conn.getHeaderField("Location");
   if (loc == null || !loc.contains("/releases/tag/")) throw new IOException("Missing release redirect");
   String tag = loc.substring(loc.indexOf("/releases/tag/") + 14);
   for (char sep : new char[]{'?', '#', '/'}) {
    int idx = tag.indexOf(sep);
    if (idx >= 0) tag = tag.substring(0, idx);
   }
   tag = tag.trim();
   if (tag.isEmpty()) throw new IOException("Empty release tag");
   String apkUrl = "https://github.com/" + REPO + "/releases/download/" + tag + "/AD-Phone.apk";
   long size = 0;
   try {
    var head = open(apkUrl, "application/octet-stream", "HEAD");
    try {
     long cl = head.getContentLengthLong();
     if (cl > 0) size = cl;
    } finally {
     head.disconnect();
    }
   } catch (Exception ignored) {}
   return new Release(tag, "Release " + tag + " is ready to download from GitHub.", apkUrl, "AD-Phone.apk", size);
  } finally {
   conn.disconnect();
  }
 }

 private static Release saveFallbackRelease(Context app, Release web) {
  Release prev = cached(app);
  boolean sameTag = prev != null && web.tag().equalsIgnoreCase(prev.tag());
  if (sameTag && prev.notes() != null && !prev.notes().isBlank()) {
   web = new Release(web.tag(), prev.notes(), web.apkUrl(), web.assetName(),
     web.sizeBytes() > 0 ? web.sizeBytes() : prev.sizeBytes());
  }
  var edit = prefs(app).edit()
    .putString("tag", web.tag())
    .putString("notes", web.notes())
    .putString("apkUrl", web.apkUrl())
    .putString("assetName", web.assetName())
    .putLong("sizeBytes", web.sizeBytes())
    .putLong("checkedAt", System.currentTimeMillis());
  if (!sameTag) edit.remove("etag");
  edit.apply();
  return web;
 }

 static void check(Context ctx, boolean manual, Runnable onDone) {
  if (checking) return;
  checking = true;
  Context app = ctx.getApplicationContext();
  worker.execute(() -> {
   String error = null;
   Release found = null;
   String etag = cached(app) != null ? prefs(app).getString("etag", "") : "";
   try {
    URL apiUrl = new URL(LATEST_API);
    if (!allowedHost(apiUrl)) throw new IOException("Blocked untrusted host");
    var conn = (HttpURLConnection) apiUrl.openConnection();
    conn.setInstanceFollowRedirects(false);
    conn.setConnectTimeout(10000);
    conn.setReadTimeout(20000);
    conn.setRequestProperty("User-Agent", "AD-Phone-Updater");
    conn.setRequestProperty("Accept", "application/vnd.github+json");
    if (!etag.isEmpty()) conn.setRequestProperty("If-None-Match", etag);
    try {
     int code = conn.getResponseCode();
     if (code == 304 && cached(app) != null) {
      found = cached(app);
      prefs(app).edit().putLong("checkedAt", System.currentTimeMillis()).apply();
     } else if (code == 404) {
      error = "No published releases yet.";
     } else if (code == 200) {
      String newEtag = conn.getHeaderField("ETag");
      String body;
      try (var in = conn.getInputStream()) {
       body = new String(in.readAllBytes(), StandardCharsets.UTF_8);
      }
      var json = new JSONObject(body);
      String tag = json.optString("tag_name", "").trim();
      String notes = json.optString("body", "").trim();
      JSONArray assets = json.optJSONArray("assets");
      String apkUrl = "", assetName = "AD-Phone.apk";
      long size = 0;
      if (assets != null) {
       for (int i = 0; i < assets.length(); i++) {
        JSONObject a = assets.getJSONObject(i);
        String name = a.optString("name", "");
        String dl = a.optString("browser_download_url", "");
        if (name.toLowerCase(Locale.ROOT).endsWith(".apk") && !dl.isEmpty()) {
         apkUrl = dl;
         assetName = name;
         size = a.optLong("size", 0);
         if (name.equalsIgnoreCase("AD-Phone.apk")) break;
        }
       }
      }
      if (!tag.isEmpty() && !apkUrl.isEmpty()) {
       found = new Release(tag, notes, apkUrl, assetName, size);
       var edit = prefs(app).edit()
         .putString("tag", tag)
         .putString("notes", notes)
         .putString("apkUrl", apkUrl)
         .putString("assetName", assetName)
         .putLong("sizeBytes", size)
         .putLong("checkedAt", System.currentTimeMillis());
       if (newEtag != null && !newEtag.isBlank()) edit.putString("etag", newEtag);
       edit.apply();
      } else {
       prefs(app).edit().putLong("checkedAt", System.currentTimeMillis()).apply();
       if (manual) error = "Latest release has no APK attached.";
      }
     } else {
      // Rate-limited (403/429) or transient API error: fall back to web redirect (no API rate limit).
      try {
       found = saveFallbackRelease(app, fetchViaWebRedirect());
      } catch (Exception webErr) {
       error = code == 403 || code == 429
         ? "GitHub rate-limited. Tap View Releases."
         : "GitHub returned HTTP " + code;
      }
     }
    } finally {
     conn.disconnect();
    }
   } catch (Exception e) {
    try {
     found = saveFallbackRelease(app, fetchViaWebRedirect());
    } catch (Exception webErr) {
     error = "Couldn’t reach GitHub.";
    }
   }

   checking = false;
   Release rel = found;
   String err = error;
   boolean isNewer = rel != null && compareVersions(rel.cleanVersion(), currentVersion(app)) > 0;
   if (err != null) {
    lastStatus = "error";
    lastStatusText = err;
   } else if (isNewer) {
    lastStatus = "update";
    lastStatusText = "Update available (" + rel.tag() + ")";
   } else {
    lastStatus = "up_to_date";
    lastStatusText = "✓ Up to date";
   }
   if (isNewer && !manual) {
    String notified = prefs(app).getString("notifiedTag", "");
    if (!rel.tag().equals(notified)) {
     notifyUpdate(app, rel);
     prefs(app).edit().putString("notifiedTag", rel.tag()).apply();
    }
   }
   main.post(() -> {
    if (manual && ctx instanceof Phone p && !p.isDestroyed()) {
     if (err != null) p.message(err);
     else if (isNewer) p.message("Update " + rel.tag() + " available");
     else p.message("You’re on the latest version");
    }
    if (onDone != null) onDone.run();
   });
  });
 }

 static void notifyUpdate(Context ctx, Release r) {
  var nm = ctx.getSystemService(NotificationManager.class);
  if (nm == null || !nm.areNotificationsEnabled()) return;
  if (nm.getNotificationChannel(CHANNEL) == null) {
   nm.createNotificationChannel(new NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT));
  }
  Intent open = new Intent(ctx, Phone.class).setAction(OPEN_ACTION)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
  var pi = PendingIntent.getActivity(ctx, NOTIF_ID, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
  var n = new Notification.Builder(ctx, CHANNEL)
    .setSmallIcon(android.R.drawable.stat_sys_download_done)
    .setContentTitle("AD Phone " + r.tag() + " available")
    .setContentText("Tap to download and install from GitHub")
    .setAutoCancel(true)
    .setContentIntent(pi)
    .build();
  try { nm.notify(NOTIF_ID, n); } catch (SecurityException ignored) {}
 }

 interface Progress {
  void onUpdate(long read, long total, String status);
  void onDone(String error);
 }

 static void downloadAndInstall(Phone p, Release r, Progress cb) {
  if (downloading) return;
  if (!p.getPackageManager().canRequestPackageInstalls()) {
   p.message("Allow “Install unknown apps” for AD Phone, then try again.");
   try {
    p.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
      Uri.parse("package:" + p.getPackageName())));
   } catch (ActivityNotFoundException ignored) {}
   cb.onDone("Permission needed to install updates.");
   return;
  }
  downloading = true;
  Context app = p.getApplicationContext();
  worker.execute(() -> {
   String error = null;
   File dest = apkFile(app);
   File temp = new File(dest.getParentFile(), "AD-Phone-update.tmp");
   try {
    var conn = open(r.apkUrl(), "application/octet-stream");
    try {
     int code = conn.getResponseCode();
     if (code != 200) throw new IOException("HTTP " + code);
     long total = conn.getContentLengthLong();
     if (total <= 0) total = r.sizeBytes();
     long readTotal = 0, lastPost = 0;
     try (var in = new BufferedInputStream(conn.getInputStream());
          var out = new BufferedOutputStream(new FileOutputStream(temp))) {
      byte[] buf = new byte[16384];
      int n;
      while ((n = in.read(buf)) != -1) {
       out.write(buf, 0, n);
       readTotal += n;
       long now = System.currentTimeMillis();
       if (now - lastPost > 120 || readTotal == total) {
        lastPost = now;
        long cr = readTotal, ct = total;
        main.post(() -> cb.onUpdate(cr, ct, formatProgress(cr, ct)));
       }
      }
      out.flush();
     }
     if (readTotal < 100000 || (r.sizeBytes() > 0 && readTotal != r.sizeBytes())) {
      throw new IOException("Incomplete download");
     }
     if (dest.exists()) dest.delete();
     if (!temp.renameTo(dest)) throw new IOException("Couldn’t save APK");
    } finally {
     conn.disconnect();
    }
   } catch (Exception e) {
    temp.delete();
    error = "Download failed: " + (e.getMessage() == null ? "network error" : e.getMessage());
   }
   downloading = false;
   String err = error;
   main.post(() -> {
    cb.onDone(err);
    if (err == null && !p.isDestroyed()) {
     install(p);
    }
   });
  });
 }

 static String formatProgress(long read, long total) {
  if (total > 0) {
   int pct = (int) Math.min(100, read * 100 / total);
   return String.format(Locale.US, "Downloading… %.1f / %.1f MB (%d%%)", read / 1048576f, total / 1048576f, pct);
  }
  return String.format(Locale.US, "Downloading… %.1f MB", read / 1048576f);
 }

 static void install(Phone p) {
  File file = apkFile(p);
  if (!file.isFile()) { p.message("Update file missing."); return; }
  Uri uri = new Uri.Builder().scheme("content")
    .authority(p.getPackageName() + ".cards")
    .appendPath("update")
    .appendPath("AD-Phone-update.apk")
    .build();
  Intent intent = new Intent(Intent.ACTION_VIEW)
    .setDataAndType(uri, "application/vnd.android.package-archive")
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
  try {
   p.startActivity(intent);
  } catch (ActivityNotFoundException | SecurityException e) {
   p.message("Couldn’t open installer.");
  }
 }

 static void renderScreen(SettingsPage sp) {
  Phone p = sp.p;
  Ui u = sp.u;
  String cur = currentVersion(p);
  Release rel = cached(p);
  boolean newer = rel != null && compareVersions(rel.cleanVersion(), cur) > 0;
  long checkedAt = prefs(p).getLong("checkedAt", 0);

  var info = sp.group("CURRENT VERSION");
  var verRow = new LinearLayout(p);
  verRow.setGravity(Gravity.CENTER_VERTICAL);
  verRow.setPadding(u.dp(16), u.dp(14), u.dp(16), u.dp(14));
  var verLeft = new LinearLayout(p); verLeft.setOrientation(LinearLayout.VERTICAL);
  var title = u.label("AD Phone", 16, u.white);
  title.setGravity(Gravity.START); title.setTypeface(Typeface.DEFAULT_BOLD);
  var sub = u.label(newer ? "Update available: " + rel.tag() : "Version " + cur + " · Up to date", 13, newer ? 0xff007aff : u.grey);
  sub.setGravity(Gravity.START);
  verLeft.addView(title, -1, -2);
  verLeft.addView(sub, -1, -2);
  verRow.addView(verLeft, new LinearLayout.LayoutParams(0, -2, 1));
  var badge = u.label("v" + cur, 14, u.grey);
  verRow.addView(badge, -2, -2);
  info.addView(verRow, -1, -2);

  if (checkedAt > 0) {
   sp.hint("Last checked: " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(checkedAt)));
  }

  if (newer) {
   var card = sp.group("UPDATE AVAILABLE");
   var box = new LinearLayout(p); box.setOrientation(LinearLayout.VERTICAL);
   box.setPadding(u.dp(16), u.dp(16), u.dp(16), u.dp(16));

   var head = u.label("AD Phone " + rel.tag() + (rel.sizeBytes() > 0 ? String.format(Locale.US, " · %.1f MB", rel.sizeBytes() / 1048576f) : ""), 17, u.white);
   head.setGravity(Gravity.START); head.setTypeface(Typeface.DEFAULT_BOLD);
   box.addView(head, -1, -2);

   if (!rel.notes().isBlank()) {
    var notes = new TextView(p);
    notes.setText(rel.notes());
    notes.setTextColor(u.grey);
    notes.setTextSize(14);
    notes.setLineSpacing(u.dp(3), 1.0f);
    var nlp = new LinearLayout.LayoutParams(-1, -2);
    nlp.topMargin = u.dp(10);
    box.addView(notes, nlp);
   }

   var status = u.label("", 13, u.grey);
   status.setGravity(Gravity.START);
   status.setVisibility(android.view.View.GONE);
   var slp = new LinearLayout.LayoutParams(-1, -2);
   slp.topMargin = u.dp(12);
   box.addView(status, slp);

   var bar = new ProgressBar(p, null, android.R.attr.progressBarStyleHorizontal);
   bar.setMax(100);
   bar.setVisibility(android.view.View.GONE);
   var blp = new LinearLayout.LayoutParams(-1, u.dp(8));
   blp.topMargin = u.dp(6);
   box.addView(bar, blp);

   var btn = u.label(downloading ? "Downloading…" : "Download & Install", 16, Color.WHITE);
   btn.setTypeface(Typeface.DEFAULT_BOLD);
   btn.setBackground(u.rounded(0xff007aff, 24));
   Motion.attachPress(btn, 0.96f, 0.8f);
   var btLp = new LinearLayout.LayoutParams(-1, u.dp(48));
   btLp.topMargin = u.dp(14);
   box.addView(btn, btLp);

   btn.setOnClickListener(v -> {
    if (downloading) return;
    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    btn.setEnabled(false);
    btn.setText("Starting download…");
    status.setVisibility(android.view.View.VISIBLE);
    bar.setVisibility(android.view.View.VISIBLE);
    bar.setIndeterminate(true);
    downloadAndInstall(p, rel, new Progress() {
     public void onUpdate(long read, long total, String text) {
      status.setText(text);
      if (total > 0) {
       bar.setIndeterminate(false);
       bar.setProgress((int) Math.min(100, read * 100 / total));
      }
     }
     public void onDone(String error) {
      btn.setEnabled(true);
      bar.setVisibility(android.view.View.GONE);
      if (error != null) {
       status.setText(error);
       btn.setText("Retry Download");
       p.message(error);
      } else {
       status.setText("Ready to install");
       btn.setText("Install Update");
      }
     }
    });
   });

   card.addView(box, -1, -2);
  }

  var actions = sp.group("GITHUB RELEASES");
  String btnLabel;
  int btnColor;
  if (checking) {
   btnLabel = "Checking…";
   btnColor = u.grey;
  } else if (newer || "update".equals(lastStatus)) {
   btnLabel = lastStatusText.isEmpty() ? "Update available" : lastStatusText;
   btnColor = u.dark ? 0xffffd60a : 0xffc78a00;
  } else if ("up_to_date".equals(lastStatus)) {
   btnLabel = "✓ Up to date";
   btnColor = u.dark ? 0xff30d158 : 0xff1e9e42;
  } else if ("error".equals(lastStatus)) {
   btnLabel = lastStatusText.isEmpty() ? "Couldn’t check · Retry" : lastStatusText;
   btnColor = 0xffff6961;
  } else {
   btnLabel = "Check for Updates";
   btnColor = u.white;
  }
  var checkRow = new LinearLayout(p);
  checkRow.setGravity(Gravity.CENTER_VERTICAL);
  checkRow.setPadding(u.dp(16), 0, u.dp(14), 0);
  Motion.attachRow(checkRow, u.highlight, u.dp(12));
  var checkTv = u.label(btnLabel, 16, btnColor);
  checkTv.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
  if ("up_to_date".equals(lastStatus) || newer || "update".equals(lastStatus)) {
   checkTv.setTypeface(Typeface.DEFAULT_BOLD);
  }
  checkRow.addView(checkTv, new LinearLayout.LayoutParams(0, -1, 1));
  checkRow.addView(u.image("next", null, 14, btnColor == u.white ? u.grey : btnColor), u.dp(16), u.dp(20));
  checkRow.setOnClickListener(v -> {
   if (checking) return;
   v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
   check(p, true, () -> {
    if (sp.isShowing() && sp.screen.equals("Software Update")) sp.rebuild();
   });
   sp.rebuild();
  });
  actions.addView(checkRow, -1, u.dp(52));
  sp.link(actions, "View Releases on GitHub", () -> {
   try {
    p.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + REPO + "/releases")));
   } catch (ActivityNotFoundException ignored) {
    p.message("No browser available.");
   }
  });
  sp.hint("Updates are downloaded directly from github.com/" + REPO + " over HTTPS.");
  sp.hint("On Android 15+, if an update triggers Restricted Settings or resets Default Phone App, open App Info → ⋮ → Allow restricted settings.");
 }
}
