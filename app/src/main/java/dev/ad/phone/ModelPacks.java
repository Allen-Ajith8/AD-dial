package dev.ad.phone;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import java.io.*;
import java.net.*;
import java.util.Locale;
import java.util.concurrent.*;

final class ModelPacks {
 static final String TAG = "models-v1";
 static final String BASE = "https://github.com/" + Updater.REPO + "/releases/download/" + TAG + "/";
 static final String[] FILES = {"depth.tflite", "matte.tflite"};
 static final ExecutorService worker = Executors.newSingleThreadExecutor();
 static final Handler main = new Handler(Looper.getMainLooper());
 static volatile boolean downloading;

 static File dir(Context ctx) {
  File d = new File(ctx.getFilesDir(), "models");
  if (!d.exists()) d.mkdirs();
  return d;
 }

 static File file(Context ctx, String name) {
  return new File(dir(ctx), name);
 }

 static boolean ready(Context ctx) {
  for (String n : FILES) {
   File f = file(ctx, n);
   if (!f.isFile() || f.length() < 1000000) return false;
  }
  return true;
 }

 static long downloadedBytes(Context ctx) {
  long sum = 0;
  for (String n : FILES) {
   File f = file(ctx, n);
   if (f.isFile()) sum += f.length();
  }
  return sum;
 }

 interface Progress {
  void onUpdate(int pct, String text);
  void onDone(String error);
 }

 static void download(Context ctx, Progress cb) {
  if (downloading) return;
  downloading = true;
  Context app = ctx.getApplicationContext();
  worker.execute(() -> {
   String error = null;
   try {
    long totalExpected = 53900000L; // ~51.4 MB combined fallback estimate
    long doneAll = 0;
    for (int idx = 0; idx < FILES.length; idx++) {
     String name = FILES[idx];
     File dest = file(app, name);
     if (dest.isFile() && dest.length() > 1000000) {
      doneAll += dest.length();
      continue;
     }
     File tmp = new File(dir(app), name + ".tmp");
     String target = BASE + name;
     HttpURLConnection conn = null;
     try {
      for (int r = 0; r < 6; r++) {
       URL url = new URL(target);
       if (!Updater.allowedHost(url)) throw new IOException("Blocked host");
       conn = (HttpURLConnection) url.openConnection();
       conn.setInstanceFollowRedirects(false);
       conn.setConnectTimeout(10000);
       conn.setReadTimeout(30000);
       conn.setRequestProperty("User-Agent", "AD-Phone-Models");
       int code = conn.getResponseCode();
       if (code >= 300 && code < 400) {
        String loc = conn.getHeaderField("Location");
        conn.disconnect();
        if (loc == null || loc.isEmpty()) throw new IOException("Empty redirect");
        target = loc;
        continue;
       }
       break;
      }
      if (conn == null) throw new IOException("Connection failed");
      int code = conn.getResponseCode();
      if (code != 200) throw new IOException("HTTP " + code);
      long len = conn.getContentLengthLong();
      long readFile = 0, lastPost = 0;
      try (var in = new BufferedInputStream(conn.getInputStream());
           var out = new BufferedOutputStream(new FileOutputStream(tmp))) {
       byte[] buf = new byte[16384];
       int n;
       while ((n = in.read(buf)) != -1) {
        out.write(buf, 0, n);
        readFile += n;
        long now = System.currentTimeMillis();
        if (now - lastPost > 120 || (len > 0 && readFile == len)) {
         lastPost = now;
         long overall = doneAll + readFile;
         int pct = (int) Math.min(99, overall * 100 / Math.max(totalExpected, overall + 1));
         String label = String.format(Locale.US, "Downloading %s (%d/%d)… %.1f MB",
           name, idx + 1, FILES.length, overall / 1048576f);
         if (cb != null) main.post(() -> cb.onUpdate(pct, label));
        }
       }
       out.flush();
      }
      if (readFile < 1000000 || (len > 0 && readFile != len)) throw new IOException("Incomplete download");
      if (dest.exists()) dest.delete();
      if (!tmp.renameTo(dest)) throw new IOException("Couldn’t save " + name);
      doneAll += readFile;
     } finally {
      if (conn != null) conn.disconnect();
     }
    }
   } catch (Exception e) {
    error = "Model download failed: " + (e.getMessage() == null ? "network error" : e.getMessage());
   }
   downloading = false;
   String err = error;
   if (cb != null) main.post(() -> cb.onDone(err));
  });
 }

 static void renderScreen(SettingsPage sp) {
  Phone p = sp.p;
  Ui u = sp.u;
  boolean ok = ready(p);

  var card = sp.group("CONTACT POSTER AI MODELS");
  var box = new LinearLayout(p);
  box.setOrientation(LinearLayout.VERTICAL);
  box.setPadding(u.dp(16), u.dp(16), u.dp(16), u.dp(16));

  var title = u.label(ok ? "✓ HD Depth & Matte Models Installed" : "HD Depth & Matte Models", 16, ok ? (u.dark ? 0xff30d158 : 0xff1e9e42) : u.white);
  title.setGravity(Gravity.START);
  title.setTypeface(Typeface.DEFAULT_BOLD);
  box.addView(title, -1, -2);

  var desc = u.label(
    ok ? String.format(Locale.US, "Stored offline on your phone (%.1f MB). Future app updates stay ~5 MB.", downloadedBytes(p) / 1048576f)
       : "One-time ~51 MB download (Depth Anything V2 + MODNet) for razor-sharp Contact Poster cutouts. App updates stay ~5 MB.",
    13, u.grey);
  desc.setSingleLine(false);
  desc.setGravity(Gravity.START);
  var dlp = new LinearLayout.LayoutParams(-1, -2);
  dlp.topMargin = u.dp(8);
  box.addView(desc, dlp);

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

  if (!ok) {
   var btn = u.label(downloading ? "Downloading…" : "Download Models (~51 MB)", 16, Color.WHITE);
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
    download(p, new Progress() {
     public void onUpdate(int pct, String text) {
      status.setText(text);
      bar.setProgress(pct);
     }
     public void onDone(String error) {
      btn.setEnabled(true);
      bar.setVisibility(android.view.View.GONE);
      if (error != null) {
       status.setText(error);
       btn.setText("Retry Download");
       p.message(error);
      } else {
       p.message("HD Depth models installed");
       if (sp.isShowing() && sp.screen.equals("AI Depth Models")) sp.rebuild();
      }
     }
    });
   });
  } else {
   var rm = u.label("Remove Downloaded Models", 15, 0xffff6961);
   rm.setBackground(u.rounded(0x22ff453a, 22));
   Motion.attachPress(rm, 0.96f, 0.8f);
   var rlp = new LinearLayout.LayoutParams(-1, u.dp(44));
   rlp.topMargin = u.dp(14);
   box.addView(rm, rlp);
   rm.setOnClickListener(v -> {
    for (String n : FILES) file(p, n).delete();
    p.message("Models removed");
    sp.rebuild();
   });
  }

  card.addView(box, -1, -2);
  sp.hint("Until downloaded, the built-in lightweight portrait model still works offline.");
 }
}
