package dev.ad.phone;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import android.text.style.*;
import java.util.*;

class Ui {
 final Phone p;
 final LinearLayout root;
 String digits="";
 EditText input;
 ListView list;
 String[] rows;
 int start,end;
 final boolean dark;
 int white,grey,blue,surface,key,highlight;
 boolean active;
 Ui(Phone phone){
  p=phone;root=new LinearLayout(p);root.setOrientation(1);
  dark=(p.getResources().getConfiguration().uiMode&48)==32;
  root.setForceDarkAllowed(false);
 }
 void colors(boolean call){
  active=call;
  boolean night=dark||active;
  white=night?0xfffafafa:0xff09090b;grey=night?0xffa2a2ab:0xff68686e;
  blue=night?0xff409cff:0xff007aff;
  surface=night?0xff1b1b1d:0xffeeeeef;key=night?0xff262628:0xffe9e9eb;highlight=night?0xff363638:0xffdddddf;
  int bars=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
  p.getWindow().getInsetsController().setSystemBarsAppearance(night?0:bars,bars);
  if(call)root.setBackground(new PaintDrawable(){
   protected void onBoundsChange(Rect b){
    super.onBoundsChange(b);
    if(b.isEmpty())return;
    getPaint().setShader(new RadialGradient(b.width()*.13f,b.height()*.1f,b.height()*1.06f,
      new int[]{0xff638e96,0xff38616f,0xff233849,0xff101c2b},new float[]{0,.37f,.72f,1},Shader.TileMode.CLAMP));
   }
  });
  else root.setBackgroundColor(dark?Color.BLACK:Color.WHITE);
 }
 int dp(int v){return Math.round(v*p.getResources().getDisplayMetrics().density);}
 RuntimeShader lens;
 Drawable glass(int base){
  try{
   if(lens==null)lens=new RuntimeShader(Core.run(3,""));
   return new PaintDrawable(){
    public void draw(Canvas canvas){
     Rect b=getBounds();
     if(b.isEmpty())return;
     lens.setFloatUniform("size",(float)b.width(),(float)b.height());
     lens.setFloatUniform("tint",Color.red(base)/255f,Color.green(base)/255f,Color.blue(base)/255f,Color.alpha(base)/255f);
     Paint paint=getPaint();paint.setShader(lens);paint.setAntiAlias(true);
     float radius=b.height()/2f;
     canvas.drawRoundRect(b.left,b.top,b.right,b.bottom,radius,radius,paint);
    }
   };
  }catch(IllegalArgumentException unsupported){}
  return rounded(base,100);
 }
 GradientDrawable rounded(int color,int radius){
  var d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
 }
 TextView label(String text,int size,int color){
  TextView v=new TextView(p);v.setText(text);v.setTextColor(color);v.setTextSize(size);
  v.setGravity(Gravity.CENTER);v.setIncludeFontPadding(false);v.setSingleLine();v.setEllipsize(TextUtils.TruncateAt.END);return v;
 }
 void bind(View v,String action){
  if(action.isEmpty()||action.equals("prefill:")||action.equals("call:"))return;
  v.setOnTouchListener((a,e)->{
   boolean down=e.getActionMasked()==MotionEvent.ACTION_DOWN;
   if(down||e.getActionMasked()==1||e.getActionMasked()==3)a.animate().scaleX(down?.92f:1).scaleY(down?.92f:1).alpha(down?.68f:1).setDuration(down?55:130).start();
   return false;
  });
  v.setOnClickListener(a->{a.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);p.dispatch(action);});
 }
 ImageView image(String symbol,String description,int size,int color){
  ImageView v=new ImageView(p);
  v.setContentDescription(description);v.setScaleType(ImageView.ScaleType.CENTER);
  v.setImageDrawable(new Glyph(symbol,color,dp(size)));return v;
 }
 long ringId;
 void show(String screen){
  int old=list==null?0:list.getFirstVisiblePosition();
  int y=list==null||list.getChildCount()==0?0:list.getChildAt(0).getTop();
  var next=screen.split("\n");
  boolean editing=input!=null&&input.hasFocus()&&Arrays.asList(next).contains("input");
  if(screen.startsWith("caller\t")&&Arrays.asList(next).contains("incoming")&&Arrays.equals(rows,next)&&ringId==(Telecom.instance==null?0:Telecom.instance.id))return;
  colors(screen.startsWith("caller\t"));rows=next;digits="";
  if(editing&&list!=null){start=Arrays.asList(rows).indexOf("list")+1;end=Arrays.asList(rows).indexOf("stop");((BaseAdapter)list.getAdapter()).notifyDataSetChanged();return;}
  list=null;input=null;root.removeAllViews();
  root.setContentDescription(null);
  if(active){
   boolean incoming=Arrays.asList(rows).contains("incoming");
   String name=rows[0].substring(7);
   PosterArt art=new PosterArt(name,incoming);
   root.setBackground(art);
   Telecom t=Telecom.instance;
   ringId=t==null?0:t.id;
   String number=Telecom.number(t==null?null:t.primary);
   if(!number.isBlank())Posters.worker.execute(()->{
    String id=Posters.lookup(p,number);
    var photo=Posters.read(p,id);
    boolean depth=p.getSharedPreferences("depth",0).getBoolean(id,true);
    if(photo!=null)p.runOnUiThread(()->{if(root.getBackground()==art){art.depth=depth;art.update(photo);}});
   });
   if(incoming){Incoming.show(this,name);return;}
  }
  for(int i=0;i<rows.length;i++){
   String line=rows[i];
   if(line.equals("foot")){
    root.addView(new Space(p),-1,dp(compactCall()?8:48));continue;
   }
   if(line.startsWith("caller\t")){
    var caller=label(line.substring(7),36,white);
    caller.setTypeface(Typeface.create("sans-serif-medium",0));
    caller.setAutoSizeTextTypeUniformWithConfiguration(17,36,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    caller.setGravity(Gravity.CENTER);
    root.addView(new Space(p),-1,dp(compactCall()?8:84));
    root.addView(caller,-1,dp(52));continue;
   }
   if(line.equals("space")){
    // Keep the call button within thumb reach on tall screens.
    boolean belowPad=!active && i==rows.length-2;
    root.addView(new Space(p),new LinearLayout.LayoutParams(-1,0,belowPad?.55f:1f));
    continue;
   }
   if(line.equals("input")){
    input=new EditText(p);input.setSingleLine();input.setTextColor(white);input.setHintTextColor(grey);input.setHint("Search names or numbers");input.setText(p.query);
    input.setPadding(dp(18),0,dp(18),0);input.setBackground(glass(surface));
    input.addTextChangedListener(new TextWatcher(){
     public void beforeTextChanged(CharSequence s,int a,int b,int c){}
     public void onTextChanged(CharSequence s,int a,int b,int c){}
     public void afterTextChanged(Editable s){p.query=s.toString();p.dispatch("search:"+s);}
    });root.addView(input,-1,dp(48));continue;
   }
   if(line.equals("list")){
    start=i+1;end=Arrays.asList(rows).indexOf("stop");i=end;
    list=new ListView(p);list.setDivider(null);list.setVerticalScrollBarEnabled(false);
    list.setAdapter(new BaseAdapter(){
     public int getCount(){return end-start;}
     public Object getItem(int pos){return rows[start+pos];}
     public long getItemId(int pos){return pos;}
     public View getView(int pos,View v,ViewGroup parent){return row(rows[start+pos]);}
    });
    root.addView(list,new LinearLayout.LayoutParams(-1,0,1));list.setSelectionFromTop(old,y);continue;
   }
   root.addView(row(line),-1,-2);
  }
 }
 LinearLayout bar(String line){
  var outer=new LinearLayout(p);outer.setGravity(17);outer.setPadding(dp(12),dp(18),dp(12),0);
  var tabs=new LinearLayout(p);tabs.setPadding(dp(4),dp(4),dp(4),dp(4));tabs.setBackground(glass(surface));tabs.setElevation(dp(5));
  outer.addView(tabs,new LinearLayout.LayoutParams(0,dp(56),1));
  for(String cell:line.split("\\|")){
   String[] f=cell.split("\t");
   boolean selected=f[0].equals("selected");
   int color=selected?blue:white;
   if(f[1].equals("Search")){
    var search=image("Search","Search",22,color);
    search.setBackground(glass(selected?highlight:surface));search.setElevation(dp(5));bind(search,f[2]);
    var lp=new LinearLayout.LayoutParams(dp(56),dp(56));lp.leftMargin=dp(12);outer.addView(search,lp);
   }else{
    var tab=new LinearLayout(p);tab.setOrientation(1);tab.setGravity(17);
    if(selected)tab.setBackground(rounded(highlight,30));
    tab.addView(image(f[1],null,22,color),-1,dp(26));
    var title=label(f[1],12,color);title.setTypeface(Typeface.DEFAULT);tab.addView(title);
    tab.setSelected(selected);bind(tab,f[2]);tabs.addView(tab,new LinearLayout.LayoutParams(0,-1,1));
   }
  }
  return outer;
 }
 void menu(View anchor,String current){
  var panel=new LinearLayout(p);panel.setOrientation(1);panel.setPadding(dp(9),dp(8),dp(9),dp(8));
  var popup=new PopupWindow(panel,dp(220),-2,true);
  popup.setBackgroundDrawable(rounded(surface,26));popup.setOutsideTouchable(true);popup.setElevation(dp(16));
  for(String option:new String[]{"Calls","Missed","Unknown"}){
   int index=option.equals("Calls")?0:option.equals("Missed")?1:2;
   var item=label((current.equals(option)?"✓   ":"     ")+(index==2?"Unknown Callers":option),17,white);
   item.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);item.setPadding(dp(10),0,0,0);
   if(current.equals(option))item.setBackground(rounded(highlight,18));
   item.setOnClickListener(v->{popup.dismiss();p.dispatch("filter:"+index);});panel.addView(item,-1,dp(48));
  }
  popup.showAsDropDown(anchor,0,dp(6),Gravity.END);
 }
 View avatar(String name,int size){
  String[] words=name.trim().split("\\s+");
  String initials="";
  if(!name.isBlank()&&Character.isLetter(name.codePointAt(0))){
   initials=name.substring(0,name.offsetByCodePoints(0,1));
   String last=words[words.length-1];
   if(words.length>1)initials+=last.substring(0,last.offsetByCodePoints(0,1));
  }
  var v=label(initials.toUpperCase(Locale.ROOT),size*2/5,Color.WHITE);
  int[] colors={0xff637ab0,0xff9778b7,0xff588b97,0xff738aa1,0xffa87b82};
  var bg=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xffb3bccd,colors[Math.floorMod(name.hashCode(),5)]});
  bg.setCornerRadius(dp(size));v.setBackground(bg);
  if(initials.isEmpty())return image("Contacts","",size,0xff949ba9);
  return v;
 }
 View favorites(String line){
  var sc=new HorizontalScrollView(p);sc.setHorizontalScrollBarEnabled(false);
  var strip=new LinearLayout(p);sc.addView(strip);
  for(String cell:line.split("\\|")){
   if(cell.equals("favorites"))continue;
   var f=cell.split("\t",-1);
   var box=new LinearLayout(p);box.setOrientation(1);box.setGravity(17);
   box.addView(avatar(f[1],52),dp(52),dp(52));
   box.addView(label(f[1].split(" ")[0],13,white),dp(68),dp(26));
   box.setOnClickListener(v->p.showDetails(f));strip.addView(box,dp(72),dp(86));
  }
  return sc;
 }
 View contact(String[] f){
  var r=new LinearLayout(p);r.setGravity(Gravity.CENTER_VERTICAL);
  r.setPadding(0,dp(8),0,dp(8));r.addView(avatar(f[1],40),dp(40),dp(40));
  var box=new LinearLayout(p);box.setOrientation(1);box.setPadding(dp(12),0,dp(4),0);
  var name=label(f[1],16,f[0].equals("miss")?0xffff453a:white);name.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
  name.setGravity(Gravity.START);box.addView(name,-1,dp(24));
  var detail=label(f[3],14,grey);detail.setGravity(Gravity.START);box.addView(detail,-1,dp(21));
  r.addView(box,new LinearLayout.LayoutParams(0,-2,1));
  r.setOnClickListener(v->p.showDetails(f));
  if(!f[2].isEmpty()){
   var call=image("Calls","Call "+f[1],16,white);call.setBackground(glass(surface));
   bind(call,"call:"+f[2]);r.addView(call,dp(40),dp(40));
  }
  return r;
 }
 boolean compactCall(){
  return p.getResources().getConfiguration().screenHeightDp<680 || Arrays.stream(rows).anyMatch(s->s.startsWith("digit\t"));
 }
 View controls(String line){
  var strip=new LinearLayout(p);strip.setGravity(Gravity.CENTER);
  var cfg=p.getResources().getConfiguration();
  int cell=Math.min(118,(cfg.screenWidthDp-32)/3);
  int size=Math.min(compactCall()?62:80,Math.round(cell*.72f));
  for(String part:line.split("\\|")){
   var f=part.split("\t",-1);
   if(f[0].equals("gap")){strip.addView(new Space(p),dp(cell),1);continue;}
   String title=f[1],action=f[2];
   boolean selected=Set.of("Unmute","Speaker","Resume").contains(title);
   String symbol=title.equals("Resume")?"resume":action.equals("tones")?"Keypad":action;
   int color=switch(action){
    case "reject","end" -> 0xfffa3534;
    case "answer" -> 0xff25ca55;
    default -> selected?Color.WHITE:0x4778919c;
   };
   var group=new LinearLayout(p);group.setOrientation(1);group.setGravity(17);
   var button=image(symbol,null,Math.round(size*(action.equals("end")?.48f:.39f)),selected?0xff142331:white);
   button.setBackground(glass(color));
   group.addView(button,dp(size),dp(size));
   group.addView(label(title,14,white),-1,dp(29));
   if(action.equals("disabled")){group.setEnabled(false);group.setAlpha(.44f);}
   else bind(group,action);
   strip.addView(group,dp(cell),dp(size+(compactCall()?31:44)));
  }
  return strip;
 }
 View row(String line){
  if(line.startsWith("control\t"))return controls(line);
  if(line.startsWith("tab\t")||line.startsWith("selected\t"))return bar(line);
  if(line.startsWith("favorites|"))return favorites(line);
  if(line.startsWith("contact\t")||line.startsWith("person\t")||line.startsWith("miss\t"))return contact(line.split("\t",-1));
  var r=new LinearLayout(p);r.setGravity(17);
  var config=p.getResources().getConfiguration();
  // Keep the full-screen keypad together, reserving height for the number and navigation.
  int column=Math.min(100,Math.min((config.screenWidthDp-32)/3,config.screenWidthDp*26/100));
  int pitch=Math.max(50,Math.min(column*88/100,(config.screenHeightDp-285)/5));
  int diameter=Math.max(48,pitch*81/100);
  if(line.startsWith("title\t")){
   String[] f=line.split("[\t|]");
   var title=label(f[1],32,white);title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);title.setTypeface(Typeface.DEFAULT_BOLD);
   r.addView(title,new LinearLayout.LayoutParams(0,dp(64),1));
   if(f.length>2){
    var button=image(f[4],f[4].equals("menu")?"Filter calls":"Add contact",18,white);
    button.setBackground(glass(surface));button.setElevation(dp(3));
    if(f[4].equals("menu"))button.setOnClickListener(v->menu(v,f[3]));else bind(button,f[4]);
    r.addView(button,dp(46),dp(46));
   }
   return r;
  }
  for(String cell:line.split("\\|")){
   var f=cell.split("\t",-1);
   String kind=f[0],text=f[1],action=f.length>2?f[2]:"";
   var v=label(text,17,white);View control=v;
   int h=42,w=0,margin=3;float weight=1;
   switch(kind){
    case "section":
     v.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);v.setTypeface(Typeface.DEFAULT_BOLD);v.setTextSize(22);h=46;break;
    case "center":
     digits=text;v.setTextSize(text.length()>13?22:32);v.setEllipsize(TextUtils.TruncateAt.START);h=52;break;
    case "caption":
     v.setTextColor(active?0xdfffffff:grey);h=32;
     if(active&&text.equals("Connected")&&Telecom.instance!=null&&Telecom.instance.primary!=null){
      long since=Telecom.instance.primary.getDetails().getConnectTimeMillis();
      if(since>0){
       var timer=new Chronometer(p);
       timer.setBase(android.os.SystemClock.elapsedRealtime()-Math.max(0,System.currentTimeMillis()-since));
       timer.setGravity(17);timer.setTextColor(0xdfffffff);timer.setTextSize(19);timer.start();control=timer;
      }
     }
     break;
    case "link":v.setTextColor(blue);h=32;break;
    case "digit":case "green":case "red":case "erase":case "blank":
     h=w=diameter;
     weight=0;margin=0;
     if(kind.equals("digit")){
      var box=new LinearLayout(p);box.setOrientation(1);box.setGravity(17);
      box.setBackground(glass(active?0x55596777:key));
      int font=Math.min(33,diameter/2);
      v.setTextSize(font);v.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
      if(text.equals("*")){v.setText("✱");v.setTextSize(font*.8f);}
      box.addView(v,-1,dp(font+2));
      if(!text.equals("*")&&!text.equals("#")){
       var sub=label(f[3],10,grey);
       sub.setLetterSpacing(0);box.addView(sub,-1,dp(12));
      }
      box.setContentDescription(text+" "+f[3]);control=box;
      if(action.equals("key:0"))box.setOnLongClickListener(view->{p.dispatch("key:+");return true;});
     }else if(kind.equals("green")||kind.equals("red")){
      control=image(action,text,Math.round(w*.47f),Color.WHITE);
      control.setBackground(glass(kind.equals("green")?0xff21c75a:0xffff3930));

     }else if(kind.equals("erase")){
      if(digits.isEmpty()){control=new Space(p);break;}
      control=image("del","Delete digit",22,white);
      control.setOnLongClickListener(view->{p.dispatch("clear");return true;});
     }
     break;
   }
   if(!(control instanceof Space))bind(control,action);
   var lp=new LinearLayout.LayoutParams(dp(w),dp(h),weight);
   if(w>0){
    FrameLayout slot=new FrameLayout(p);
    slot.addView(control,new FrameLayout.LayoutParams(dp(w),dp(h),Gravity.CENTER));
    r.addView(slot,dp(column),dp(pitch));
    continue;
   }
   int vertical=dp(4);
   lp.setMargins(dp(margin),vertical,dp(margin),vertical);r.addView(control,lp);
  }
  return r;
 }
}
