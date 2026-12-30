package dev.ad.phone;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.provider.ContactsContract.RawContacts;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.*;

final class ContactAccounts {
 static final String LOCAL_KEY = "__local__";
 static final String LOCAL_LABEL = "Device / Local";

 record Account(String key, String name, String type, String typeLabel, int count) {}
 record Filter(String selection, String[] args, boolean empty) {}

 static SharedPreferences prefs(Context ctx) {
  return ctx.getSharedPreferences("contact_accounts", 0);
 }

 static Set<String> hidden(Context ctx) {
  Set<String> saved = prefs(ctx).getStringSet("hidden", Set.of());
  return saved == null ? new HashSet<>() : new HashSet<>(saved);
 }

 static boolean isFiltering(Context ctx) {
  return !hidden(ctx).isEmpty();
 }

 static String filterSignature(Context ctx) {
  Set<String> h = hidden(ctx);
  if (h.isEmpty()) return "";
  List<String> sorted = new ArrayList<>(h);
  Collections.sort(sorted);
  return Integer.toHexString(sorted.hashCode()) + ":" + sorted.size();
 }

 static void setEnabled(Context ctx, String key, boolean enabled) {
  Set<String> next = hidden(ctx);
  if (enabled) next.remove(key);
  else next.add(key);
  if (next.isEmpty()) prefs(ctx).edit().remove("hidden").apply();
  else prefs(ctx).edit().putStringSet("hidden", next).apply();
 }

 static void setAllEnabled(Context ctx, Collection<Account> accounts, boolean enabled) {
  if (enabled) {
   prefs(ctx).edit().remove("hidden").apply();
  } else {
   Set<String> next = new HashSet<>();
   for (Account a : accounts) next.add(a.key());
   prefs(ctx).edit().putStringSet("hidden", next).apply();
  }
 }

 static String friendlyType(String type) {
  if (type == null || type.isBlank()) return "Phone storage";
  return switch (type) {
   case "com.google" -> "Google";
   case "com.whatsapp" -> "WhatsApp";
   case "org.telegram.messenger" -> "Telegram";
   case "com.samsung.android.mobileservice", "com.osp.app.signin" -> "Samsung";
   case "com.oneplus.account", "com.heytap.account" -> "OnePlus";
   case "sim", "com.android.sim", "vnd.sec.contact.sim" -> "SIM";
   case "com.microsoft", "com.exchange", "com.microsoft.office.outlook.USER_ACCOUNT" -> "Exchange";
   default -> type;
  };
 }

 static List<Account> discover(Context ctx) {
  Map<String, Set<Long>> idsByKey = new LinkedHashMap<>();
  Map<String, String[]> metaByKey = new HashMap<>();
  String[] proj = {RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE, RawContacts.CONTACT_ID};
  try (var c = ctx.getContentResolver().query(RawContacts.CONTENT_URI, proj, RawContacts.DELETED + "=0", null, null)) {
   while (c != null && c.moveToNext()) {
    String name = c.getString(0);
    String type = c.getString(1);
    long contactId = c.getLong(2);
    String key, displayName, rawType, typeLabel;
    if (name == null || name.isBlank() || type == null || type.isBlank()) {
     key = LOCAL_KEY;
     displayName = LOCAL_LABEL;
     rawType = "";
     typeLabel = "Phone storage";
    } else {
     key = type + "|" + name;
     displayName = name;
     rawType = type;
     typeLabel = friendlyType(type);
    }
    metaByKey.putIfAbsent(key, new String[]{displayName, rawType, typeLabel});
    idsByKey.computeIfAbsent(key, k -> new HashSet<>()).add(contactId);
   }
  } catch (RuntimeException ignored) {}

  List<Account> result = new ArrayList<>();
  for (var e : idsByKey.entrySet()) {
   String key = e.getKey();
   String[] m = metaByKey.get(key);
   result.add(new Account(key, m[0], m[1], m[2], e.getValue().size()));
  }
  result.sort((a, b) -> {
   boolean aLocal = LOCAL_KEY.equals(a.key()), bLocal = LOCAL_KEY.equals(b.key());
   if (aLocal != bLocal) return aLocal ? 1 : -1;
   boolean aGoogle = "com.google".equals(a.type()), bGoogle = "com.google".equals(b.type());
   if (aGoogle != bGoogle) return aGoogle ? -1 : 1;
   int cmp = a.name().compareToIgnoreCase(b.name());
   if (cmp != 0) return cmp;
   return a.type().compareToIgnoreCase(b.type());
  });
  return result;
 }

