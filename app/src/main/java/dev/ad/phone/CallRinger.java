package dev.ad.phone;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.telecom.Call;
import android.util.Log;

final class CallRinger {
 private final Context ctx;
 private MediaPlayer player;
 private Vibrator vibrator;
 private Call ringing;
 private boolean active;

 CallRinger(Context context) {
  // Owned by Telecom. Its base context is attached only after construction.
  ctx = context;
 }

 void start(Call call, Uri ringtoneUri) {
  if (call == null) {
   stop();
   return;
  }
  if (active && call == ringing) return;
  stop();
  ringing = call;
  active = true;

  var am = ctx.getSystemService(AudioManager.class);
  int mode = am == null ? AudioManager.RINGER_MODE_NORMAL : am.getRingerMode();
  if (mode == AudioManager.RINGER_MODE_SILENT) return;

  boolean vibrateWhenRinging = false;
  try {
   vibrateWhenRinging = Settings.System.getInt(ctx.getContentResolver(), Settings.System.VIBRATE_WHEN_RINGING, 1) != 0;
  } catch (RuntimeException ignored) {}

  if (mode == AudioManager.RINGER_MODE_VIBRATE || (mode == AudioManager.RINGER_MODE_NORMAL && vibrateWhenRinging)) {
   startVibration();
  }

  if (mode == AudioManager.RINGER_MODE_NORMAL) {
   if (!playUri(ringtoneUri)) {
    Uri fallback = Settings.System.DEFAULT_RINGTONE_URI;
    if (fallback != null && !fallback.equals(ringtoneUri)) {
     playUri(fallback);
    }
   }
  }
 }

 private boolean playUri(Uri uri) {
  if (uri == null) return false;
  MediaPlayer mp = new MediaPlayer();
  try {
   mp.setAudioAttributes(new AudioAttributes.Builder()
     .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
     .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
     .build());
   mp.setDataSource(ctx, uri);
   mp.setLooping(true);
   mp.setOnErrorListener((p, what, extra) -> {
    if (player == p) fallback(uri);
    return true;
   });
   mp.setOnPreparedListener(p -> {
    if (player == p && active) {
     try {
      p.start();
     } catch (RuntimeException error) { fallback(uri); }
    } else {
     try {
      p.release();
     } catch (RuntimeException ignored) {}
    }
   });
   player = mp;
   mp.prepareAsync();
   return true;
  } catch (Exception e) {
   Log.w("ADPhone", "Ringtone playback unavailable");
   try {
    mp.release();
   } catch (RuntimeException ignored) {}
   if (player == mp) player = null;
   return false;
  }
 }

 private void fallback(Uri failed) {
  releasePlayer();
  Uri standard = Settings.System.DEFAULT_RINGTONE_URI;
  if(active && standard!=null && !standard.equals(failed)) {
   try { playUri(standard); } catch(RuntimeException ignored) {}
  }
 }

 private void startVibration() {
  try {
   Vibrator v = ctx.getSystemService(Vibrator.class);
   if (v == null || !v.hasVibrator()) return;
   vibrator = v;
   long[] pattern = {0, 800, 1000};
   VibrationEffect effect = VibrationEffect.createWaveform(pattern, 0);
   VibrationAttributes attrs = new VibrationAttributes.Builder()
     .setUsage(VibrationAttributes.USAGE_RINGTONE)
     .build();
   v.vibrate(effect, attrs);
  } catch (RuntimeException e) {
   Log.w("ADPhone", "Ringtone vibration failed", e);
  }
 }

 private void releasePlayer() {
  MediaPlayer mp = player;
  player = null;
  if (mp != null) {
   try {
    if (mp.isPlaying()) mp.stop();
   } catch (RuntimeException ignored) {}
   try {
    mp.release();
   } catch (RuntimeException ignored) {}
  }
 }

 void stop() {
  active = false;
  ringing = null;
  releasePlayer();
  Vibrator v = vibrator;
  vibrator = null;
  if (v != null) {
   try {
    v.cancel();
   } catch (RuntimeException ignored) {}
  }
 }
}
