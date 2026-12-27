package dev.ad.phone;

import android.content.*;
import android.widget.EditText;
import java.util.*;

final class NumberTools {
 static SharedPreferences store(Context c){return c.getSharedPreferences("number_tools",0);}
 static void notes(Phone p,String key){
  if(key.isEmpty()||p.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked()){
   p.message("Unlock to access notes");return;
  }
  var field=new EditText(p);
  field.setHint("Private note on this phone");
  field.setMinLines(3);field.setMaxLines(6);
  field.setTextColor(p.ui.white);field.setHintTextColor(p.ui.grey);
  field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4096)});
  var prefs=store(p);
  String id="note:"+key;
  field.setText(prefs.getString(id,""));
  field.setSelection(field.length());
  p.showSheet(new ActionSheet(p,"Notes · "+key,field,List.of(ActionSheet.Option.of("Save",()->{
   String note=field.getText().toString().trim();
   if(note.isEmpty())prefs.edit().remove(id).apply();else prefs.edit().putString(id,note).apply();
   p.message(note.isEmpty()?"Note cleared":"Note saved");
  }))));
 }
}