 static Filter buildPhoneFilter(Context ctx) {
  Set<String> h = hidden(ctx);
  if (h.isEmpty()) return null;
  List<Account> all = discover(ctx);
  List<Account> enabled = new ArrayList<>();
  for (Account a : all) {
   if (!h.contains(a.key())) enabled.add(a);
  }
  if (enabled.isEmpty()) return new Filter("0=1", null, true);
  if (enabled.size() == all.size()) return null;

  StringBuilder sel = new StringBuilder();
  List<String> args = new ArrayList<>();
  for (int i = 0; i < enabled.size(); i++) {
   if (i > 0) sel.append(" OR ");
   Account a = enabled.get(i);
   if (LOCAL_KEY.equals(a.key())) {
    sel.append("(")
      .append(RawContacts.ACCOUNT_NAME).append(" IS NULL OR ")
      .append(RawContacts.ACCOUNT_TYPE).append(" IS NULL OR ")
      .append(RawContacts.ACCOUNT_NAME).append("='' OR ")
      .append(RawContacts.ACCOUNT_TYPE).append("='')");
   } else {
    sel.append("(")
      .append(RawContacts.ACCOUNT_TYPE).append("=? AND ")
      .append(RawContacts.ACCOUNT_NAME).append("=?)");
    args.add(a.type());
    args.add(a.name());
   }
  }
  return new Filter(sel.toString(), args.toArray(new String[0]), false);
 }

 static String summary(Context ctx) {
  return isFiltering(ctx) ? "Filtered" : "All";
 }

 static void renderScreen(SettingsPage sp) {
  Phone p = sp.p;
  Ui u = sp.u;
  if (!p.granted(android.Manifest.permission.READ_CONTACTS)) {
   var card = sp.group("PERMISSIONS");
   sp.link(card, "Allow Contacts Access", () -> p.dispatch("perm:p"));
   sp.hint("Contacts access is needed to discover and filter contact accounts.");
   return;
  }

  sp.hint("Loading accounts…");
  Context app = p.getApplicationContext();
  Directory.worker.execute(() -> {
   List<Account> accounts = discover(app);
   p.runOnUiThread(() -> {
    if (!sp.isShowing() || !sp.screen.equals("Visible Contact Accounts") || p.isDestroyed()) return;
    sp.body.removeAllViews();
    if (accounts.isEmpty()) {
     sp.hint("No contact accounts found on this phone.");
     return;
    }

    var card = sp.group("ACCOUNTS");
    TextView[] toggleLabel = new TextView[1];
    List<CheckBox> boxes = new ArrayList<>();

    Runnable syncToggle = () -> {
     if (toggleLabel[0] == null) return;
     Set<String> h = hidden(p);
     boolean anyHidden = false;
     for (Account a : accounts) if (h.contains(a.key())) { anyHidden = true; break; }
     toggleLabel[0].setText(anyHidden ? "Show All Accounts" : "Hide All Accounts");
    };

    if (accounts.size() > 1) {
     var row = new LinearLayout(p);
     row.setGravity(Gravity.CENTER_VERTICAL);
     row.setPadding(u.dp(16), 0, u.dp(14), 0);
     Motion.attachRow(row, u.highlight, u.dp(8));
     var lbl = u.label("", 16, u.blue);
     lbl.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
     lbl.setTypeface(Typeface.DEFAULT_BOLD);
     toggleLabel[0] = lbl;
     row.addView(lbl, new LinearLayout.LayoutParams(0, -1, 1));
     row.setOnClickListener(v -> {
      v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
      Set<String> h = hidden(p);
      boolean anyHidden = false;
      for (Account a : accounts) if (h.contains(a.key())) { anyHidden = true; break; }
      setAllEnabled(p, accounts, anyHidden);
      for (CheckBox cb : boxes) cb.setChecked(anyHidden);
      syncToggle.run();
      p.reload();
     });
     card.addView(row, -1, u.dp(50));
     card.addView(sp.divider());
    }

    Set<String> hiddenNow = hidden(p);
    for (int i = 0; i < accounts.size(); i++) {
     Account a = accounts.get(i);
     if (i > 0) card.addView(sp.divider());
     var row = new LinearLayout(p);
     row.setGravity(Gravity.CENTER_VERTICAL);
     row.setPadding(u.dp(16), u.dp(10), u.dp(14), u.dp(10));
     boolean last = (i == accounts.size() - 1);
     Motion.attachRow(row, u.highlight, u.dp(last ? 18 : 8));

     var left = new LinearLayout(p);
     left.setOrientation(LinearLayout.VERTICAL);
     var title = u.label(a.name(), 16, u.white);
     title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
     left.addView(title, -1, -2);
     String countText = a.count() + (a.count() == 1 ? " contact" : " contacts");
     var sub = u.label(a.typeLabel() + " · " + countText, 13, u.grey);
     sub.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
     var slp = new LinearLayout.LayoutParams(-1, -2);
     slp.topMargin = u.dp(2);
     left.addView(sub, slp);
     row.addView(left, new LinearLayout.LayoutParams(0, -2, 1));

     var cb = new CheckBox(p);
     cb.setChecked(!hiddenNow.contains(a.key()));
     cb.setClickable(false);
     cb.setFocusable(false);
     boxes.add(cb);
     row.addView(cb, -2, -2);

     row.setOnClickListener(v -> {
      v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
      boolean next = !cb.isChecked();
      cb.setChecked(next);
      setEnabled(p, a.key(), next);
      syncToggle.run();
      p.reload();
     });
     card.addView(row, -1, -2);
    }

    syncToggle.run();
    sp.hint("Applies to Contacts and dialpad search. Incoming Caller ID and Call Log names always check all accounts.");
   });
  });
 }
}
