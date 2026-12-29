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
    static final String QUICKDASH="com.quickedash.partner";
    private boolean discover=false, armed=false, running=false, waiting=false, finished=false;
    private String target="", candidate="", title="", jobId="", itemId="", status="Open QuickDash and press Run";
    private int index=0, phase=0, scrolls=0;
    private int pickerAttempts=0, previousPickerValue=-1;
    private AccessibilityNodeInfo textTarget;
    private int textTries=0,verifyTries=0;
    private boolean imeWrite=false;
    private final StringBuilder runLog=new StringBuilder();
    private boolean reverse=false;
    private List<Planner.Step> steps=Collections.emptyList();
    private LinearLayout overlay; private TextView message; private Button run,next,skip,mark,inspect,stop;
    private WindowManager wm;
    static boolean connected(){return instance!=null;}
    static void cancel(){if(instance!=null)instance.clear();}
    static String target(Context c){return QUICKDASH.equals(c.getSharedPreferences(PREF,0).getString("target",""))?QUICKDASH:"";}
    static void discover(){if(instance!=null){instance.clear();instance.discover=true;instance.status="Confirm this is QuickDash Store";instance.refresh();}}
    static void arm(String j,String i,String t,List<Planner.Step> s){if(instance!=null){FormService f=instance;f.clear();f.jobId=j;f.itemId=i;f.title=t;f.steps=new ArrayList<>(s);f.runLog.setLength(0);f.note("Run prepared: "+s.size()+" steps");f.target=target(f);f.armed=true;f.status="Open the correct form, then press Run";f.refresh();}}
    static void inspector(){if(instance!=null){FormService f=instance;f.clear();f.target=target(f);f.armed=true;f.title="Screen inspector";f.status="Open a QuickDash screen and tap Inspect";f.refresh();}}
    @Override protected void onServiceConnected(){super.onServiceConnected();instance=this;wm=(WindowManager)getSystemService(WINDOW_SERVICE);target=target(this);}
    @Override public void onAccessibilityEvent(AccessibilityEvent e){if((discover||armed)&&!getPackageName().contentEquals(e.getPackageName()==null?"":e.getPackageName()))refresh();}
    @Override public void onInterrupt(){clear();}
    @Override public void onDestroy(){clear();instance=null;super.onDestroy();}
    private void clear(){H.removeCallbacksAndMessages(null);armed=false;discover=false;running=false;waiting=false;finished=false;index=0;phase=0;scrolls=0;reverse=false;steps=Collections.emptyList();hide();}
    private AccessibilityNodeInfo root(){
        AccessibilityNodeInfo active=getRootInActiveWindow();
        if(QUICKDASH.equals(pkg(active)))return active;
        // While the keyboard owns the active window, use only the focused QuickDash
        // application window. Never reach into another application or system picker.
        List<AccessibilityWindowInfo> windows=getWindows();
        if(active==null||windows==null)return active;
        boolean keyboard=false;
        for(AccessibilityWindowInfo w:windows)if(w.getId()==active.getWindowId()&&w.getType()==AccessibilityWindowInfo.TYPE_INPUT_METHOD)keyboard=true;
        if(keyboard){
            for(AccessibilityWindowInfo w:windows)if(w.getType()==AccessibilityWindowInfo.TYPE_APPLICATION&&(w.isActive()||w.isFocused())){
                AccessibilityNodeInfo n=w.getRoot();if(QUICKDASH.equals(pkg(n)))return n;
            }
        }
        return active;
    }
    private String pkg(AccessibilityNodeInfo n){return n==null||n.getPackageName()==null?"":n.getPackageName().toString();}
    private static String norm(CharSequence t){return t==null?"":t.toString().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");}
    private static String str(CharSequence t){return t==null?"":t.toString();}
    private static List<AccessibilityNodeInfo> nodes(AccessibilityNodeInfo r){List<AccessibilityNodeInfo> a=new ArrayList<>();walk(r,a,0);return a;}
    private static void walk(AccessibilityNodeInfo n,List<AccessibilityNodeInfo>a,int depth){if(n==null||depth>35||a.size()>1300)return;a.add(n);for(int i=0;i<n.getChildCount();i++)walk(n.getChild(i),a,depth+1);}
    private static boolean matches(AccessibilityNodeInfo n,String label){
        String x=norm(label); if(x.isEmpty()||n.isPassword())return false;
        String[] keys={norm(n.getText()),norm(n.getContentDescription()),norm(n.getHintText())};
        for(String k:keys)if(x.equals(k))return true;
        // A purchase limit is not stock quantity. Do not map an unlabeled numeric field.
        if(x.equals("subcategory"))for(String k:keys)if(k.equals("selectsubcategory"))return true;
        if(x.equals("availabletimestarts")||x.equals("availabletimeends"))for(String k:keys)
            if(k.startsWith(x)&&(k.substring(x.length()).matches("[0-9]{3,4}(?:am|pm)")||k.substring(x.length()).equals("minutes")))return true;
        return false;
    }
    private static boolean has(List<AccessibilityNodeInfo> a,String label){for(AccessibilityNodeInfo n:a)if(n.isVisibleToUser()&&matches(n,label))return true;return false;}
    private static boolean known(List<AccessibilityNodeInfo> a){return has(a,"Quickedash Store")||has(a,"QuickDash Store")||has(a,"Add Item")||has(a,"Vendor Registration");}
    private void refresh(){
        AccessibilityNodeInfo r=root();String p=pkg(r);if(p.isEmpty()||p.equals(getPackageName())){hide();return;}
        if(discover){if(!QUICKDASH.equals(p)||!known(nodes(r))){hide();return;}candidate=p;show();render();return;}
        if(!armed||!p.equals(target)){if(running){running=false;H.removeCallbacksAndMessages(null);status="Paused: QuickDash left foreground. Return and press Run.";}hide();return;}show();render();
    }
    private int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
    private Button btn(String label,Runnable action){Button b=new Button(this);b.setText(label);b.setTextSize(12);b.setAllCaps(false);b.setTextColor(0xff173f31);b.setMinHeight(dp(34));b.setMinimumHeight(dp(34));b.setPadding(dp(5),0,dp(5),0);b.setOnClickListener(v->action.run());return b;}
    private void show(){if(overlay!=null)return;overlay=new LinearLayout(this);overlay.setOrientation(LinearLayout.VERTICAL);overlay.setPadding(dp(9),dp(5),dp(9),dp(5));GradientDrawable bg=new GradientDrawable();bg.setColor(0xfff0f7f2);bg.setCornerRadius(dp(16));bg.setStroke(dp(1),0xff5b9276);overlay.setBackground(bg);
        message=new TextView(this);message.setTextColor(0xff173f31);message.setTextSize(13);message.setMaxLines(8);overlay.addView(message);
        LinearLayout row=new LinearLayout(this);overlay.addView(row);run=btn("Run",()->{if(discover){if(!QUICKDASH.equals(pkg(root()))||!QUICKDASH.equals(candidate)){hide();return;}target=candidate;getSharedPreferences(PREF,0).edit().putString("target",target).apply();discover=false;armed=false;hide();return;}if(finished||steps.isEmpty())return;running=!running;if(running){waiting=false;reset();tick();}else{H.removeCallbacksAndMessages(null);status="Paused — press Run to retry current step";render();}});
        next=btn("Done",()->{
            if(!waiting||finished||!target.equals(pkg(root())))return;
            Planner.Step s=steps.get(index);
            if(s.kind.equals("text")){
                AccessibilityNodeInfo n=resolveText(nodes(root()),s);
                if(n!=null&&!textMatches(n,s))note(stepName()+" — accessibility readback differs from operator confirmation");
                // Done is an explicit visual confirmation by the operator, not an automatic verification.
            }
            manualDone();running=true;tick();
        });skip=btn("Skip",()->{if(waiting&&!finished&&!steps.get(index).required){skipped();running=true;tick();}});mark=btn("Saved",()->{if(!finished)return;try{Job j=Job.load(this);if(j!=null&&j.id.equals(jobId)){j.saved(this,itemId,true);status="Marked saved by you. Return to Assistant for next item.";armed=false;hide();}}catch(Exception ex){status="Unable to save progress";render();}});inspect=btn("Inspect",this::capture);stop=btn("Stop",this::clear);
        for(Button b:new Button[]{run,next,skip,mark,inspect,stop})row.addView(b,new LinearLayout.LayoutParams(0,dp(42),1));
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels-dp(16),dp(380)),WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);lp.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;lp.y=dp(45);try{wm.addView(overlay,lp);}catch(Exception ex){overlay=null;}
    }
    private void hide(){if(overlay!=null){try{wm.removeView(overlay);}catch(Exception ignored){}overlay=null;}}
    private void render(){if(overlay==null)return;String prefix=discover?"Bind app: "+candidate:title+(steps.isEmpty()?"":" · "+Math.min(index+1,steps.size())+"/"+steps.size());message.setText(prefix+"\n"+status);run.setText(discover?"Bind":running?"Pause":"Run");run.setVisibility(discover||!finished&&!steps.isEmpty()?View.VISIBLE:View.GONE);next.setVisibility(waiting&&!finished?View.VISIBLE:View.GONE);skip.setVisibility(waiting&&!finished&&!steps.get(index).required?View.VISIBLE:View.GONE);mark.setVisibility(finished?View.VISIBLE:View.GONE);inspect.setVisibility(discover?View.GONE:View.VISIBLE);stop.setVisibility(View.VISIBLE);}
    private void reset(){phase=0;scrolls=0;reverse=false;pickerAttempts=0;previousPickerValue=-1;textTarget=null;textTries=0;verifyTries=0;imeWrite=false;}
    private void note(String msg){if(runLog.length()>24000)runLog.delete(0,8000);runLog.append(msg).append('\n');getSharedPreferences(PREF,0).edit().putString("run_report",runLog.toString()).apply();}
    private String stepName(){return index<steps.size()?(index+1)+". "+steps.get(index).label:"Run";}
    private void verified(){note(stepName()+" — accessibility match; visual review still required");advance();}
    private void manualDone(){note(stepName()+" — operator confirmed");advance();}
    private void skipped(){note(stepName()+" — skipped by operator");advance();}
    private void advance(){index++;waiting=false;reset();}
    private void pause(String text){running=false;waiting=true;status=text;note(stepName()+" — paused ("+steps.get(index).kind+", phase "+phase+")");render();}
    private void later(long ms){H.removeCallbacksAndMessages(null);H.postDelayed(this::tick,ms);}
    private boolean screen(List<AccessibilityNodeInfo>a,Planner.Step s){return s.screen.equals("item")?has(a,"Add Item"):has(a,"Vendor Registration");}
    private void tick(){
        if(!armed||!running)return;AccessibilityNodeInfo r=root();if(!target.equals(pkg(r))){running=false;status="Target not in foreground — return and press Run";refresh();return;}
        if(index>=steps.size()){running=false;finished=true;status="Check QuickDash's success message before marking saved.";render();return;}
        Planner.Step s=steps.get(index);List<AccessibilityNodeInfo>a=nodes(r);status=s.label+"…";render();
        if(s.kind.equals("review")&&!screen(a,s)){pause("Open the expected form for review, then press Run.");return;}
        if(s.kind.equals("review")){running=false;finished=true;waiting=false;status=s.value+" Tap Saved only after QuickDash confirms.";render();return;}
        if(phase==0&&!screen(a,s)&&!(s.kind.equals("time")&&timeDialog(a))){pause("Open the correct QuickDash form. "+s.label+" — then press Run to retry.");return;}
        if(s.kind.equals("transition")){pause(s.value);return;}
        if(s.kind.equals("manual")){pause(s.label+": "+(s.label.equals("Variations")?variationGuide(s.value):s.value)+". Complete in QuickDash, then Done.");return;}
        if(s.kind.equals("text")){textStep(a,s);return;}
        if(s.kind.equals("select")){
            if(phase==0){AccessibilityNodeInfo n=findClickable(a,s.label);if(n==null){if(s.label.equals("Category")&&selectedCategoryInForm(a,s.value)){note(stepName()+" — category already displayed in form");verified();later(200);return;}search(a,s);return;}if(!click(n)){note(stepName()+" — dropdown click rejected");pause("Select "+s.label+": "+s.value);return;}phase=1;scrolls=0;reverse=false;verifyTries=0;later(500);return;}
            if(phase==1){
                AccessibilityNodeInfo popup=findOptionList(a,s);
                if(popup==null){if(++verifyTries<4){later(350);return;}note(stepName()+" — dropdown container not identified");pause("Open the "+s.label+" dropdown and choose "+s.value+"; then Done. The list could not be identified.");return;}
                List<AccessibilityNodeInfo> options=nodes(popup);
                AccessibilityNodeInfo n=findClickable(options,s.value);
                if(n==null){
                    if(scrolls++<12&&scrollOptions(popup,!reverse)){later(300);return;}
                    if(!reverse){reverse=true;scrolls=0;if(scrollOptions(popup,false)){later(300);return;}}
                    pause("Select "+s.label+" manually: "+s.value);return;
                }
                if(!click(n)){note(stepName()+" — exact option click rejected");pause("Select "+s.label+" manually: "+s.value);return;}
                note(stepName()+" — exact option click accepted");phase=2;verifyTries=0;later(650);return;
            }
            if(findOptionList(a,s)==null&&(s.label.equals("Category")?selectedCategoryInForm(a,s.value):has(a,s.value))){verified();later(200);return;}if(++verifyTries<4){later(350);return;}note(stepName()+" — selection not visible in closed form");pause("Verify "+s.label+" selected: "+s.value);return;
        }
        if(s.kind.equals("image")){imageStep(a,s);return;}
        if(s.kind.equals("time")){timeStep(a,s);return;}
        if(s.kind.equals("variation")){variationStep(a,s);return;}
        pause("Complete "+s.label+" manually");
    }

    // Flutter can replace the hint with the inserted value. Reacquire the
    // same node identity, not just the old label, after setting text.
    private AccessibilityNodeInfo resolveText(List<AccessibilityNodeInfo> a,Planner.Step s){
        if(textTarget!=null){
            for(AccessibilityNodeInfo n:a)if(editable(n)&&n.equals(textTarget))return n;
            // The semantics node can be rebuilt. A unique labelled field is
            // safe to reacquire; do not use an arbitrary focused input.
        }
        return findEditable(a,s.label);
    }
    private static boolean textMatches(AccessibilityNodeInfo n,Planner.Step s){
        if(n==null||n.isPassword()||n.isShowingHintText())return false;
        String actual=str(n.getText()).trim(), expected=s.value.trim();
        if(actual.equals(expected))return true;
        if(Arrays.asList("Price","Discount","Quantity","Vat/Tax").contains(s.label)){
            try{return new java.math.BigDecimal(actual).compareTo(new java.math.BigDecimal(expected))==0;}catch(Exception ignored){}
        }
        return false;
    }
    // The optional, explicitly selected keyboard uses the real editor connection,
    // instead of relying on Flutter accessibility semantics to write menu text.
    private boolean menuText(Planner.Step s){
        return s.screen.equals("item")&&Arrays.asList("Name","Description","Price","Discount","Quantity").contains(s.label);
    }
    private void textStep(List<AccessibilityNodeInfo>a,Planner.Step s){
        AccessibilityNodeInfo n=resolveText(a,s);
        if(phase==0){
            if(n==null){search(a,s);return;}
            textTarget=n;
            note(stepName()+" — field found; supported set-text="+hasAction(n,AccessibilityNodeInfo.ACTION_SET_TEXT)+"; hint="+n.isShowingHintText());
            // An accessibility read alone is not evidence that an editor has changed.
            phase=2;later(100);return;
        }
        if(phase==2){
            if(n==null){pause("Locate "+s.label+" and enter "+s.value+", then Done.");return;}
            textTarget=n;textTries++;
            // Click the actual editor to open its keyboard, rather than assuming
            // ACTION_FOCUS establishes an input connection in a Flutter app.
            boolean focused=n.isFocused()||click(n);
            if(!focused)focused=n.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            note(stepName()+" — focus attempt "+textTries+" accepted="+focused);
            phase=3;later(650);return;
        }
        if(phase==3){
            if(n==null||!n.isFocused()){
                if(++verifyTries<3){later(300);return;}
                note(stepName()+" — input focus not confirmed");
                pause("Tap the "+s.label+" field, then press Run to retry, or enter "+s.value+" yourself.");return;
            }
            textTarget=n;
            if(menuText(s)&&QuickDashKeyboard.available()){
                String result=QuickDashKeyboard.replace(s.value);
                note(stepName()+" — keyboard result="+result);
                if(result.equals("committed")||result.equals("already-matches")){
                    imeWrite=true;phase=1;verifyTries=0;later(650);return;
                }
                // Do not stack additional writes if a keyboard action was uncertain.
                pause("Keyboard could not confirm "+s.label+". Check the field and enter "+s.value+" if needed.");return;
            }
            if(!hasAction(n,AccessibilityNodeInfo.ACTION_SET_TEXT)){
                note(stepName()+" — no advertised set-text action; keyboard fallback not active");
                pause("QuickDash does not advertise text entry here. Select QuickDash Text Input in Settings or enter "+s.value+" manually.");return;
            }
            boolean accepted=setText(n,s.value);
            note(stepName()+" — set-text requested; accepted="+accepted);
            if(!accepted){pause("Enter "+s.label+" manually: "+s.value);return;}
            imeWrite=false;phase=1;verifyTries=0;later(650);return;
        }
        if(phase==1){
            if(n!=null&&n.isFocused()&&textMatches(n,s)){
                if(imeWrite&&QuickDashKeyboard.matches(s.value)){
                    note(stepName()+" — real editor readback matched; visual review required");advance();later(250);return;
                }
                if(!imeWrite){
                    note(stepName()+" — accessibility text matched; operator check required");
                    pause("Visually check "+s.label+" contains "+s.value+", then Done. If blank, enter it manually.");return;
                }
            }
            if(++verifyTries<4){later(350);return;}
            note(stepName()+" — editor readback unavailable or mismatch");
            pause("Check "+s.label+" on screen; expected "+s.value+". Correct it if needed, then Done.");
        }
    }
    // Only open a named QuickDash image control. The Android Photo Picker is
    // deliberately outside the automation scope: the operator selects the image.
    private void imageStep(List<AccessibilityNodeInfo> a,Planner.Step s){
        String instructions=s.label+": select the prepared file(s) in Photos or Albums > "+jobId+
            ".\n"+s.value+"\nReturn to QuickDash, check the preview, then tap Done.";
        AccessibilityNodeInfo n=findClickable(a,s.label);
        if(n==null){
            if(!has(a,s.label)){search(a,s);return;}
            pause("Tap the upload tile in QuickDash.\n"+instructions);return;
        }
        // Pause first so opening the external picker cannot run another action.
        pause(instructions);
        if(!click(n))pause("Tap the upload tile yourself.\n"+instructions);
    }
    private static android.graphics.Rect bounds(AccessibilityNodeInfo n){android.graphics.Rect b=new android.graphics.Rect();n.getBoundsInScreen(b);return b;}
    // A variation must be isolated from the item-level Name, Price and Quantity.
    // The captured editor contains Required, Single, Multiple and Add new Option
    // in one card; its unlabeled text inputs are arranged as a name over paired
    // option-name / additional-price rows.
    private static AccessibilityNodeInfo variationCard(List<AccessibilityNodeInfo> a){
        if(!has(a,"Add Item"))return null;
        AccessibilityNodeInfo best=null;long bestArea=Long.MAX_VALUE;
        for(AccessibilityNodeInfo n:a){
            if(!n.isVisibleToUser()||n.isEditable()||n.isClickable()||n.isScrollable())continue;
            List<AccessibilityNodeInfo> sub=nodes(n);
            if(!has(sub,"Required")||!has(sub,"Single")||!has(sub,"Multiple")||!has(sub,"Add new Option"))continue;
            if(has(sub,"Submit")||has(sub,"Add Item")||has(sub,"Add New Variation")||has(sub,"Addons"))continue;
            android.graphics.Rect b=bounds(n);long area=(long)b.width()*b.height();
            if(area>0&&area<bestArea){best=n;bestArea=area;}
        }
        return best;
    }
    private static List<AccessibilityNodeInfo> variationInputs(AccessibilityNodeInfo card){
        List<AccessibilityNodeInfo> inputs=new ArrayList<>();
        if(card==null)return inputs;
        for(AccessibilityNodeInfo n:nodes(card))if(editable(n))inputs.add(n);
        inputs.sort(Comparator.<AccessibilityNodeInfo>comparingInt(n->bounds(n).top).thenComparingInt(n->bounds(n).left));
        if(inputs.size()<3||inputs.size()%2!=1)return Collections.emptyList();
        android.graphics.Rect name=bounds(inputs.get(0));
        for(int k=1;k<inputs.size();k+=2){
            android.graphics.Rect l=bounds(inputs.get(k)),r=bounds(inputs.get(k+1));
            if(l.top<=name.top||Math.abs(l.centerY()-r.centerY())>Math.max(l.height(),r.height())/4||l.right>r.left)return Collections.emptyList();
        }
        return inputs;
    }
    private static AccessibilityNodeInfo variationRadio(List<AccessibilityNodeInfo>a,String type){
        AccessibilityNodeInfo label=findClickable(a,type);if(label==null)return null;
        android.graphics.Rect b=bounds(label);AccessibilityNodeInfo found=null;
        for(AccessibilityNodeInfo n:a)if(n.isVisibleToUser()&&"android.widget.RadioButton".equals(str(n.getClassName()))&&b.contains(bounds(n))){
            if(found!=null)return null;found=n;
        }
        return found;
    }
    private static String variationGuide(String json){
        try{org.json.JSONArray groups=new org.json.JSONArray(json);StringBuilder b=new StringBuilder();
            for(int i=0;i<groups.length();i++){org.json.JSONObject g=groups.getJSONObject(i);b.append(Job.s(g,"name")).append(" · ").append(Job.s(g,"type")).append(g.optBoolean("required")?" · Required":" · Optional").append('\n');
                org.json.JSONArray opts=g.getJSONArray("options");for(int j=0;j<opts.length();j++){org.json.JSONObject o=opts.getJSONObject(j);b.append("  ").append(Job.s(o,"name")).append(" + NLe ").append(Job.s(o,"additional_price")).append('\n');}}
            return b.toString();
        }catch(Exception ex){return json;}
    }
    private void variationStep(List<AccessibilityNodeInfo>a,Planner.Step s){
        String guide=variationGuide(s.value);
        try{
            org.json.JSONArray groups=new org.json.JSONArray(s.value);
            if(groups.length()!=1){pause("Multiple variation groups need manual review:\n"+guide);return;}
            org.json.JSONObject group=groups.getJSONObject(0);org.json.JSONArray opts=group.getJSONArray("options");
            if(opts.length()==0){advance();later(150);return;}
            AccessibilityNodeInfo card=variationCard(a);
            if(card==null){
                AccessibilityNodeInfo add=findClickable(a,"Add Variation");
                if(phase==0&&add!=null){if(click(add)){phase=1;later(400);return;}}
                if(phase==0&&scrolls<5){search(a,s);return;}
                pause("Show the complete variation card (Name, Required, Single/Multiple and options), then Run.\n"+guide);return;
            }
            List<AccessibilityNodeInfo> sub=nodes(card),inputs=variationInputs(card);
            if(inputs.size()!=1+2*opts.length()){
                // Do not create another option if any existing row may be off-screen.
                pause("Make exactly "+opts.length()+" option row(s) visible in the variation card, using Add new Option as needed. Then Run, or complete manually and Done.\n"+guide);return;
            }
            AccessibilityNodeInfo req=findClickable(sub,"Required"),radio=variationRadio(sub,Job.s(group,"type"));
            if(req==null||!req.isCheckable()||radio==null||!radio.isCheckable()){
                pause("Verify the variation selection controls manually:\n"+guide);return;
            }
            List<String> values=new ArrayList<>();values.add(Job.s(group,"name"));
            for(int i=0;i<opts.length();i++){org.json.JSONObject option=opts.getJSONObject(i);values.add(Job.s(option,"name"));values.add(Job.s(option,"additional_price"));}
            if(phase<2)phase=2;
            int slot=phase-2;
            if(slot<values.size()){
                AccessibilityNodeInfo n=inputs.get(slot);String want=values.get(slot);
                boolean number=slot>0&&slot%2==0;
                boolean equal=want.equals(str(n.getText()));
                if(number)try{equal=new java.math.BigDecimal(want).compareTo(new java.math.BigDecimal(str(n.getText())))==0;}catch(Exception ignored){}
                if(equal){phase++;later(120);return;}
                if(!str(n.getText()).trim().isEmpty()&&!n.isShowingHintText()&&!number){pause("Existing variation text differs; check it before overwriting.\n"+guide);return;}
                if(!setText(n,want)){pause("Enter the variation manually:\n"+guide);return;}
                // Reacquire the card and field before verifying; never advance on a click alone.
                final int currentSlot=slot;
                H.postDelayed(()->{
                    if(!running)return;AccessibilityNodeInfo root=root();
                    if(!target.equals(pkg(root))){pause("Return to QuickDash to verify the variation.");return;}
                    List<AccessibilityNodeInfo> updated=variationInputs(variationCard(nodes(root)));
                    if(updated.size()!=values.size()){pause("Variation rows changed; review before continuing.\n"+guide);return;}
                    String actual=str(updated.get(currentSlot).getText());boolean ok=want.equals(actual);
                    if(number)try{ok=new java.math.BigDecimal(want).compareTo(new java.math.BigDecimal(actual))==0;}catch(Exception ignored){}
                    if(ok){phase++;later(120);}else pause("Verify variation field: "+want+"\n"+guide);
                },350);return;
            }
            if(slot==values.size()){
                if(req.isChecked()!=group.optBoolean("required")&&!click(req)){pause("Set Required manually.\n"+guide);return;}
                phase++;later(250);return;
            }
            if(slot==values.size()+1){
                if(!radio.isChecked()&&!click(radio)){pause("Set Single/Multiple manually.\n"+guide);return;}
                phase++;later(250);return;
            }
            if(req.isChecked()==group.optBoolean("required")&&radio.isChecked()){
                pause("Variation fields entered. Review the group and every option, then Done.\n"+guide);return;
            }
            pause("Verify Required and Single/Multiple before continuing.\n"+guide);
        }catch(Exception ex){pause("Complete variation manually:\n"+guide);}
    }

    // Require a recognisable picker with explicit AM/PM and a confirmation control.
    // Never use bare numeric buttons elsewhere in the form.
    private static boolean timeDialog(List<AccessibilityNodeInfo>a){
        return has(a,"AM")&&has(a,"PM")&&(has(a,"OK")||has(a,"Confirm"));
    }
    private static AccessibilityNodeInfo firstClickable(List<AccessibilityNodeInfo>a,String... labels){
        for(String l:labels){AccessibilityNodeInfo n=findClickable(a,l);if(n!=null)return n;}return null;
    }
    private static AccessibilityNodeInfo timeEditable(List<AccessibilityNodeInfo>a,String unit){
        AccessibilityNodeInfo n=findEditable(a,unit);if(n!=null)return n;
        return findEditable(a,unit.equals("Hour")?"Hours":"Minutes");
    }
    private static AccessibilityNodeInfo dialChoice(List<AccessibilityNodeInfo>a,int number,String unit){
        String singular=unit.equals("hour")?"hour":"minute", plural=singular+"s";
        String n=String.valueOf(number), pad=String.format(Locale.ROOT,"%02d",number);
        // Only unit-qualified accessibility labels; no guessed clock coordinates.
        return firstClickable(a,n+" "+singular,n+" "+plural,pad+" "+singular,pad+" "+plural,
                "Select "+n+" "+singular,"Select "+n+" "+plural,
                "Select "+pad+" "+singular,"Select "+pad+" "+plural);
    }
    private static boolean fieldTimeMatches(List<AccessibilityNodeInfo>a,String label,String expected){
        String want=norm(formatTime(expected));String padded=norm(expected);
        for(AccessibilityNodeInfo n:a){
            if(!n.isVisibleToUser()||!matches(n,label))continue;
            for(CharSequence q:new CharSequence[]{n.getText(),n.getContentDescription(),(android.os.Build.VERSION.SDK_INT>=30?n.getStateDescription():null)}){
                String x=norm(q);if(x.equals(want)||x.equals(padded)||x.equals(norm(label)+want)||x.equals(norm(label)+padded))return true;
            }
            // A labelled picker may have the selected time as a sibling in a compact container.
            AccessibilityNodeInfo p=n.getParent();if(p!=null&&p.getChildCount()<=5){
                List<AccessibilityNodeInfo> sub=nodes(p);
                if(sub.size()<=10&&!has(sub,label.equals("Available Time Starts")?"Available Time Ends":"Available Time Starts")
                    &&(has(sub,formatTime(expected))||has(sub,expected)))return true;
            }
        }
        return false;
    }
    private static boolean numericEquals(AccessibilityNodeInfo n,int expected){
        try{return n!=null&&Integer.parseInt(str(n.getText()).trim())==expected;}catch(Exception e){return false;}
    }
    private static boolean selected(AccessibilityNodeInfo n){return n!=null&&(n.isSelected()||n.isChecked()||norm((android.os.Build.VERSION.SDK_INT>=30?n.getStateDescription():null)).equals("selected"));}

    // Actual QuickDash picker: two non-editable SeekBars aligned left to right,
    // then AM and PM radio buttons. No screen-coordinate taps.
    private static AccessibilityNodeInfo pickerHeader(List<AccessibilityNodeInfo> a,boolean hour){
        if(!timeDialog(a)||!has(a,"Select Time"))return null;
        List<AccessibilityNodeInfo> bars=new ArrayList<>();
        for(AccessibilityNodeInfo n:a)if(n.isVisibleToUser()&&n.isEnabled()&&!n.isPassword()&&"android.widget.SeekBar".equals(str(n.getClassName())))bars.add(n);
        if(bars.size()!=2)return null;
        bars.sort(Comparator.comparingInt(n->{android.graphics.Rect b=new android.graphics.Rect();n.getBoundsInScreen(b);return b.left;}));
        android.graphics.Rect left=new android.graphics.Rect(),right=new android.graphics.Rect();bars.get(0).getBoundsInScreen(left);bars.get(1).getBoundsInScreen(right);
        if(left.right>right.left||Math.abs(left.centerY()-right.centerY())>Math.max(left.height(),right.height())/3)return null;
        AccessibilityNodeInfo am=findClickable(a,"AM");if(am==null)return null;
        android.graphics.Rect radio=new android.graphics.Rect();am.getBoundsInScreen(radio);
        if(right.right>radio.left||radio.top>=right.bottom||radio.bottom<=right.top)return null;
        return bars.get(hour?0:1);
    }
    private static boolean hasAction(AccessibilityNodeInfo n,int id){
        if(n==null)return false;for(AccessibilityNodeInfo.AccessibilityAction a:n.getActionList())if(a.getId()==id)return true;return false;
    }
    private static boolean exactTimeRange(AccessibilityNodeInfo.RangeInfo r,boolean hour){
        return r!=null&&r.getMin()==(hour?1:0)&&r.getMax()==(hour?12:59);
    }
    private static int pickerValue(AccessibilityNodeInfo n,boolean hour){
        if(n==null)return -1;
        String unit=hour?"hours?":"minutes?";
        int min=hour?1:0,max=hour?12:59;
        for(CharSequence q:new CharSequence[]{n.getText(),n.getContentDescription(),android.os.Build.VERSION.SDK_INT>=30?n.getStateDescription():null}){
            String v=str(q).trim().toLowerCase(Locale.ROOT);
            java.util.regex.Matcher m=Pattern.compile("^(?:(?:"+unit+")\\s*[: ]\\s*)?([0-9]{1,2})(?:\\s+"+unit+")?$").matcher(v);
            if(m.matches()){int k=Integer.parseInt(m.group(1));if(k>=min&&k<=max)return k;}
        }
        AccessibilityNodeInfo.RangeInfo r=n.getRangeInfo();
        if(exactTimeRange(r,hour)){float v=r.getCurrent();if(v>=min&&v<=max&&Math.round(v)==v)return Math.round(v);}
        return -1;
    }
    private void adjustPickerHeader(List<AccessibilityNodeInfo>a,Planner.Step s,boolean hour,int expected,int nextPhase,String wanted){
        AccessibilityNodeInfo n=pickerHeader(a,hour);int current=pickerValue(n,hour);
        if(n==null||current<0){pause("Cannot read the "+(hour?"hour":"minute")+" control. Set "+wanted+" manually, then OK and Done. Inspect the picker before closing it.");return;}
        if(current==expected){pickerAttempts=0;previousPickerValue=-1;phase=nextPhase;later(150);return;}
        if(pickerAttempts>=65||pickerAttempts>0&&current==previousPickerValue){pause("The "+(hour?"hour":"minute")+" control did not advance reliably. Set "+wanted+" manually, then OK and Done.");return;}
        previousPickerValue=current;pickerAttempts++;
        boolean changed=false;
        if(pickerAttempts==1&&exactTimeRange(n.getRangeInfo(),hour)&&hasAction(n,AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId())){
            Bundle args=new Bundle();args.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,(float)expected);
            changed=n.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),args);
        }
        if(!changed){int action=expected>current?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
            if(hasAction(n,action))changed=n.performAction(action);
        }
        if(!changed){pause("No supported adjustment action for the "+(hour?"hour":"minute")+" control. Set "+wanted+" manually, then OK and Done.");return;}
        later(220);
    }
    private void timeStep(List<AccessibilityNodeInfo>a,Planner.Step s){
        if(!s.value.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]")){pause("Invalid time for "+s.label);return;}
        String[] t=s.value.split(":");int h24=Integer.parseInt(t[0]), hour=h24%12==0?12:h24%12, minute=Integer.parseInt(t[1]);
        String period=h24>=12?"PM":"AM", wanted=formatTime(s.value);
        if(phase==0){
            if(!timeDialog(a)&&fieldTimeMatches(a,s.label,s.value)){verified();later(150);return;}
            if(timeDialog(a)){pause("A time dialog is already open. Close it and retry "+s.label+", or set "+wanted+" manually then Done.");return;}
            AccessibilityNodeInfo n=findClickable(a,s.label);if(n==null){search(a,s);return;}
            if(!click(n)){pause("Open "+s.label+" and set "+wanted);return;}phase=1;later(450);return;
        }
        if(phase==8){
            if(!timeDialog(a)&&fieldTimeMatches(a,s.label,s.value)){verified();later(150);return;}
            pause("Verify "+s.label+" shows "+wanted+"; tap Done only when correct.");return;
        }
        if(!timeDialog(a)){pause("Open "+s.label+" and set hour "+hour+", minute "+t[1]+", "+period+". Then Done.");return;}
        status=s.label+": "+wanted+" — "+(phase<=3||phase==9?"hour":phase==4||phase==10?"minute":phase==5?"AM / PM":"verify");render();
        if(phase==9){adjustPickerHeader(a,s,true,hour,10,wanted);return;}
        if(phase==10){adjustPickerHeader(a,s,false,minute,5,wanted);return;}
        if(phase==1){
            AccessibilityNodeInfo ph=pickerHeader(a,true),pm=pickerHeader(a,false);note(stepName()+" — picker hour readable="+(pickerValue(ph,true)>=0)+", minute readable="+(pickerValue(pm,false)>=0));
            if(ph!=null&&pm!=null&&pickerValue(ph,true)>=0&&pickerValue(pm,false)>=0){phase=9;later(100);return;}
            if(timeEditable(a,"Hour")!=null&&timeEditable(a,"Minute")!=null){phase=3;later(100);return;}
            AccessibilityNodeInfo keyboard=firstClickable(a,"Switch to text input","Switch to keyboard input","Enter time","Text input","Keyboard input");
            if(keyboard!=null&&click(keyboard)){phase=2;later(350);return;}
            // Native dial support when hour/minute options expose explicit unit labels.
            AccessibilityNodeInfo choice=dialChoice(a,hour,"hour");
            if(choice!=null&&click(choice)){phase=4;later(350);return;}
            AccessibilityNodeInfo hours=firstClickable(a,"Select hours","Select hour","Hour","Hours");
            if(hours!=null&&click(hours)){phase=7;later(300);return;}
            pause("Set hour "+hour+", minute "+t[1]+", "+period+" manually, then OK and Done. Inspect the open picker if you want dial support.");return;
        }
        if(phase==2){if(timeEditable(a,"Hour")==null||timeEditable(a,"Minute")==null){pause("Set "+wanted+" in the picker, then OK and Done.");return;}phase=3;later(100);return;}
        if(phase==7){AccessibilityNodeInfo n=dialChoice(a,hour,"hour");if(n==null||!click(n)){pause("Select hour "+hour+", minute "+t[1]+", "+period+", then OK and Done.");return;}phase=4;later(350);return;}
        if(phase==3){
            AccessibilityNodeInfo n=timeEditable(a,"Hour");if(n==null||(!numericEquals(n,hour)&&!setText(n,String.valueOf(hour)))){pause("Enter hour "+hour+" manually, then complete "+wanted+".");return;}
            phase=4;later(300);return;
        }
        if(phase==4){
            AccessibilityNodeInfo n=timeEditable(a,"Minute");
            if(n!=null){if(!numericEquals(n,minute)&&!setText(n,t[1])){pause("Enter minute "+t[1]+" manually, then complete "+wanted+".");return;}}
            else {n=dialChoice(a,minute,"minute");if(n==null||!click(n)){pause("Select minute "+t[1]+" and "+period+", then OK and Done.");return;}}
            phase=5;later(300);return;
        }
        if(phase==5){
            AccessibilityNodeInfo n=findClickable(a,period);
            if(n==null||(!selected(n)&&!click(n))){pause("Select "+period+", confirm "+wanted+", then OK and Done.");return;}
            phase=6;later(300);return;
        }
        if(phase==6){
            boolean hh=numericEquals(timeEditable(a,"Hour"),hour)||selected(dialChoice(a,hour,"hour"))||pickerValue(pickerHeader(a,true),true)==hour;
            boolean mm=numericEquals(timeEditable(a,"Minute"),minute)||selected(dialChoice(a,minute,"minute"))||pickerValue(pickerHeader(a,false),false)==minute;
            boolean pp=selected(findClickable(a,period));
            AccessibilityNodeInfo ok=firstClickable(a,"OK","Confirm");
            if(hh&&mm&&pp&&ok!=null&&click(ok)){phase=8;later(450);return;}
            pause("Check hour "+hour+", minute "+t[1]+", "+period+". Tap OK in QuickDash, then Done.");return;
        }
        pause("Set "+wanted+" manually, then Done.");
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

    private static boolean selectedCategoryInForm(List<AccessibilityNodeInfo>a,String value){
        for(AccessibilityNodeInfo n:a)if(n.isVisibleToUser()&&"android.widget.ScrollView".equals(str(n.getClassName()))){
            List<AccessibilityNodeInfo> form=nodes(n);
            if(has(form,"Category"))return false;
            if(findClickable(form,value)!=null)return true;
        }
        return false;
    }
    // QuickDash renders the Flutter category popup as a separate scrollable View.
    // Identify it by known option descendants, not by screen coordinates.
    private static AccessibilityNodeInfo findOptionList(List<AccessibilityNodeInfo> a,Planner.Step s){
        Set<String> labels=new HashSet<>();
        if(s.label.equals("Category"))labels.addAll(Job.CATEGORIES);
        else if(s.label.equals("Discount Type"))labels.addAll(Arrays.asList("Percent","Amount"));
        else if(s.label.equals("Select module"))labels.addAll(Arrays.asList("Food","Groceries","Retail","Pharmacies","Flowers","Personal Care","Electronics","Baby","Convenience","Pet Supplies","Alcohol","Gourmet"));
        else labels.add(s.value);
        // Require a list with known options. Choose the tightest scrollable container.
        AccessibilityNodeInfo best=null;long bestArea=Long.MAX_VALUE;
        for(AccessibilityNodeInfo n:a){
            if(!n.isVisibleToUser()||!n.isScrollable())continue;
            List<AccessibilityNodeInfo> children=nodes(n);
            int hits=0;for(String label:labels)if(findClickable(children,label)!=null)hits++;
            int minimum=labels.size()>1?2:1;
            if(hits<minimum||has(children,"Price")||has(children,"Nutrition")||has(children,"Store Name"))continue;
            android.graphics.Rect b=new android.graphics.Rect();n.getBoundsInScreen(b);long area=(long)b.width()*b.height();
            if(area>0&&area<bestArea){best=n;bestArea=area;}
        }
        if(best!=null)return best;
        if(s.label.equals("Sub Category")||s.label.equals("Subcategory")){
            AccessibilityNodeInfo candidate=subcategoryPopup(a);
            if(candidate!=null&&findClickable(nodes(candidate),s.value)!=null)return candidate;
            return null;
        }
        // Non-scrollable short option lists: group the two or more exact options.
        if(labels.size()>1){
            for(AccessibilityNodeInfo n:a){
                if(!n.isVisibleToUser()||n.isEditable()||n.isClickable()||n.getChildCount()<2)continue;
                List<AccessibilityNodeInfo> children=nodes(n);
                if(children.size()>30||has(children,"Category")||has(children,"Price")||has(children,"Nutrition")||has(children,"Vendor Registration")||has(children,"Store Name"))continue;
                int hits=0;for(String label:labels)if(findClickable(children,label)!=null)hits++;
                if(hits<2)continue;
                android.graphics.Rect b=new android.graphics.Rect();n.getBoundsInScreen(b);long area=(long)b.width()*b.height();
                if(area>0&&area<bestArea){best=n;bestArea=area;}
            }
        }
        return best;
    }
    // In the captured Add Item screen, the popup is a separate View outside the
    // form ScrollView, containing a vertical group of clickable option rows.
    private static AccessibilityNodeInfo subcategoryPopup(List<AccessibilityNodeInfo> a){
        if(!has(a,"Add Item")||!(has(a,"Sub Category")||has(a,"Subcategory")))return null;
        AccessibilityNodeInfo best=null;long area=Long.MAX_VALUE;
        for(AccessibilityNodeInfo n:a){
            if(!n.isVisibleToUser()||n.isEditable()||n.isClickable()||n.getChildCount()<2)continue;
            boolean inForm=false;
            AccessibilityNodeInfo ancestor=n;
            for(int k=0;ancestor!=null&&k<35;k++,ancestor=ancestor.getParent())
                if("android.widget.ScrollView".equals(str(ancestor.getClassName()))){inForm=true;break;}
            if(inForm)continue;
            List<AccessibilityNodeInfo> sub=nodes(n);
            if(has(sub,"Add Item")||has(sub,"Submit")||has(sub,"Sub Category")||has(sub,"Price")||has(sub,"Nutrition"))continue;
            int rows=0;boolean valid=true;
            for(int j=0;j<n.getChildCount();j++){
                AccessibilityNodeInfo child=n.getChild(j);
                if(child==null||!child.isVisibleToUser())continue;
                if(!child.isClickable()||child.isEditable()||child.isPassword()||!"android.view.View".equals(str(child.getClassName()))){valid=false;break;}
                rows++;
            }
            if(!valid||rows<2)continue;
            android.graphics.Rect b=new android.graphics.Rect();n.getBoundsInScreen(b);long sz=(long)b.width()*b.height();
            if(sz>0&&sz<area){best=n;area=sz;}
        }
        return best;
    }
    private static String safeOptionLabel(AccessibilityNodeInfo n){
        if(n==null||n.isEditable()||n.isPassword()||!n.isClickable())return "";
        for(CharSequence q:new CharSequence[]{n.getText(),n.getContentDescription()}){
            String v=str(q).trim();
            if(v.matches("[\\p{L}\\p{M}][\\p{L}\\p{M}0-9 &'()/,.-]{0,79}")&&!v.matches(".*[0-9]{5,}.*"))return v;
        }
        return "";
    }
    private static boolean scrollOptions(AccessibilityNodeInfo popup,boolean forward){
        if(!popup.isScrollable())return false;
        return popup.performAction(forward?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
    }
    private static boolean scroll(List<AccessibilityNodeInfo>a,boolean forward){
        // Prefer the actual vertical form; never scroll language tabs in search of a field.
        for(AccessibilityNodeInfo n:a)if(n.isVisibleToUser()&&n.isScrollable()&&"android.widget.ScrollView".equals(str(n.getClassName()))&&n.performAction(forward?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD))return true;
        for(int i=a.size()-1;i>=0;i--){AccessibilityNodeInfo n=a.get(i);if(n.isVisibleToUser()&&n.isScrollable()&&!"android.widget.HorizontalScrollView".equals(str(n.getClassName()))&&n.performAction(forward?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD))return true;}return false;
    }
    private void capture(){AccessibilityNodeInfo r=root();if(!target.equals(pkg(r)))return;StringBuilder b=new StringBuilder("Package: "+target+"\nAccessibility structure (editable values omitted)\n");Set<String> known=new HashSet<>(Arrays.asList("Name","Description","Price","Category","Sub Category","Quantity","Discount Type","Discount","Add Item","Vendor Registration","Available Time Starts","Available Time Ends","Variation","Addons","Tag","Nutrition","Allergic Ingredients","Store Name","Address","City","State","Postal Code","First name","Last name","Phone","E-mail","Select module","Select zone","Select Time","Submit","Add new Option","Add New Variation","Add Variation","Option Name","Additional Price","Single","Multiple","Required","AM","PM","OK","Hour","Minute","Thumbnail Image","Item Images","Maximum Purchase Quantity","Max Purchase Quantity","Available Quantity","Stock Quantity","Food Type","Veg","Non Veg","Select hour","Select hours","Select minute","Select minutes","Hours","Minutes","Select time","Switch to text input","Switch to keyboard input","Enter time","Text input","Keyboard input","Cancel","Confirm","Subcategory","Select Subcategory","Add"));List<AccessibilityNodeInfo> all=nodes(r);boolean picker=timeDialog(all);AccessibilityNodeInfo subPopup=subcategoryPopup(all);List<AccessibilityNodeInfo> optionNodes=subPopup==null?Collections.emptyList():nodes(subPopup);for(AccessibilityNodeInfo n:all){if(!n.isVisibleToUser())continue;String h="";for(String label:known)if(matches(n,label)){h=label;break;}if(h.isEmpty())for(String label:Job.CATEGORIES)if(matches(n,label)){h=label;break;}if(h.isEmpty()&&optionNodes.contains(n))h=safeOptionLabel(n);if(h.isEmpty()&&picker&&!n.isEditable()&&!n.isPassword()){for(CharSequence q:new CharSequence[]{n.getText(),n.getContentDescription()}){String v=str(q).toLowerCase(Locale.ROOT).trim();if(v.matches("(?:select )?[0-9]{1,2}(?: hours?| minutes?)?")){h=v;break;}}}android.graphics.Rect rect=new android.graphics.Rect();n.getBoundsInScreen(rect);b.append(str(n.getClassName())).append(" label=").append(h).append(" editable=").append(editable(n)).append(" clickable=").append(n.isClickable()).append(" scrollable=").append(n.isScrollable()).append(" selected=").append(n.isSelected()).append(" checked=").append(n.isCheckable()?n.isChecked():"n/a").append(" bounds=").append(rect.toShortString());
        if(picker&&"android.widget.SeekBar".equals(str(n.getClassName()))){
            AccessibilityNodeInfo hour=pickerHeader(all,true),minute=pickerHeader(all,false);boolean isHour=n.equals(hour),isMinute=n.equals(minute);
            b.append(" pickerRole=").append(isHour?"hour":isMinute?"minute":"unknown");
            if(isHour||isMinute)b.append(" pickerValue=").append(pickerValue(n,isHour));
            AccessibilityNodeInfo.RangeInfo range=n.getRangeInfo();if(range!=null)b.append(" range=").append(range.getMin()).append("..").append(range.getMax()).append(" current=").append(range.getCurrent());
            b.append(" actions=");for(AccessibilityNodeInfo.AccessibilityAction action:n.getActionList())b.append(action.getId()).append(',');
        }
        if(editable(n)){b.append(" focused=").append(n.isFocused()).append(" hintPresent=").append(n.getHintText()!=null).append(" setTextAction=").append(n.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_TEXT)).append(" showingHint=").append(n.isShowingHintText());}
        b.append('\n');}getSharedPreferences(PREF,0).edit().putString("inspection",b.toString()).apply();status="Inspector report captured locally. Open Assistant to copy it.";render();}
}
