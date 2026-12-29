package com.muhhammaddu.quickdashassistant;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.*;
import java.util.regex.Pattern;

/** Explicitly armed, package-scoped form runner. Never clicks Submit. */
public final class FormService extends AccessibilityService {
    static FormService instance;
    static final Handler H=new Handler(Looper.getMainLooper());
    static final String PREF="automation";
    private boolean discover=false, armed=false, running=false, waiting=false, finished=false;
    private String target="", candidate="", title="", jobId="", itemId="", status="Open QuickDash and press Run";
    private int index=0, phase=0, scrolls=0;
    private boolean reverse=false;
    private List<Planner.Step> steps=Collections.emptyList();
    private LinearLayout overlay; private TextView message; private Button run,next,skip,mark,inspect,stop;
    private WindowManager wm;
    static boolean connected(){return instance!=null;}
    static void cancel(){if(instance!=null)instance.clear();}
    static String target(Context c){return c.getSharedPreferences(PREF,0).getString("target","");}
    static void discover(){if(instance!=null){instance.clear();instance.discover=true;instance.status="Confirm this is QuickDash Store";instance.refresh();}}
    static void arm(String j,String i,String t,List<Planner.Step> s){if(instance!=null){FormService f=instance;f.clear();f.jobId=j;f.itemId=i;f.title=t;f.steps=new ArrayList<>(s);f.target=target(f);f.armed=true;f.status="Open the correct form, then press Run";f.refresh();}}
    static void inspector(){if(instance!=null){FormService f=instance;f.clear();f.target=target(f);f.armed=true;f.title="Screen inspector";f.status="Open a QuickDash screen and tap Inspect";f.refresh();}}
    @Override protected void onServiceConnected(){super.onServiceConnected();instance=this;wm=(WindowManager)getSystemService(WINDOW_SERVICE);target=target(this);}
    @Override public void onAccessibilityEvent(AccessibilityEvent e){if((discover||armed)&&!getPackageName().contentEquals(e.getPackageName()==null?"":e.getPackageName()))refresh();}
    @Override public void onInterrupt(){clear();}
    @Override public void onDestroy(){clear();instance=null;super.onDestroy();}
    private void clear(){H.removeCallbacksAndMessages(null);armed=false;discover=false;running=false;waiting=false;finished=false;index=0;phase=0;scrolls=0;reverse=false;steps=Collections.emptyList();hide();}
    private AccessibilityNodeInfo root(){return getRootInActiveWindow();}
    private String pkg(AccessibilityNodeInfo n){return n==null||n.getPackageName()==null?"":n.getPackageName().toString();}
    private static String norm(CharSequence t){return t==null?"":t.toString().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");}
    private static String str(CharSequence t){return t==null?"":t.toString();}
    private static List<AccessibilityNodeInfo> nodes(AccessibilityNodeInfo r){List<AccessibilityNodeInfo> a=new ArrayList<>();walk(r,a,0);return a;}
    private static void walk(AccessibilityNodeInfo n,List<AccessibilityNodeInfo>a,int depth){if(n==null||depth>35||a.size()>1300)return;a.add(n);for(int i=0;i<n.getChildCount();i++)walk(n.getChild(i),a,depth+1);}
    private static boolean matches(AccessibilityNodeInfo n,String label){String x=norm(label);return !x.isEmpty()&&(x.equals(norm(n.getText()))||x.equals(norm(n.getContentDescription()))||x.equals(norm(n.getHintText())));}
    private static boolean has(List<AccessibilityNodeInfo> a,String label){for(AccessibilityNodeInfo n:a)if(n.isVisibleToUser()&&matches(n,label))return true;return false;}
    private static boolean known(List<AccessibilityNodeInfo> a){return has(a,"Quickedash Store")||has(a,"QuickDash Store")||has(a,"Add Item")||has(a,"Vendor Registration");}
    private void refresh(){
        AccessibilityNodeInfo r=root();String p=pkg(r);if(p.isEmpty()||p.equals(getPackageName())){hide();return;}
        if(discover){if(!known(nodes(r))){hide();return;}candidate=p;show();render();return;}
        if(!armed||!p.equals(target)){if(running){running=false;H.removeCallbacksAndMessages(null);status="Paused: QuickDash left foreground. Return and press Run.";}hide();return;}show();render();
    }
    private int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
    private Button btn(String label,Runnable action){Button b=new Button(this);b.setText(label);b.setTextSize(11);b.setAllCaps(false);b.setMinHeight(dp(34));b.setMinimumHeight(dp(34));b.setPadding(dp(5),0,dp(5),0);b.setOnClickListener(v->action.run());return b;}
    private void show(){if(overlay!=null)return;overlay=new LinearLayout(this);overlay.setOrientation(LinearLayout.VERTICAL);overlay.setPadding(dp(9),dp(5),dp(9),dp(5));GradientDrawable bg=new GradientDrawable();bg.setColor(0xfffcf8eb);bg.setCornerRadius(dp(12));bg.setStroke(dp(1),0xffbc8d25);overlay.setBackground(bg);
        message=new TextView(this);message.setTextColor(0xff262626);message.setTextSize(12);message.setMaxLines(5);overlay.addView(message);
        LinearLayout row=new LinearLayout(this);overlay.addView(row);run=btn("Run",()->{if(discover){target=candidate;getSharedPreferences(PREF,0).edit().putString("target",target).apply();discover=false;armed=false;hide();return;}if(finished||steps.isEmpty())return;running=!running;if(running){waiting=false;reset();tick();}else{H.removeCallbacksAndMessages(null);status="Paused — press Run to retry current step";render();}});
        next=btn("Done",()->{if(waiting&&!finished){advance();running=true;tick();}});skip=btn("Skip",()->{if(waiting&&!finished&&!steps.get(index).required){advance();running=true;tick();}});mark=btn("Saved",()->{if(!finished)return;try{Job j=Job.load(this);if(j!=null&&j.id.equals(jobId)){j.saved(this,itemId,true);status="Marked saved by you. Return to Assistant for next item.";armed=false;hide();}}catch(Exception ex){status="Unable to save progress";render();}});inspect=btn("Inspect",this::capture);stop=btn("Stop",this::clear);
        for(Button b:new Button[]{run,next,skip,mark,inspect,stop})row.addView(b,new LinearLayout.LayoutParams(0,dp(42),1));
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels-dp(16),dp(380)),WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);lp.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;lp.y=dp(45);try{wm.addView(overlay,lp);}catch(Exception ex){overlay=null;}
    }
    private void hide(){if(overlay!=null){try{wm.removeView(overlay);}catch(Exception ignored){}overlay=null;}}
    private void render(){if(overlay==null)return;String prefix=discover?"Bind app: "+candidate:title+(steps.isEmpty()?"":" · "+Math.min(index+1,steps.size())+"/"+steps.size());message.setText(prefix+"\n"+status);run.setText(discover?"Bind":running?"Pause":"Run");run.setVisibility(discover||!finished&&!steps.isEmpty()?View.VISIBLE:View.GONE);next.setVisibility(waiting&&!finished?View.VISIBLE:View.GONE);skip.setVisibility(waiting&&!finished&&!steps.get(index).required?View.VISIBLE:View.GONE);mark.setVisibility(finished?View.VISIBLE:View.GONE);inspect.setVisibility(discover?View.GONE:View.VISIBLE);stop.setVisibility(View.VISIBLE);}
    private void reset(){phase=0;scrolls=0;reverse=false;}
    private void advance(){index++;waiting=false;reset();}
    private void pause(String text){running=false;waiting=true;status=text;render();}
    private void later(long ms){H.removeCallbacksAndMessages(null);H.postDelayed(this::tick,ms);}
    private boolean screen(List<AccessibilityNodeInfo>a,Planner.Step s){return s.screen.equals("item")?has(a,"Add Item"):has(a,"Vendor Registration");}
    private void tick(){
        if(!armed||!running)return;AccessibilityNodeInfo r=root();if(!target.equals(pkg(r))){running=false;status="Target not in foreground — return and press Run";refresh();return;}
        if(index>=steps.size()){running=false;finished=true;status="Check QuickDash's success message before marking saved.";render();return;}
        Planner.Step s=steps.get(index);List<AccessibilityNodeInfo>a=nodes(r);status=s.label+"…";render();
        if(s.kind.equals("review")&&!screen(a,s)){pause("Open the expected form for review, then press Run.");return;}
        if(s.kind.equals("review")){running=false;finished=true;waiting=false;status=s.value+" Tap Saved only after QuickDash confirms.";render();return;}
        if(phase==0&&!screen(a,s)){pause("Open the correct QuickDash form. "+s.label+" — then press Run to retry.");return;}
        if(s.kind.equals("transition")){pause(s.value);return;}
        if(s.kind.equals("manual")){pause(s.label+": "+s.value+". Complete in QuickDash, then Done.");return;}
        if(s.kind.equals("text")){
            AccessibilityNodeInfo n=findEditable(a,s.label);if(n==null){search(a,s);return;}
            if(s.value.equals(str(n.getText()))){advance();later(160);return;}
            Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,s.value);if(!n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b)){pause("Enter "+s.label+" manually: "+s.value);return;}
            H.postDelayed(()->{if(!running)return;AccessibilityNodeInfo rr=root();if(!target.equals(pkg(rr))){pause("Return to QuickDash and verify "+s.label);return;}AccessibilityNodeInfo nn=findEditable(nodes(rr),s.label);if(nn!=null&&s.value.equals(str(nn.getText()))){advance();later(150);}else{pause("Verify "+s.label+": "+s.value+" (text action not confirmed)");}},350);return;
        }
        if(s.kind.equals("select")){
            if(phase==0){AccessibilityNodeInfo n=findClickable(a,s.label);if(n==null){search(a,s);return;}if(!click(n)){pause("Select "+s.label+": "+s.value);return;}phase=1;scrolls=0;reverse=false;later(350);return;}
            if(phase==1){AccessibilityNodeInfo n=findClickable(a,s.value);if(n==null){if(scrolls++<8&&scroll(a,true)){later(300);return;}pause("Select "+s.label+" manually: "+s.value);return;}if(!click(n)){pause("Select "+s.label+" manually: "+s.value);return;}phase=2;later(350);return;}
            if(has(a,s.value)){advance();later(150);}else pause("Verify "+s.label+" selected: "+s.value);return;
        }
        if(s.kind.equals("time")){
            if(phase==0){AccessibilityNodeInfo n=findClickable(a,s.label);if(n==null){search(a,s);return;}if(!click(n)){pause("Set "+s.label+" to "+formatTime(s.value));return;}phase=1;later(400);return;}
            if(phase==1){ // Only use an explicitly exposed text-entry mode; do not guess clock positions.
                AccessibilityNodeInfo h=findEditable(a,"Hour"),m=findEditable(a,"Minute");
                if(h==null||m==null){AccessibilityNodeInfo keyboard=findClickable(a,"Switch to text input");if(keyboard==null)keyboard=findClickable(a,"Switch to keyboard input");if(keyboard!=null&&click(keyboard)){phase=2;later(350);return;}pause("Set "+s.label+" to "+formatTime(s.value)+"; confirm in QuickDash, then Done.");return;}
                phase=2;
            }
            if(phase==2){AccessibilityNodeInfo h=findEditable(a,"Hour"),m=findEditable(a,"Minute");if(h==null||m==null){pause("Set "+s.label+" to "+formatTime(s.value));return;}
                String[] t=s.value.split(":");if(t.length!=2){pause("Invalid time; set manually");return;}int hour=Integer.parseInt(t[0]);String hh=String.valueOf(hour%12==0?12:hour%12),period=hour>=12?"PM":"AM";AccessibilityNodeInfo ampm=findClickable(a,period);
                if(ampm==null||!setText(h,hh)||!setText(m,t[1])||!click(ampm)){pause("Set "+s.label+" to "+formatTime(s.value));return;}pause("Check "+s.label+" is "+formatTime(s.value)+", tap OK in QuickDash, then Done.");return;
            }
        }
        pause("Complete "+s.label+" manually");
    }
    private static String formatTime(String v){try{String[] t=v.split(":");int h=Integer.parseInt(t[0]);return (h%12==0?12:h%12)+":"+t[1]+(h>=12?" PM":" AM");}catch(Exception e){return v;}}
    private void search(List<AccessibilityNodeInfo>a,Planner.Step s){if(scrolls++<9&&scroll(a,!reverse)){later(280);return;}if(!reverse){reverse=true;scrolls=0;if(scroll(a,false)){later(280);return;}}pause("Could not locate "+s.label+". Enter/select "+s.value+" manually, or scroll and press Run to retry.");}
    private static boolean editable(AccessibilityNodeInfo n){return n.isVisibleToUser()&&n.isEnabled()&&!n.isPassword()&&(n.isEditable()||n.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_TEXT));}
    private static boolean idMatches(AccessibilityNodeInfo n,String label){String id=n.getViewIdResourceName();if(id==null)return false;int i=id.lastIndexOf('/');return norm(id.substring(i+1)).equals(norm(label));}
    private static AccessibilityNodeInfo findEditable(List<AccessibilityNodeInfo>a,String label){List<AccessibilityNodeInfo> hits=new ArrayList<>();for(AccessibilityNodeInfo n:a)if(editable(n)&&(matches(n,label)||idMatches(n,label)))hits.add(n);if(hits.size()==1)return hits.get(0);if(hits.size()>1)return null;
        // Exact label with a single editable descendant in a small container.
        for(AccessibilityNodeInfo l:a)if(l.isVisibleToUser()&&matches(l,label)&&!editable(l)){AccessibilityNodeInfo p=l.getParent();if(p==null)continue;List<AccessibilityNodeInfo> within=new ArrayList<>();for(AccessibilityNodeInfo x:nodes(p))if(editable(x))within.add(x);if(within.size()==1&&!hits.contains(within.get(0)))hits.add(within.get(0));}return hits.size()==1?hits.get(0):null;
    }
    private static AccessibilityNodeInfo clickable(AccessibilityNodeInfo n){for(int i=0;n!=null&&i<3;i++,n=n.getParent())if(n.isVisibleToUser()&&n.isEnabled()&&n.isClickable())return n;return null;}
    private static AccessibilityNodeInfo findClickable(List<AccessibilityNodeInfo>a,String label){List<AccessibilityNodeInfo> h=new ArrayList<>();for(AccessibilityNodeInfo n:a)if(n.isVisibleToUser()&&matches(n,label)){AccessibilityNodeInfo c=clickable(n);if(c!=null&&!h.contains(c))h.add(c);}return h.size()==1?h.get(0):null;}
    private static boolean setText(AccessibilityNodeInfo n,String value){Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b);}
    private static boolean click(AccessibilityNodeInfo n){return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);}
    private static boolean scroll(List<AccessibilityNodeInfo>a,boolean forward){for(int i=a.size()-1;i>=0;i--){AccessibilityNodeInfo n=a.get(i);if(n.isVisibleToUser()&&n.isScrollable()&&n.performAction(forward?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD))return true;}return false;}
    private void capture(){AccessibilityNodeInfo r=root();if(!target.equals(pkg(r)))return;StringBuilder b=new StringBuilder("Package: "+target+"\nAccessibility structure (editable values omitted)\n");Set<String> known=new HashSet<>(Arrays.asList("Name","Description","Price","Category","Sub Category","Quantity","Discount Type","Discount","Add Item","Vendor Registration","Available Time Starts","Available Time Ends","Variation","Addons","Tag","Nutrition","Allergic Ingredients","Store Name","Address","City","State","Postal Code","First name","Last name","Phone","E-mail","Select module","Select zone","Select Time","Submit","Add new Option","Add New Variation","Single","Multiple","Required","AM","PM","OK","Hour","Minute","Thumbnail Image","Item Images"));for(AccessibilityNodeInfo n:nodes(r)){if(!n.isVisibleToUser())continue;String h="";for(String label:known)if(matches(n,label)){h=label;break;}if(h.isEmpty())for(String label:Job.CATEGORIES)if(matches(n,label)){h=label;break;}android.graphics.Rect rect=new android.graphics.Rect();n.getBoundsInScreen(rect);b.append(str(n.getClassName())).append(" label=").append(h).append(" editable=").append(editable(n)).append(" clickable=").append(n.isClickable()).append(" scrollable=").append(n.isScrollable()).append(" bounds=").append(rect.toShortString()).append('\n');}getSharedPreferences(PREF,0).edit().putString("inspection",b.toString()).apply();status="Inspector report captured locally. Open Assistant to copy it.";render();}
}
