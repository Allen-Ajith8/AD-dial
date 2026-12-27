package dev.ad.phone;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

final class ActionSheet extends Dialog {
 record Option(String label, boolean destructive, boolean checked, Runnable onSelect) {
  static Option of(String label, Runnable onSelect) {
   return new Option(label, false, false, onSelect);
  }
  static Option of(String label, boolean checked, Runnable onSelect) {
   return new Option(label, false, checked, onSelect);
  }
  static Option destructive(String label, Runnable onSelect) {
   return new Option(label, true, false, onSelect);
  }
 }

 final Ui u;
 final View scrim;
 final LinearLayout sheet;
 boolean closing;
 Runnable onAbandon;
 @Override public void dismiss(){
  var action=onAbandon;onAbandon=null;
  if(action!=null)try{action.run();}catch(RuntimeException ignored){}
  super.dismiss();
 }

 ActionSheet(dev.ad.phone.Phone phone, String title, View customContent, List<Option> options) {
  super(phone, phone.ui.dark || phone.ui.active
    ? android.R.style.Theme_Material_NoActionBar
    : android.R.style.Theme_Material_Light_NoActionBar);
  u = phone.ui;
  boolean night = u.dark || u.active;

  Window w = getWindow();
  if (w != null) {
   w.setWindowAnimations(0);
   w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
   w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
   w.setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
  }

  FrameLayout root = new FrameLayout(phone);
  root.setForceDarkAllowed(false);

  scrim = new View(phone);
  scrim.setBackgroundColor(0x66000000);
  scrim.setAlpha(0f);
  scrim.setOnClickListener(v -> closeAnimated(null));
  root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

  sheet = new LinearLayout(phone);
  sheet.setOrientation(LinearLayout.VERTICAL);
  sheet.setAlpha(0f);
  sheet.setOnApplyWindowInsetsListener((v, insets) -> {
   var in = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
   v.setPadding(in.left + u.dp(12), in.top + u.dp(12), in.right + u.dp(12), in.bottom + u.dp(10));
   return insets;
  });

  int cardTint = night ? 0xe4222228 : 0xf2f7f7fa;
  int cancelTint = night ? 0xee26262e : 0xf8ffffff;
  int highlightTint = night ? 0xff222228 : 0xfff2f2f7;
  int dividerColor = night ? 0x28ffffff : 0x1a000000;

  LinearLayout card = new LinearLayout(phone);
  card.setOrientation(LinearLayout.VERTICAL);
  card.setBackground(u.rounded(cardTint, 22));
  card.setElevation(u.dp(14));
  card.setClickable(true);

  boolean hasContent = false;
  if (title != null && !title.isBlank()) {
   TextView header = new TextView(phone);
   header.setText(title);
   header.setTextSize(13);
   header.setTextColor(u.grey);
   header.setGravity(Gravity.CENTER);
   header.setPadding(u.dp(16), u.dp(13), u.dp(16), u.dp(13));
   card.addView(header, new LinearLayout.LayoutParams(-1, -2));
   hasContent = true;
  }

  if (customContent != null) {
   if (hasContent) card.addView(divider(phone, dividerColor));
   card.addView(customContent, new LinearLayout.LayoutParams(-1, -2));
   hasContent = true;
  }

  for (int i = 0; i < options.size(); i++) {
   if (hasContent || i > 0) card.addView(divider(phone, dividerColor));
   Option opt = options.get(i);
   TextView row = u.label((opt.checked() ? "✓  " : "") + opt.label(), 18, opt.destructive() ? 0xffff453a : u.blue);
   row.setGravity(Gravity.CENTER);
   row.setTypeface(Typeface.create("sans-serif", opt.checked() ? Typeface.BOLD : Typeface.NORMAL));
   Motion.attachRow(row, highlightTint, u.dp(i == options.size() - 1 ? 20 : 12));
   row.setOnClickListener(v -> {
    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    closeAnimated(opt.onSelect());
   });
   card.addView(row, new LinearLayout.LayoutParams(-1, u.dp(56)));
   hasContent = true;
  }

  var scroll=new android.widget.ScrollView(phone);
  scroll.addView(card,-1,-2);
  sheet.addView(scroll,new LinearLayout.LayoutParams(-1,-2,1));

  TextView cancel = u.label("Cancel", 18, u.blue);
  cancel.setGravity(Gravity.CENTER);
  cancel.setTypeface(Typeface.DEFAULT_BOLD);
  cancel.setBackground(u.rounded(cancelTint, 22));
  cancel.setElevation(u.dp(14));
  Motion.attachRow(cancel, highlightTint, u.dp(22));
  cancel.setOnClickListener(v -> {
   v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
   closeAnimated(null);
  });
  var cancelLp = new LinearLayout.LayoutParams(-1, u.dp(56));
  cancelLp.topMargin = u.dp(10);
  sheet.addView(cancel, cancelLp);

  root.addView(sheet, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
  setContentView(root);
  sheet.post(() -> {
   Motion.alphaSpring(scrim).to(1f, 380f, 0.95f);
   Motion.enterSheet(sheet, u.dp(220));
  });
 }

 private View divider(dev.ad.phone.Phone phone, int color) {
  View d = new View(phone);
  d.setBackgroundColor(color);
  d.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, u.dp(1) / 2)));
  return d;
 }

 void closeAnimated(Runnable after) {
  if (closing) return;
  closing = true;
  Motion.alphaSpring(scrim).to(0f, 440f, 0.95f);
  Motion.exitSheet(sheet, u.dp(180), () -> {
   if (!isShowing()) return;
   if(after!=null)onAbandon=null;
   dismiss();
   if (after != null) after.run();
  });
 }

 @Override
 public void onBackPressed() {
  closeAnimated(null);
 }
}
