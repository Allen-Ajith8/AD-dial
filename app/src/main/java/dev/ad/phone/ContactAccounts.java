package dev.ad.phone;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.RawContacts;
import android.telephony.PhoneNumberUtils;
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

 static String primaryKey(Context ctx) {
  return prefs(ctx).getString("primary", "");
 }

 static boolean hasPrimary(Context ctx) {
  return !primaryKey(ctx).isEmpty();
 }

 static String accountKey(String type, String name) {
  if (name == null || name.isBlank() || type == null || type.isBlank()) return LOCAL_KEY;
  return type + "|" + name;
 }

 static boolean isPrimaryAccount(Context ctx, String type, String name) {
  String p = primaryKey(ctx);
  return !p.isEmpty() && p.equals(accountKey(type, name));
 }

 static void setPrimary(Context ctx, String key, Collection<Account> allAccounts) {
  var edit = prefs(ctx).edit();
  if (key == null || key.isEmpty()) {
   edit.remove("primary");
  } else {
   edit.putString("primary", key);
   Set<String> nextHidden = new HashSet<>();
   for (Account a : allAccounts) {
    if (!key.equals(a.key())) nextHidden.add(a.key());
   }
   if (nextHidden.isEmpty()) edit.remove("hidden");
   else edit.putStringSet("hidden", nextHidden);
  }
  edit.apply();
 }

 static String primaryNameForNumber(Context ctx, String number) {
  if (number == null || number.isBlank()) return "";
  String pk = primaryKey(ctx);
  if (pk.isEmpty()) return "";
  String sel;
  String[] args;
  if (LOCAL_KEY.equals(pk)) {
   sel = RawContacts.ACCOUNT_NAME + " IS NULL OR " + RawContacts.ACCOUNT_TYPE + " IS NULL OR "
     + RawContacts.ACCOUNT_NAME + "='' OR " + RawContacts.ACCOUNT_TYPE + "=''";
   args = null;
  } else {
   int sep = pk.indexOf('|');
   if (sep <= 0 || sep >= pk.length() - 1) return "";
   String type = pk.substring(0, sep);
   String name = pk.substring(sep + 1);
   sel = RawContacts.ACCOUNT_TYPE + "=? AND " + RawContacts.ACCOUNT_NAME + "=?";
   args = new String[]{type, name};
  }
  try (var c = ctx.getContentResolver().query(
    Phone.CONTENT_URI,
    new String[]{Phone.DISPLAY_NAME, Phone.NUMBER},
    sel, args, null)) {
   while (c != null && c.moveToNext()) {
    String disp = c.getString(0);
    String cand = c.getString(1);
    if (disp != null && !disp.isBlank() && cand != null && PhoneNumberUtils.compare(ctx, cand, number)) {
     return disp;
    }
   }
  } catch (RuntimeException ignored) {}
  return "";
 }

 static String filterSignature(Context ctx) {
  String pk = primaryKey(ctx);
  Set<String> h = hidden(ctx);
  if (pk.isEmpty() && h.isEmpty()) return "";
  List<String> sorted = new ArrayList<>(h);
  Collections.sort(sorted);
  return pk + "#" + Integer.toHexString(sorted.hashCode()) + ":" + sorted.size();
 }

 static void setEnabled(Context ctx, String key, boolean enabled) {
  Set<String> next = hidden(ctx);
  if (enabled) next.remove(key);
  else next.add(key);
  var edit = prefs(ctx).edit();
  if (!enabled && key.equals(primaryKey(ctx))) edit.remove("primary");
  if (next.isEmpty()) edit.remove("hidden");
  else edit.putStringSet("hidden", next);
  edit.apply();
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
  String pk = primaryKey(ctx);
  if (!pk.isEmpty()) {
   if (LOCAL_KEY.equals(pk)) return LOCAL_LABEL;
   int sep = pk.indexOf('|');
   return sep >= 0 && sep + 1 < pk.length() ? pk.substring(sep + 1) : pk;
  }
  return isFiltering(ctx) ? "Filtered" : "All";
 }

 static void renderScreen(SettingsPage sp) {
  dev.ad.phone.Phone p = sp.p;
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

    String currentPrimary = primaryKey(p);
    String primaryLabel = "None (All selected)";
    if (!currentPrimary.isEmpty()) {
     for (Account a : accounts) {
      if (currentPrimary.equals(a.key())) {
       primaryLabel = a.name();
       break;
      }
     }
    }

    var primaryCard = sp.group("PRIMARY PHONEBOOK ACCOUNT");
    var pRow = new LinearLayout(p);
    pRow.setGravity(Gravity.CENTER_VERTICAL);
    pRow.setPadding(u.dp(16), u.dp(12), u.dp(14), u.dp(12));
    Motion.attachRow(pRow, u.highlight, u.dp(18));
    var pLeft = new LinearLayout(p);
    pLeft.setOrientation(LinearLayout.VERTICAL);
    var pTitle = u.label("Primary Account", 16, u.white);
    pTitle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    pLeft.addView(pTitle, -1, -2);
    var pVal = u.label(primaryLabel, 13, currentPrimary.isEmpty() ? u.grey : u.blue);
    pVal.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    var pvlp = new LinearLayout.LayoutParams(-1, -2);
    pvlp.topMargin = u.dp(2);
    pLeft.addView(pVal, pvlp);
    pRow.addView(pLeft, new LinearLayout.LayoutParams(0, -2, 1));
    pRow.addView(u.image("next", null, 14, u.grey), u.dp(16), u.dp(20));
    pRow.setOnClickListener(v -> {
     v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
     List<ActionSheet.Option> opts = new ArrayList<>();
     opts.add(ActionSheet.Option.of("None (Use checkboxes below)", currentPrimary.isEmpty(), () -> {
      setPrimary(p, "", accounts);
      p.reload();
      sp.rebuild();
     }));
     for (Account a : accounts) {
      opts.add(ActionSheet.Option.of(a.name() + " · " + a.typeLabel(), currentPrimary.equals(a.key()), () -> {
       setPrimary(p, a.key(), accounts);
       p.reload();
       sp.rebuild();
      }));
     }
     p.showSheet(new ActionSheet(p, "Primary Phonebook Account", null, opts));
    });
    primaryCard.addView(pRow, -1, -2);
    sp.hint("Your primary account serves as your dialer phonebook and always wins name conflicts across Recents and Caller ID.");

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
      if (!anyHidden) prefs(p).edit().remove("primary").apply();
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
     boolean isPrim = currentPrimary.equals(a.key());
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
     String subText = a.typeLabel() + " · " + countText + (isPrim ? " · Primary" : "");
     var sub = u.label(subText, 13, isPrim ? u.blue : u.grey);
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
      boolean wasPrimary = a.key().equals(primaryKey(p));
      setEnabled(p, a.key(), next);
      syncToggle.run();
      p.reload();
      if (!next && wasPrimary) sp.rebuild();
     });
     card.addView(row, -1, -2);
    }

    syncToggle.run();
    sp.hint("Applies to Contacts and dialpad search. Incoming Caller ID and Call Log names always check all accounts, with your Primary Account taking priority on conflicts.");
   });
  });
 }
}
