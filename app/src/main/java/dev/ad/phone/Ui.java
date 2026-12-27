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
 IndexBar indexBar;
 String[] rows;
 GlassStage glassStage;
 FrameLayout contentStage;
 LinearLayout currentPage;
 LinearLayout tabBar;
 FrameLayout pillTrack;
 View pillIndicator;
 LinearLayout pillTabs;
 final LinearLayout[] tabItems=new LinearLayout[3];
 final ImageView[] tabIcons=new ImageView[3];
 final TextView[] tabLabels=new TextView[3];
 ImageView searchBtn;
 int lastTab=-1,activeTab=-1;
 String lastFilterTitle="";
 boolean wasActive=false,wasIncoming=false,wasTones=false;
 EditText keypadDigits;
 TextView keypadSub;
 View keypadErase;
 boolean syncingDigits=false;
 String lastBanner="";
 private String posterNumber="";
 private java.util.concurrent.CompletableFuture<CallPosters.Result> callPhoto;
 boolean buildingKeypad=false;
 final class PageAdapter extends BaseAdapter {
  String[] data;
  int first,count;
  PageAdapter(String[] data,int first,int end){replace(data,first,end);}
  void replace(String[] next,int from,int end){
   data=next;first=from;count=end-from;
   notifyDataSetChanged();
  }
  public int getCount(){return count;}
  public String getItem(int pos){return data[first+pos];}
  public long getItemId(int pos){return pos;}
  public View getView(int pos,View v,ViewGroup parent){return row(getItem(pos));}
 }
 final boolean dark;
 int white,grey,blue,surface,key,highlight;
 boolean active;
 Ui(Phone phone){
  p=phone;root=new LinearLayout(p);root.setOrientation(1);
  dark=switch(p.getSharedPreferences("calling",0).getString("theme","System")){
   case "Light" -> false;
   case "Dark" -> true;
   default -> (p.getResources().getConfiguration().uiMode&48)==32;
  };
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
  if(!"key".equals(v.getTag()))Motion.attachPress(v,0.91f,0.76f);
  v.setOnClickListener(a->{
   a.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
   if(action.startsWith("key:")&&action.length()==5&&p.tones!=null)p.tones.play(action.charAt(4));
   if(keypadDigits!=null&&(action.startsWith("key:")||action.equals("del"))){
    if(handleKeypadEdit(action))return;
   }
   p.dispatch(action);
  });
 }
 static final class DigitGap extends android.text.style.MetricAffectingSpan {
  public void updateDrawState(TextPaint p){p.setLetterSpacing(.22f);}
  public void updateMeasureState(TextPaint p){updateDrawState(p);}
 }
 static void styleDigits(EditText field){
  Editable ed=field.getText();
  for(var gap:ed.getSpans(0,ed.length(),DigitGap.class))ed.removeSpan(gap);
  String raw=ed.toString();
  field.setTextSize(raw.length()>13?22:32);
  if(!raw.matches("[+]?[0-9]{5,15}"))return;
  String formatted=android.telephony.PhoneNumberUtils.formatNumber(raw,Locale.getDefault().getCountry());
  if(formatted==null||!formatted.replaceAll("[^+0-9]","").equals(raw))return;
  int i=0;
  for(char ch:formatted.toCharArray()){
   if(i>=raw.length())break;
   if(ch==raw.charAt(i))i++;
   else if(i>0&&ed.getSpans(i-1,i,DigitGap.class).length==0)
    ed.setSpan(new DigitGap(),i-1,i,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  }
 }
 boolean handleKeypadEdit(String action){
  Editable ed=keypadDigits.getText();
  if(ed==null)return false;
  int len=ed.length();
  int selStart=Math.max(0,Math.min(len,keypadDigits.getSelectionStart()));
  int selEnd=Math.max(0,Math.min(len,keypadDigits.getSelectionEnd()));
  int s=Math.min(selStart,selEnd),e=Math.max(selStart,selEnd);
  if(s==len&&e==len)return false;
  String nextText;int nextCursor;
  if(action.startsWith("key:")){
   String ins=action.substring(4);
   nextText=ed.subSequence(0,s).toString()+ins+ed.subSequence(e,len).toString();
   nextCursor=Math.min(100,s+ins.length());
  }else{
   if(s!=e){
    nextText=ed.subSequence(0,s).toString()+ed.subSequence(e,len).toString();
    nextCursor=s;
   }else if(s>0){
    nextText=ed.subSequence(0,s-1).toString()+ed.subSequence(s,len).toString();
    nextCursor=s-1;
   }else return true;
  }
  if(nextText.length()>100)nextText=nextText.substring(0,100);
  syncingDigits=true;
  keypadDigits.setText(nextText);
  keypadDigits.setSelection(Math.min(nextCursor,keypadDigits.length()));
  syncingDigits=false;
  p.dispatch("set:"+nextText);
  return true;
 }
 ImageView image(String symbol,String description,int size,int color){
  ImageView v=new ImageView(p);
  v.setContentDescription(description);v.setScaleType(ImageView.ScaleType.CENTER);
  v.setImageDrawable(new Glyph(symbol,color,dp(size)));return v;
 }
 long ringId;
 int parseTab(String line){
  String[] cells=line.split("\\|");
  for(int i=0;i<cells.length;i++){
   if(cells[i].startsWith("selected\t"))return i;
  }
  return 0;
 }
 void showEnd(String duration){
  root.setForeground(null);
  root.removeAllViews();
  root.setContentDescription(duration);
  if(root.getBackground() instanceof PosterArt art){
   art.ended=duration;
   art.invalidateSelf();
  }
 }
 void show(String screen){
  int old=list==null?0:list.getFirstVisiblePosition();
  int y=list==null||list.getChildCount()==0?0:list.getChildAt(0).getTop();
  var next=screen.split("\n");
  boolean editing=input!=null&&input.hasFocus()&&Arrays.asList(next).contains("input");
  boolean isCall=screen.startsWith("caller\t");
  if(isCall&&Arrays.asList(next).contains("incoming")&&Arrays.equals(rows,next)&&ringId==(Telecom.instance==null?0:Telecom.instance.id))return;
  colors(isCall);
  root.setForeground(isCall&&Arrays.asList(next).contains("incoming")&&p.getSharedPreferences("calling",0).getBoolean("edge",false)?new EdgeLight(root):null);
  if(editing&&list!=null){
   rows=next;
   ((PageAdapter)list.getAdapter()).replace(next,Arrays.asList(next).indexOf("list")+1,Arrays.asList(next).indexOf("stop"));
   return;
  }
  if(!isCall){
   callPhoto=null;posterNumber="";
   int newTab=next.length>0?parseTab(next[next.length-1]):0;
   String banner=next.length>0&&next[0].startsWith("link\t")?next[0]:"";
   if(tabBar!=null&&!wasActive&&lastTab==2&&newTab==2&&banner.equals(lastBanner)&&keypadDigits!=null){
    String newDigits="",subLine="caption\t ";
    for(String line:next){
     if(line.startsWith("center\t"))newDigits=line.substring(7);
     else if(line.startsWith("match\t")||line.startsWith("link\tAdd")||line.startsWith("caption\t"))subLine=line;
    }
    boolean changed=!digits.equals(newDigits);
    digits=newDigits;
    if(!keypadDigits.getText().toString().equals(newDigits)){
     int sel=keypadDigits.getSelectionStart();
     boolean atEnd=sel<0||sel>=keypadDigits.length();
     syncingDigits=true;
     keypadDigits.setText(newDigits);
     keypadDigits.setSelection(atEnd?newDigits.length():Math.min(sel,newDigits.length()));
     syncingDigits=false;
    }
    if(changed){
     styleDigits(keypadDigits);
     if(!newDigits.isEmpty())Motion.pulseText(keypadDigits);
    }
    updateKeypadSub(subLine);
    Motion.toggleSpring(keypadErase,!newDigits.isEmpty());
    rows=next;
    return;
   }
   rows=next;digits="";
   String filterTitle="";
   for(String line:next){
    if(line.startsWith("title\t")){filterTitle=line;break;}
   }
   boolean tabChanged=!wasActive&&lastTab!=-1&&lastTab!=newTab;
   boolean filterChanged=!wasActive&&lastTab==0&&newTab==0&&!lastFilterTitle.isEmpty()&&!filterTitle.equals(lastFilterTitle);
   if(!wasActive&&!tabChanged&&!filterChanged&&list!=null&&lastTab==newTab&&banner.equals(lastBanner)){
    int nextList=Arrays.asList(next).indexOf("list");
    int nextStop=Arrays.asList(next).indexOf("stop");
    if(nextList>=0&&nextStop>nextList){
     if(indexBar!=null)indexBar.index(rows,nextList+1,nextStop);
     ((PageAdapter)list.getAdapter()).replace(next,nextList+1,nextStop);
     return;
    }
   }
   boolean crossFade=tabChanged||filterChanged;
   if(wasActive||tabBar==null||contentStage==null||glassStage==null){
    root.removeAllViews();
    root.setContentDescription(null);
    glassStage=new GlassStage(p);
    contentStage=new FrameLayout(p);
    glassStage.addView(contentStage,new FrameLayout.LayoutParams(-1,-1));
    currentPage=null;
    buildTabBar(rows[rows.length-1]);
    tabBar.setPadding(dp(12),dp(10),dp(12),dp(10));
    glassStage.addView(tabBar,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
    glassStage.attach(contentStage,tabBar,pillTrack,searchBtn,dp(22));
    root.addView(glassStage,new LinearLayout.LayoutParams(-1,0,1));
   }
   LinearLayout oldPage=crossFade?currentPage:null;
   if(oldPage!=null){
    oldPage.setEnabled(false);
    oldPage.setOnTouchListener((v,e)->true);
   }else{
    contentStage.removeAllViews();
   }
   LinearLayout newPage=new LinearLayout(p);newPage.setOrientation(LinearLayout.VERTICAL);
   contentStage.addView(newPage,new FrameLayout.LayoutParams(-1,-1));
   currentPage=newPage;
   list=null;input=null;indexBar=null;keypadDigits=null;keypadSub=null;keypadErase=null;
   buildingKeypad=(newTab==2);
   LinearLayout padPage=newPage;
   if(buildingKeypad){
    int hand=CallFilter.prefs(p).getInt("hand",0);
    if(p.getResources().getConfiguration().screenHeightDp<560){
     var scroll=new ScrollView(p);scroll.setFillViewport(true);scroll.setClipToPadding(false);
     scroll.setPadding(0,0,0,dp(78));
     padPage=new LinearLayout(p);padPage.setOrientation(1);
     scroll.addView(padPage,-1,-2);newPage.addView(scroll,-1,-1);
    }
    int inset=hand==0?0:dp(Math.max(0,p.getResources().getConfiguration().screenWidthDp-32-246));
    padPage.setPadding(hand==2?inset:0,0,hand==1?inset:0,0);
   }
   for(int i=0;i<rows.length-1;i++){
    String line=rows[i];
    if(line.equals("space")){
     boolean belowPad=i==rows.length-2;
     padPage.addView(new Space(p),new LinearLayout.LayoutParams(-1,0,belowPad?.55f:1f));
     continue;
    }
    if(line.equals("input")){
     input=new EditText(p);input.setSingleLine();input.setTextColor(white);input.setHintTextColor(grey);input.setHint("Search names or numbers");input.setText(p.query);
     input.setPadding(dp(18),0,dp(18),0);input.setBackground(glass(surface));
     input.addTextChangedListener(new TextWatcher(){
      public void beforeTextChanged(CharSequence s,int a,int b,int c){}
      public void onTextChanged(CharSequence s,int a,int b,int c){}
      public void afterTextChanged(Editable s){p.query=s.toString();p.dispatch("search:"+s);}
     });newPage.addView(input,-1,dp(48));continue;
    }
    if(line.equals("list")){
     int start=i+1,end=Arrays.asList(rows).indexOf("stop");i=end;
     list=new ListView(p);list.setDivider(null);list.setVerticalScrollBarEnabled(false);
     list.setClipToPadding(false);list.setPadding(0,0,newTab==1?dp(26):0,dp(90));
     list.setOnScrollListener(new AbsListView.OnScrollListener(){
      public void onScrollStateChanged(AbsListView view,int scrollState){if(glassStage!=null)glassStage.invalidate();}
      public void onScroll(AbsListView view,int first,int visible,int total){if(glassStage!=null)glassStage.invalidate();}
     });
     list.setAdapter(new PageAdapter(rows,start,end));
     if(newTab==1){
      var listWrap=new FrameLayout(p);
      listWrap.addView(list,new FrameLayout.LayoutParams(-1,-1));
      var bubble=label("",26,white);
      bubble.setTypeface(Typeface.DEFAULT_BOLD);
      bubble.setBackground(glass(dark?0xd8282830:0xe8f4f4f8));
      bubble.setElevation(dp(8));
      bubble.setVisibility(View.INVISIBLE);bubble.setAlpha(0f);bubble.setScaleX(0.85f);bubble.setScaleY(0.85f);
      var blp=new FrameLayout.LayoutParams(dp(52),dp(52),Gravity.END|Gravity.TOP);
      blp.rightMargin=dp(38);
      listWrap.addView(bubble,blp);
      indexBar=new IndexBar(p,blue,dp(10));
      indexBar.index(rows,start,end);
      indexBar.listener=new IndexBar.Listener(){
       public void onScrub(char letter,int pos,float fingerY){
        if(pos>=0){list.setSelectionFromTop(pos,0);if(glassStage!=null)glassStage.invalidate();}
        bubble.setText(String.valueOf(letter));
        int maxY=Math.max(0,listWrap.getHeight()-dp(146));
        float targetY=Math.max(dp(4),Math.min(maxY,fingerY-dp(18)));
        bubble.setTranslationY(targetY);
        Motion.toggleSpring(bubble,true);
       }
       public void onRelease(){
        Motion.toggleSpring(bubble,false);
       }
      };
      var ilp=new FrameLayout.LayoutParams(dp(28),-1,Gravity.END);
      ilp.topMargin=dp(8);ilp.bottomMargin=dp(86);
      listWrap.addView(indexBar,ilp);
      newPage.addView(listWrap,new LinearLayout.LayoutParams(-1,0,1));
     }else{
      newPage.addView(list,new LinearLayout.LayoutParams(-1,0,1));
     }
     if(!crossFade)list.setSelectionFromTop(old,y);
     continue;
    }
    padPage.addView(row(line),-1,-2);
   }
   if(newTab==2&&padPage==newPage)newPage.addView(new Space(p),-1,dp(84));
   buildingKeypad=false;
   int prevTab=lastTab;
   lastTab=newTab;activeTab=newTab;lastFilterTitle=filterTitle;lastBanner=banner;wasActive=false;wasIncoming=false;wasTones=false;
   updateTabBar(newTab,tabChanged);
   // A call can replace the entire stage before a slide finishes.
   FrameLayout owner=contentStage;
   Runnable removeOld=()->{if(oldPage!=null&&oldPage.getParent()==owner)owner.removeView(oldPage);};
   if(tabChanged){
    if(newTab==3||prevTab==3){
     if(oldPage!=null)Motion.springSlideOut(oldPage,0f,-dp(14),0.975f,removeOld);
     Motion.springSlideIn(newPage,0f,dp(20),0.975f,0);
    }else{
     float dir=newTab>prevTab?1f:-1f;
     if(oldPage!=null)Motion.springSlideOut(oldPage,-dir*dp(32),0f,0.975f,removeOld);
     Motion.springSlideIn(newPage,dir*dp(36),0f,0.975f,0);
    }
   }else if(filterChanged){
    if(oldPage!=null)Motion.springSlideOut(oldPage,0f,-dp(12),0.98f,removeOld);
    Motion.springSlideIn(newPage,0f,dp(16),0.98f,0);
   }
   return;
  }
  rows=next;digits="";
  boolean prevActive=wasActive,prevIncoming=wasIncoming,prevTones=wasTones;
  tabBar=null;glassStage=null;contentStage=null;currentPage=null;lastTab=-1;activeTab=-1;lastFilterTitle="";keypadDigits=null;keypadSub=null;keypadErase=null;lastBanner="";buildingKeypad=false;
  list=null;input=null;indexBar=null;root.removeAllViews();
  root.setContentDescription(null);
  boolean incoming=Arrays.asList(rows).contains("incoming");
  boolean isTones=Arrays.stream(rows).anyMatch(s->s.startsWith("digit\t"));
  String name=rows[0].substring(7);
  boolean posterTitle=incoming||!compactCall();
  PosterArt art=new PosterArt(name,incoming,posterTitle,!incoming);
  root.setBackground(art);
  Telecom t=Telecom.instance;
  ringId=t==null?0:t.id;
  String number=Telecom.number(t==null?null:t.primary);
  if(callPhoto==null||!number.equals(posterNumber)){
   posterNumber=number;
   callPhoto=CallPosters.request(p,number);
  }
  var ready=callPhoto.getNow(null);
  if(ready!=null)art.apply(ready);
  else{
   art.loading=true;
   callPhoto.thenAcceptAsync(result->{
    if(root.getBackground()==art&&!p.isDestroyed())art.apply(result);
   },p.getMainExecutor());
  }
  wasActive=true;wasIncoming=incoming;wasTones=isTones;
  if(incoming){
   Incoming.show(this,name);
   if(!prevActive){
    long stagger=0;
    for(int i=0;i<root.getChildCount();i++){
     View child=root.getChildAt(i);
     if(!(child instanceof Space)){Motion.springSlideIn(child,0f,dp(24),0.96f,stagger);stagger+=22L;}
    }
   }
   return;
  }
  long stagger=0;
  for(int i=0;i<rows.length;i++){
   String line=rows[i];
   if(line.equals("foot")){
    root.addView(new Space(p),-1,dp(compactCall()?8:48));continue;
   }
   if(line.startsWith("caller\t")){
    if(posterTitle){
     root.addView(new Space(p),-1,dp(32));continue;
    }
    var caller=label(line.substring(7),36,white);
    caller.setTypeface(Typeface.create("sans-serif-medium",0));
    caller.setAutoSizeTextTypeUniformWithConfiguration(17,36,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    caller.setGravity(Gravity.CENTER);
    root.addView(new Space(p),-1,dp(compactCall()?8:84));
    root.addView(caller,-1,dp(52));continue;
   }
   if(line.equals("space")){
    root.addView(new Space(p),new LinearLayout.LayoutParams(-1,0,1f));
    continue;
   }
   if(line.equals("record")){
    boolean running=CallRecorder.active();
    var button=label(running?"■  Stop recording":"●  Record",15,white);
    button.setBackground(glass(running?0xe6cb252d:0x55303038));
    if(!running){
     var text=new android.text.SpannableString(button.getText());
     text.setSpan(new android.text.style.ForegroundColorSpan(0xffff453a),0,1,0);
     button.setText(text);
    }
    bind(button,"record");
    var params=new LinearLayout.LayoutParams(dp(running?178:120),dp(46));
    params.gravity=Gravity.CENTER_HORIZONTAL;params.bottomMargin=dp(6);
    root.addView(button,params);continue;
   }
   View v=row(line);
   root.addView(v,-1,-2);
   if(!prevActive){
    Motion.springSlideIn(v,0f,dp(24),0.96f,stagger);stagger+=22L;
   }else if((prevIncoming!=incoming||prevTones!=isTones)&&(line.startsWith("control\t")||line.startsWith("digit\t")||line.startsWith("blank\t"))){
    Motion.springSlideIn(v,0f,dp(24),0.96f,stagger);stagger+=22L;
   }
  }
 }
 int glassBarTint(){return dark?0x99202026:0xb8f4f4f8;}
 int glassSearchSelected(){return dark?0xbb36363e:0xd4e2e2ea;}
 int pillHighlight(){return dark?0x8852525c:0x99dcdce4;}
 void buildTabBar(String line){
  tabBar=new LinearLayout(p);tabBar.setGravity(17);tabBar.setPadding(dp(12),dp(10),dp(12),dp(10));
  pillTrack=new FrameLayout(p);pillTrack.setPadding(dp(4),dp(4),dp(4),dp(4));
  pillTrack.setBackground(glass(glassBarTint()));pillTrack.setElevation(dp(6));
  pillIndicator=new View(p);pillIndicator.setBackground(rounded(dark?0x34ffffff:0x20000000,26));
  pillTrack.addView(pillIndicator,new FrameLayout.LayoutParams(0,-1));
  pillTabs=new LinearLayout(p);pillTabs.setOrientation(LinearLayout.HORIZONTAL);
  pillTrack.addView(pillTabs,new FrameLayout.LayoutParams(-1,-1));
  tabBar.addView(pillTrack,new LinearLayout.LayoutParams(0,dp(56),1));
  String[] cells=line.split("\\|");
  int idx=0;
  for(String cell:cells){
   String[] f=cell.split("\t");
   boolean selected=f[0].equals("selected");
   int color=selected?blue:white;
   if(f[1].equals("Search")){
    searchBtn=image("Search","Search",22,color);
    searchBtn.setBackground(glass(selected?glassSearchSelected():glassBarTint()));searchBtn.setElevation(dp(6));bind(searchBtn,f[2]);
    var lp=new LinearLayout.LayoutParams(dp(56),dp(56));lp.leftMargin=dp(12);tabBar.addView(searchBtn,lp);
   }else if(idx<3){
    var tab=new LinearLayout(p);tab.setOrientation(1);tab.setGravity(17);
    var icon=image(f[1],null,22,color);
    tab.addView(icon,-1,dp(26));
    var title=label(f[1],12,color);title.setTypeface(Typeface.DEFAULT);tab.addView(title);
    tab.setSelected(selected);bind(tab,f[2]);
    tabItems[idx]=tab;tabIcons[idx]=icon;tabLabels[idx]=title;
    pillTabs.addView(tab,new LinearLayout.LayoutParams(0,-1,1));
    idx++;
   }
  }
  pillTrack.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
   int tabW=pillTabs.getWidth()/3;
   if(tabW>0){
    var lp=pillIndicator.getLayoutParams();
    boolean widthChanged=lp.width!=tabW;
    if(widthChanged){lp.width=tabW;pillIndicator.setLayoutParams(lp);}
    if(!Motion.isPillRunning(pillIndicator)&&(widthChanged||r-l!=or-ol)){
     if(activeTab>=0&&activeTab<3){
      pillIndicator.setTranslationX(activeTab*tabW);
      pillIndicator.setAlpha(1f);pillIndicator.setScaleX(1f);pillIndicator.setScaleY(1f);
     }else if(activeTab==3){
      pillIndicator.setAlpha(0f);
     }
    }
   }
  });
 }
 void updateTabBar(int newTab,boolean animate){
  if(tabBar==null||pillTabs==null||pillIndicator==null)return;
  String[] names={"Calls","Contacts","Keypad"};
  for(int i=0;i<3;i++){
   if(tabItems[i]==null)continue;
   boolean selected=(i==newTab);
   int color=selected?blue:white;
   tabItems[i].setSelected(selected);
   tabIcons[i].setImageDrawable(new Glyph(names[i],color,dp(22)));
   tabLabels[i].setTextColor(color);
  }
  if(searchBtn!=null){
   boolean s=(newTab==3);
   searchBtn.setImageDrawable(new Glyph("Search",s?blue:white,dp(22)));
   searchBtn.setBackground(glass(s?glassSearchSelected():glassBarTint()));
   if(animate&&s)Motion.bounceIcon(searchBtn);
  }
  int tabW=pillTabs.getWidth()/3;
  if(newTab<3){
   if(tabW>0){
    var lp=pillIndicator.getLayoutParams();
    if(lp.width!=tabW){lp.width=tabW;pillIndicator.setLayoutParams(lp);}
    Motion.liquidPill(pillIndicator,newTab*tabW,animate);
   }
   if(animate&&tabIcons[newTab]!=null)Motion.bounceIcon(tabIcons[newTab]);
  }else{
   Motion.hidePill(pillIndicator,animate);
  }
 }
 void updateKeypadSub(String line){
  if(keypadSub==null)return;
  if(p.emergency(digits)){
   keypadSub.setText("Emergency call");
   keypadSub.setTextColor(0xffff453a);
   keypadSub.setOnClickListener(null);
   keypadSub.setClickable(false);
   Motion.toggleSpring(keypadSub,true);
   return;
  }
  if(line.startsWith("match\t")){
   String[] f=line.split("\t",-1);
   String cname=f.length>1?f[1]:"";
   String cnum=f.length>2?f[2]:"";
   boolean exact=f.length>3&&f[3].equals("1");
   String ckey=f.length>4?f[4]:"";
   String formatted=android.telephony.PhoneNumberUtils.formatNumber(cnum,Locale.getDefault().getCountry());
   if(formatted==null||formatted.isBlank())formatted=cnum;
   keypadSub.setText(exact?cname:cname+"  ·  "+formatted);
   keypadSub.setTextColor(blue);
   keypadSub.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
   Motion.attachPress(keypadSub,0.92f,0.78f);
   keypadSub.setOnClickListener(v->{
    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    if(exact)p.showDetails(new String[]{"contact",cname,cnum,cnum,ckey});
    else p.dispatch("set:"+cnum);
   });
   Motion.toggleSpring(keypadSub,true);
  }else if(line.startsWith("link\t")){
   keypadSub.setText("Add to Contacts");
   keypadSub.setTextColor(blue);
   keypadSub.setTypeface(Typeface.DEFAULT);
   Motion.attachPress(keypadSub,0.92f,0.78f);
   keypadSub.setOnClickListener(v->{
    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    p.dispatch("add");
   });
   Motion.toggleSpring(keypadSub,true);
  }else{
   Motion.toggleSpring(keypadSub,false);
  }
 }
 void menu(View anchor,String current){
  var panel=new LinearLayout(p);panel.setOrientation(1);panel.setPadding(dp(8),dp(8),dp(8),dp(8));
  var bg=rounded(dark?0xf01e1e24:0xf5f8f8fc,22);
  bg.setStroke(Math.max(1,dp(1)),dark?0x38ffffff:0x22000000);
  panel.setBackground(bg);panel.setClipToOutline(true);panel.setElevation(dp(16));
  panel.setAlpha(0f);panel.setScaleX(0.84f);panel.setScaleY(0.84f);
  var popup=new PopupWindow(panel,dp(220),-2,true);
  popup.setAnimationStyle(0);
  popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
  popup.setOutsideTouchable(true);popup.setElevation(0);
  for(String option:new String[]{"Calls","Missed","Unknown"}){
   int index=option.equals("Calls")?0:option.equals("Missed")?1:2;
   var item=label((current.equals(option)?"✓   ":"     ")+(index==2?"Unknown Callers":option),17,white);
   item.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);item.setPadding(dp(12),0,0,0);
   if(current.equals(option))item.setBackground(rounded(dark?0x28ffffff:0x16000000,14));
   Motion.attachRow(item,highlight,dp(14));
   item.setOnClickListener(v->{
    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    Motion.springPopOut(panel,()->{popup.dismiss();p.dispatch("filter:"+index);});
   });
   panel.addView(item,-1,dp(48));
  }
  panel.addView(new Space(p),-1,dp(6));
  for(String action:new String[]{"Edit Recents","History","Block & Filter","Manage Contacts","Settings"}){
   var item=label(action,16,white);item.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
   item.setPadding(dp(12),0,0,0);Motion.attachRow(item,highlight,dp(14));
   item.setOnClickListener(v->{
    popup.dismiss();
    if(active)return;
    switch(action){
     case "Edit Recents" -> RecentEditor.show(p);
     case "Manage Contacts" -> p.showSheet(new ActionSheet(p,"Manage Contacts",null,List.of(
      ActionSheet.Option.of("View & Edit Contacts",()->p.dispatch("tab:1")),
      ActionSheet.Option.of("New Contact",()->p.editContact("","","")),
      ActionSheet.Option.of("Review Duplicates",()->Duplicates.review(p)),
      ActionSheet.Option.of("Groups & Bulk Share",()->ContactLists.open(p,null)),
      ActionSheet.Option.of("Contact Accounts",()->{
       try{p.startActivity(new android.content.Intent(android.provider.Settings.ACTION_SYNC_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_AUTHORITIES,new String[]{android.provider.ContactsContract.AUTHORITY}));}
       catch(RuntimeException e){p.message("Account settings unavailable");}
      }),
      ActionSheet.Option.of("Contacts App",()->{
       try{p.startActivity(new android.content.Intent(android.content.Intent.ACTION_MAIN)
        .addCategory(android.content.Intent.CATEGORY_APP_CONTACTS));}
       catch(RuntimeException unavailable){p.dispatch("tab:1");}
      }))));
     case "History","Block & Filter" -> {p.settings();if(p.settingsPage!=null)p.settingsPage.navigate(action);}
     default -> p.settings();
    }
   });
   panel.addView(item,-1,dp(46));
  }
  popup.showAsDropDown(anchor,0,dp(8),Gravity.END);
  panel.post(()->Motion.springPopIn(panel));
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
  var order=p.getSharedPreferences("favorites",0);
  var cells=new ArrayList<>(Arrays.asList(line.split("\\|")));
  cells.remove("favorites");
  cells.sort(Comparator.comparingInt(cell->order.getInt(cell,Integer.MAX_VALUE)));
  for(String cell:cells){
   int index=cells.indexOf(cell);
   var f=cell.split("\t",-1);
   var box=new LinearLayout(p);box.setOrientation(1);box.setGravity(17);
   View av=avatar(f[1],52);
   box.addView(av,dp(52),dp(52));
   box.addView(label(f[1].split(" ")[0],13,white),dp(68),dp(26));
   Motion.attachButton(box,av,0.88f,dp(52));
   box.setOnLongClickListener(v->{
    var options=new ArrayList<ActionSheet.Option>();
    for(int to:new int[]{index-1,index+1}){
     if(to<0||to>=cells.size())continue;
     options.add(ActionSheet.Option.of(to<index?"Move left":"Move right",()->{
      Collections.swap(cells,index,to);
      var edit=order.edit().clear();
      for(int i=0;i<cells.size();i++)edit.putInt(cells.get(i),i);
      edit.apply();
      if(list!=null)((BaseAdapter)list.getAdapter()).notifyDataSetChanged();
     }));
    }
    if(options.isEmpty())return false;
    p.showSheet(new ActionSheet(p,f[1],null,options));return true;
   });
   box.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);p.showDetails(f);});strip.addView(box,dp(72),dp(86));
  }
  return sc;
 }
 View contact(String[] f){
  var r=new LinearLayout(p);r.setGravity(Gravity.CENTER_VERTICAL);
  r.setPadding(dp(8),dp(8),dp(8),dp(8));r.addView(avatar(f[1],40),dp(40),dp(40));
  var box=new LinearLayout(p);box.setOrientation(1);box.setPadding(dp(12),0,dp(4),0);
  String title=(f.length>5&&!f[5].isEmpty())?f[1]+" ("+f[5]+")":f[1];
  var name=label(title,16,f[0].equals("miss")?0xffff453a:white);name.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
  name.setGravity(Gravity.START);box.addView(name,-1,dp(24));
  var detail=label(f[3],14,grey);detail.setGravity(Gravity.START);box.addView(detail,-1,dp(21));
  r.addView(box,new LinearLayout.LayoutParams(0,-2,1));
  if(!f[2].isEmpty()){
   var call=image("Calls","Call "+f[1],16,white);call.setBackground(glass(surface));
   bind(call,"call:"+f[2]);r.addView(call,dp(40),dp(40));
  }
  boolean swipeable=(f[0].equals("person")||f[0].equals("miss"))&&f.length>6&&!f[6].isEmpty();
  if(!swipeable){
   Motion.attachRow(r,highlight,dp(16));
   r.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);v.postDelayed(()->p.showDetails(f),45);});
   return r;
  }
  String ids=f[6];
  var wrap=new FrameLayout(p);
  var del=label("Delete",15,Color.WHITE);
  del.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
  del.setBackground(rounded(0xffff3b30,16));
  Motion.attachPress(del,0.92f,dp(16));
  var dlp=new FrameLayout.LayoutParams(dp(84),-1,Gravity.END|Gravity.CENTER_VERTICAL);
  dlp.topMargin=dp(4);dlp.bottomMargin=dp(4);dlp.rightMargin=dp(2);
  wrap.addView(del,dlp);
  r.setBackgroundColor(dark?Color.BLACK:Color.WHITE);
  wrap.addView(r,new FrameLayout.LayoutParams(-1,-2));
  boolean isDark=((highlight>>16)&0xff)<128;
  float targetAlpha=isDark?46f:28f;
  var fg=new GradientDrawable();
  fg.setColor(isDark?0xffffffff:0xff000000);
  fg.setCornerRadius(dp(16));fg.setAlpha(0);
  r.setForeground(fg);
  final int slop=ViewConfiguration.get(p).getScaledTouchSlop();
  final int revealPx=dp(90);
  del.setOnClickListener(v->{
   v.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
   Motion.springSlideOut(r,-Math.max(dp(320),wrap.getWidth()),0f,1f,()->p.deleteCalls(ids));
  });
  r.setOnClickListener(v->{
   if(r.getTranslationX()<-dp(20)){Motion.springToX(r,0f);return;}
   v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
   v.postDelayed(()->p.showDetails(f),45);
  });
  r.setOnTouchListener(new View.OnTouchListener(){
   float downX,downY,startTx;
   boolean swiping;
   public boolean onTouch(View a,MotionEvent e){
    int action=e.getActionMasked();
    Motion.Spring fgSpring=Motion.of(a,"fg",fg.getAlpha(),0.6f,val->fg.setAlpha(Math.max(0,Math.min(255,Math.round(val)))));
    if(action==MotionEvent.ACTION_DOWN){
     downX=e.getRawX();downY=e.getRawY();
     startTx=a.getTranslationX();
     swiping=false;
     if(startTx>-dp(20)){
      fgSpring.snap(targetAlpha);
      Motion.scaleSpring(a).to(0.965f,820f,0.88f);
     }
     return false;
    }
    if(action==MotionEvent.ACTION_MOVE){
     float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
     if(!swiping&&Math.abs(dx)>slop&&Math.abs(dx)>Math.abs(dy)*1.2f){
      swiping=true;
      if(a.getParent()!=null)a.getParent().requestDisallowInterceptTouchEvent(true);
      fgSpring.to(0f,240f,1.0f);
      Motion.scaleSpring(a).to(1f,Motion.STIFF_TAP,Motion.DAMP_TAP);
     }
     if(swiping){
      int w=Math.max(dp(320),wrap.getWidth());
      float nextTx=Math.min(0f,Math.max(-w*0.65f,startTx+dx));
      Motion.txSpring(a).snap(nextTx);
      return true;
     }
     return false;
    }
    if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
     fgSpring.to(0f,160f,1.0f);
     Motion.scaleSpring(a).to(1f,Motion.STIFF_TAP,Motion.DAMP_TAP);
     if(swiping){
      swiping=false;
      int w=Math.max(dp(320),wrap.getWidth());
      float tx=a.getTranslationX();
      if(action==MotionEvent.ACTION_UP&&tx<-w*0.50f){
       a.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
       Motion.springSlideOut(a,-w,0f,1f,()->p.deleteCalls(ids));
      }else if(tx<-dp(42)){
       Motion.springToX(a,-revealPx);
      }else{
       Motion.springToX(a,0f);
      }
      return true;
     }
     return false;
    }
    return false;
   }
  });
  return wrap;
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
   var output=action.equals("audio")&&Telecom.instance!=null?AudioOutputs.current(Telecom.instance.outputs()):null;
   if(output!=null)title=output.label;
   boolean selected=Set.of("Unmute","Speaker","Resume").contains(title);
   String symbol=output!=null?output.glyph:title.equals("Resume")?"resume":action.equals("tones")?"Keypad":action;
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
   else{
    Motion.attachButton(group,button,0.88f,dp(size));
    group.setOnClickListener(a->{a.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);p.dispatch(action);});
   }
   strip.addView(group,dp(cell),dp(size+(compactCall()?31:44)));
  }
  return strip;
 }
 View row(String line){
  if(line.startsWith("alpha\t")){
   var header=new LinearLayout(p);header.setOrientation(LinearLayout.VERTICAL);
   header.setPadding(dp(8),dp(12),dp(8),dp(2));
   var letter=label(line.substring(6),14,grey);
   letter.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
   letter.setTypeface(Typeface.DEFAULT_BOLD);
   header.addView(letter,-1,dp(22));
   var lineView=new View(p);
   lineView.setBackgroundColor(dark?0x22ffffff:0x18000000);
   header.addView(lineView,-1,Math.max(1,dp(1)/2));
   return header;
  }
  if(line.startsWith("held\t")){
   var f=line.split("\t",-1);
   String heldName=f.length>1?f[1]:"";
   String action=f.length>2?f[2]:"swap";
   var wrap=new FrameLayout(p);
   wrap.setPadding(dp(12),dp(10),dp(12),dp(2));
   var pill=new LinearLayout(p);pill.setOrientation(LinearLayout.HORIZONTAL);
   pill.setGravity(Gravity.CENTER_VERTICAL);
   pill.setBackground(glass(0x52344758));
   pill.setPadding(dp(16),dp(8),dp(10),dp(8));
   pill.setElevation(dp(4));
   var tag=label("On Hold  ·  ",13,0xc8ffffff);
   pill.addView(tag,-2,-2);
   var who=label(heldName,15,Color.WHITE);
   who.setTypeface(Typeface.DEFAULT_BOLD);
   who.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
   pill.addView(who,new LinearLayout.LayoutParams(0,-2,1));
   var swap=label("Swap",13,Color.WHITE);
   swap.setTypeface(Typeface.DEFAULT_BOLD);
   swap.setBackground(rounded(0x36ffffff,14));
   swap.setPadding(dp(12),dp(5),dp(12),dp(5));
   var slp=new LinearLayout.LayoutParams(-2,-2);slp.leftMargin=dp(12);
   pill.addView(swap,slp);
   Motion.attachPress(pill,0.93f,1000);
   pill.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);p.dispatch(action);});
   wrap.addView(pill,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER));
   return wrap;
  }
  if(line.startsWith("control\t"))return controls(line);
  if(line.startsWith("tab\t")||line.startsWith("selected\t"))return tabBar;
  if(line.startsWith("favorites|"))return favorites(line);
  if(line.startsWith("contact\t")||line.startsWith("person\t")||line.startsWith("miss\t"))return contact(line.split("\t",-1));
  var r=new LinearLayout(p);r.setGravity(17);
  var config=p.getResources().getConfiguration();
  // Keep the full-screen keypad together, reserving height for the number and navigation.
  int column=Math.min(100,Math.min((config.screenWidthDp-32)/3,config.screenWidthDp*26/100));
  if(buildingKeypad&&CallFilter.prefs(p).getInt("hand",0)!=0)column=Math.min(column,82);
  int pitch=Math.max(50,Math.min(column*88/100,(config.screenHeightDp-285)/5));
  int diameter=Math.max(48,pitch*81/100);
  if(line.startsWith("title\t")){
   String[] f=line.split("[\t|]");
   var title=label(f[1],32,white);title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);title.setTypeface(Typeface.DEFAULT_BOLD);
   r.addView(title,new LinearLayout.LayoutParams(0,dp(64),1));
   if(f.length>2){
    if(f[4].equals("menu")){
     var settings=image("settings","Dialer settings",21,white);
     settings.setBackground(glass(surface));
     Motion.attachPress(settings,0.88f,0.78f);
     settings.setOnClickListener(v->p.settings());
     var lp=new LinearLayout.LayoutParams(dp(46),dp(46));lp.rightMargin=dp(10);
     r.addView(settings,lp);
    }
    var button=image(f[4],f[4].equals("menu")?"Filter calls":"Add contact",18,white);
    button.setBackground(glass(surface));button.setElevation(dp(3));
    if(f[4].equals("menu")){
     Motion.attachPress(button,0.88f,0.78f);
     button.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);menu(v,f[3]);});
    }else bind(button,f[4]);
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
     digits=text;h=52;
     if(buildingKeypad){
      var ed=new EditText(p);
      ed.setShowSoftInputOnFocus(false);
      ed.setBackground(null);
      ed.setSingleLine(true);
      ed.setGravity(Gravity.CENTER);
      ed.setTextColor(white);
      ed.setTextSize(text.length()>13?22:32);
      ed.setText(text);
      styleDigits(ed);
      ed.setSelection(text.length());
      ed.setCursorVisible(true);
      ed.setPadding(dp(8),0,dp(8),0);
      ed.addTextChangedListener(new TextWatcher(){
       public void beforeTextChanged(CharSequence s,int a,int b,int c){}
       public void onTextChanged(CharSequence s,int a,int b,int c){}
       public void afterTextChanged(Editable s){
        if(syncingDigits)return;
        String raw=s.toString();
        String cleaned=raw.replaceAll("[^0-9+*#,;]","");
        if(!cleaned.equals(raw)){
         syncingDigits=true;
         ed.setText(cleaned);
         ed.setSelection(cleaned.length());
         syncingDigits=false;
        }
        styleDigits(ed);
        digits=cleaned;
        p.dispatch("set:"+cleaned);
       }
      });
      keypadDigits=ed;
      control=ed;
     }else{
      v.setTextSize(text.length()>13?22:32);v.setEllipsize(TextUtils.TruncateAt.START);
     }
     break;
    case "match":
     if(buildingKeypad){
      keypadSub=v;h=32;action="";
      updateKeypadSub(line);
      break;
     }
     break;
    case "caption":
     if(buildingKeypad){
      keypadSub=v;h=32;action="";
      v.setVisibility(View.INVISIBLE);v.setAlpha(0f);v.setScaleX(0.85f);v.setScaleY(0.85f);
      break;
     }
     v.setTextColor(active?0xdfffffff:grey);h=32;
     if(active)v.setShadowLayer(dp(4),0,dp(1),0x88000000);
     if(active&&text.equals("Connected")&&Telecom.instance!=null&&Telecom.instance.primary!=null){
      var details=Telecom.instance.primary.getDetails();
      long since=details.getConnectTimeMillis();
      if(since>0){
       var timer=new Chronometer(p);
       var extras=details.getExtras();
       String network=details.hasProperty(android.telecom.Call.Details.PROPERTY_WIFI)?"Wi-Fi  ":
        extras!=null&&extras.getInt(android.telecom.TelecomManager.EXTRA_CALL_NETWORK_TYPE)==android.telephony.TelephonyManager.NETWORK_TYPE_LTE?"VoLTE  ":"";
       timer.setFormat(network+(details.hasProperty(android.telecom.Call.Details.PROPERTY_HIGH_DEF_AUDIO)?"HD  ":"")+"%s");
       timer.setBase(android.os.SystemClock.elapsedRealtime()-Math.max(0,System.currentTimeMillis()-since));
       timer.setGravity(17);timer.setTextColor(0xdfffffff);timer.setTextSize(19);
       timer.setShadowLayer(dp(4),0,dp(1),0x88000000);
       timer.start();control=timer;
      }
     }
     break;
    case "link":
     v.setTextColor(blue);h=32;
     if(buildingKeypad&&action.equals("add")){
      keypadSub=v;action="";
      updateKeypadSub(line);
     }
     break;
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
      Motion.attachKey(box,dark||active?0xffffffff:0xff000000,dp(diameter));
      box.setTag("key");
      if(action.equals("key:0"))box.setOnLongClickListener(view->{p.dispatch("key:+");return true;});
      String keyAction=action;
      if(action.matches("key:[2-9]"))box.setOnLongClickListener(view->SpeedDial.hold(p,keyAction.charAt(4)-'0'));
      if(action.equals("key:*")||action.equals("key:#"))box.setOnLongClickListener(view->{
       if(digits.isEmpty())return false;
       String insert=keyAction.equals("key:*")?"key:,":"key:;";
       if(!handleKeypadEdit(insert))p.dispatch(insert);
       return true;
      });
      if(action.equals("key:1"))box.setOnLongClickListener(view->{view.performHapticFeedback(HapticFeedbackConstants.CONFIRM);p.dispatch("voicemail");return true;});
     }else if(kind.equals("green")||kind.equals("red")){
      control=image(action,text,Math.round(w*.47f),Color.WHITE);
      control.setBackground(glass(kind.equals("green")?0xff21c75a:0xffff3930));

     }else if(kind.equals("erase")){
      control=image("del","Delete digit",22,white);
      control.setOnLongClickListener(view->{p.dispatch("clear");return true;});
      if(digits.isEmpty()){
       control.setVisibility(View.INVISIBLE);control.setAlpha(0f);control.setScaleX(0.85f);control.setScaleY(0.85f);
      }
      if(buildingKeypad)keypadErase=control;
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
