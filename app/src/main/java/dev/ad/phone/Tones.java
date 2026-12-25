package dev.ad.phone;

import android.content.Context;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.provider.Settings;

final class Tones {
 final Context ctx;
 ToneGenerator gen;

 Tones(Context ctx) {
  this.ctx = ctx;
 }

 void play(char c) {
  AudioManager am = ctx.getSystemService(AudioManager.class);
  if (am == null || am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) return;
  if (Settings.System.getInt(ctx.getContentResolver(), Settings.System.DTMF_TONE_WHEN_DIALING, 1) != 1) return;
  int tone = switch (c) {
   case '0' -> ToneGenerator.TONE_DTMF_0;
   case '1' -> ToneGenerator.TONE_DTMF_1;
   case '2' -> ToneGenerator.TONE_DTMF_2;
   case '3' -> ToneGenerator.TONE_DTMF_3;
   case '4' -> ToneGenerator.TONE_DTMF_4;
   case '5' -> ToneGenerator.TONE_DTMF_5;
   case '6' -> ToneGenerator.TONE_DTMF_6;
   case '7' -> ToneGenerator.TONE_DTMF_7;
   case '8' -> ToneGenerator.TONE_DTMF_8;
   case '9' -> ToneGenerator.TONE_DTMF_9;
   case '*' -> ToneGenerator.TONE_DTMF_S;
   case '#' -> ToneGenerator.TONE_DTMF_P;
   default -> -1;
  };
  if (tone < 0) return;
  try {
   if (gen == null) gen = new ToneGenerator(AudioManager.STREAM_DTMF, 65);
   gen.startTone(tone, 110);
  } catch (RuntimeException ignored) {}
 }

 void release() {
  if (gen != null) {
   gen.release();
   gen = null;
  }
 }
}
