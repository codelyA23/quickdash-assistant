package com.muhhammaddu.quickdashassistant;

import android.inputmethodservice.InputMethodService;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.text.InputType;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Opt-in local input method. No keystroke collection, storage, or network. */
public final class QuickDashKeyboard extends InputMethodService {
    private static QuickDashKeyboard active;
    @Override public void onStartInput(EditorInfo info,boolean restarting){super.onStartInput(info,restarting);active=this;}
    @Override public void onFinishInput(){if(active==this)active=null;super.onFinishInput();}
    @Override public void onDestroy(){if(active==this)active=null;super.onDestroy();}
    @Override public boolean onEvaluateFullscreenMode(){return false;}
    @Override public View onCreateInputView(){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(20,14,20,14);
        TextView text=new TextView(this);text.setText("QuickDash Text Input • menu automation only");panel.addView(text);
        Button switcher=new Button(this);switcher.setText("Switch to your usual keyboard");
        switcher.setOnClickListener(v->((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).showInputMethodPicker());panel.addView(switcher);
        return panel;
    }
    private InputConnection connection(){
        EditorInfo e=getCurrentInputEditorInfo();
        if(e==null||!FormService.QUICKDASH.equals(e.packageName))return null;
        int type=e.inputType, cls=type&InputType.TYPE_MASK_CLASS, variant=type&InputType.TYPE_MASK_VARIATION;
        if(cls!=InputType.TYPE_CLASS_TEXT&&cls!=InputType.TYPE_CLASS_NUMBER)return null;
        if(cls==InputType.TYPE_CLASS_TEXT&&(variant==InputType.TYPE_TEXT_VARIATION_PASSWORD||variant==InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD||variant==InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))return null;
        if(cls==InputType.TYPE_CLASS_NUMBER&&variant==InputType.TYPE_NUMBER_VARIATION_PASSWORD)return null;
        return getCurrentInputConnection();
    }
    static boolean available(){return active!=null&&active.connection()!=null;}
    private static ExtractedText current(InputConnection ic){
        ExtractedTextRequest r=new ExtractedTextRequest();r.hintMaxChars=4096;r.hintMaxLines=100;
        ExtractedText e=ic.getExtractedText(r,0);
        if(e==null||e.text==null||e.startOffset!=0||e.partialStartOffset>=0||e.text.length()>4096)return null;
        return e;
    }
    static String replace(String value){
        if(!available()||value==null||value.length()>4096)return "unavailable";
        InputConnection ic=active.connection();if(ic==null)return "unavailable";
        try{
            ExtractedText e=current(ic);if(e==null)return "cannot-read-current-editor";
            if(value.contentEquals(e.text))return "already-matches";
            ic.beginBatchEdit();
            try{
                if(!ic.setSelection(0,e.text.length()))return "selection-rejected";
                if(!ic.commitText(value,1))return "commit-rejected";
                return "committed";
            }finally{ic.endBatchEdit();}
        }catch(RuntimeException ex){return "editor-error";}
    }
    static boolean matches(String value){
        if(!available())return false;
        try{InputConnection ic=active.connection();if(ic==null)return false;ExtractedText e=current(ic);return e!=null&&value.contentEquals(e.text);}catch(RuntimeException ex){return false;}
    }
}
