package com.muhhammaddu.quickdashassistant;

import org.json.*;
import java.util.*;

final class Planner {
    static final String[] FIELDS={"name","description","category","subcategory","price","discount","quantity","variations","addons","nutrition","allergens","tags","availability","thumbnail","gallery","translations"};
    static final String[] MODES={"auto","default","manual","disabled"};
    static final String[] LABELS={"Item name","Description","Category","Subcategory","Price","Discount","Quantity","Variations","Add-ons","Nutrition","Allergens","Tags","Availability","Thumbnail","Additional images","Translations"};
    static final class Step {
        final String kind,label,value,screen; final boolean required;
        Step(String k,String l,String v,boolean r,String s){kind=k;label=l;value=v;required=r;screen=s;}
    }
    static JSONObject obj(JSONObject a,String key){ JSONObject v=a==null?null:a.optJSONObject(key);return v==null?new JSONObject():v; }
    static String mode(Job j,JSONObject item,String field){
        String v=Job.s(obj(item,"policies"),field); if(v.isEmpty())v=Job.s(obj(j.data,"policies"),field);
        if(Arrays.asList(MODES).contains(v))return v;
        if(Arrays.asList("variations","addons","nutrition","discount","quantity","translations").contains(field))return "disabled";
        if(field.equals("subcategory"))return "manual";
        if(field.equals("availability"))return "default";
        return "auto";
    }
    static Object value(Job j,JSONObject item,String field){
        JSONObject d=obj(j.data,"defaults"); String m=mode(j,item,field); Object own=item.opt(field), def=d.opt(field);
        if(m.equals("default")) return own==null?def:own;
        return own==null?def:own;
    }
    static boolean blank(Object o){return o==null||o==JSONObject.NULL||o.toString().trim().isEmpty()||o instanceof JSONArray&&((JSONArray)o).length()==0;}
    static void add(List<Step> a,Job j,JSONObject i,String f,String label,String kind,boolean req){
        String m=mode(j,i,f); Object val=value(j,i,f);
        if(m.equals("disabled")){if(req)a.add(new Step("manual",label,"Required field disabled; enter it yourself",true,"item"));return;}
        if(m.equals("manual")){if(req||!blank(val))a.add(new Step("manual",label,blank(val)?"":val.toString(),req,"item"));return;}
        if(blank(val)){if(req)a.add(new Step("manual",label,"Missing value",true,"item"));return;}
        a.add(new Step(kind,label,val.toString(),req,"item"));
    }
    static List<Step> item(Job j,JSONObject i,List<String> imageNames){
        List<Step>a=new ArrayList<>();
        add(a,j,i,"name","Name","text",true);add(a,j,i,"description","Description","text",false);
        add(a,j,i,"category","Category","select",true);
        String sub=mode(j,i,"subcategory"); Object sv=value(j,i,"subcategory");
        if(!sub.equals("disabled")){
            if(!blank(sv)&&!sub.equals("manual"))a.add(new Step("select","Sub Category",sv.toString(),false,"item"));
            else a.add(new Step("manual","Subcategory","Select if QuickDash requires it; otherwise skip",false,"item"));
        }
        add(a,j,i,"nutrition","Nutrition","manual",false);add(a,j,i,"allergens","Allergic Ingredients","manual",false);
        add(a,j,i,"price","Price","text",true);
        Object discount=value(j,i,"discount"); String dm=mode(j,i,"discount");
        if(!dm.equals("disabled")&&!blank(discount)&&discount instanceof JSONObject&&!dm.equals("manual")){
            JSONObject d=(JSONObject)discount;a.add(new Step("select","Discount Type",Job.s(d,"type"),false,"item"));a.add(new Step("text","Discount",Job.s(d,"value"),false,"item"));
        }else if(dm.equals("manual"))a.add(new Step("manual","Discount",blank(discount)?"":discount.toString(),false,"item"));
        add(a,j,i,"quantity","Quantity","text",false);
        add(a,j,i,"variations","Variations","variation",false);add(a,j,i,"addons","Addons","manual",false);add(a,j,i,"tags","Tag","manual",false);
        String tm=mode(j,i,"availability"); Object t=value(j,i,"availability");
        if(!tm.equals("disabled")){
            if(t instanceof JSONObject&&!tm.equals("manual")){JSONObject v=(JSONObject)t; a.add(new Step("time","Available Time Starts",Job.s(v,"start"),false,"item"));a.add(new Step("time","Available Time Ends",Job.s(v,"end"),false,"item"));}
            else if(tm.equals("manual"))a.add(new Step("manual","Availability",blank(t)?"":t.toString(),false,"item"));
        }
        JSONObject im=obj(i,"images"); String thumb=Job.s(im,"thumbnail");
        String th=mode(j,i,"thumbnail"); if(!th.equals("disabled"))a.add(new Step(!th.equals("manual")&&!thumb.isEmpty()?"image":"manual","Thumbnail Image",thumb.isEmpty()?"Choose an approved image, if required":(imageNames.isEmpty()?thumb:imageNames.get(0)),false,"item"));
        JSONArray g=im.optJSONArray("gallery");if(!mode(j,i,"gallery").equals("disabled")&&g!=null&&g.length()>0){int start=thumb.isEmpty()||th.equals("disabled")?0:1; a.add(new Step(mode(j,i,"gallery").equals("manual")?"manual":"image","Item Images",String.join("\n",imageNames.subList(Math.min(start,imageNames.size()),imageNames.size())),false,"item"));}
        add(a,j,i,"translations","Translations","manual",false);
        // Finish automatic fields before optional manual review. Keep ordering of automatic controls.
        List<Step> ordered=new ArrayList<>();for(Step s:a)if(!s.kind.equals("manual")||s.required)ordered.add(s);for(Step s:a)if(s.kind.equals("manual")&&!s.required)ordered.add(s);a=ordered;
        a.add(new Step("review","Review and submit","Check all fields, then tap Submit in QuickDash. Confirm success in Assistant.",true,"item"));
        return a;
    }
    static void v(List<Step>a,JSONObject v,String key,String label,String kind,boolean req,String screen){String x=Job.s(v,key);if(!x.isEmpty())a.add(new Step(kind,label,x,req,screen));else if(req)a.add(new Step("manual",label,"Missing value — enter locally",true,screen));}
    static List<Step> vendor(Job j,List<String> brand){
        JSONObject v=obj(j.data,"vendor"), owner=obj(v,"owner"),p=obj(v,"payment");List<Step>a=new ArrayList<>();
        String first="vendor1", second="vendor2";
        String name=Job.s(v,"store_name");a.add(new Step("text","Store Name",name.isEmpty()?Job.s(j.data,"business_name"):name,true,first));
        if(!brand.isEmpty())a.add(new Step("manual","Store logo / cover",String.join("\n",brand),false,first));
        v(a,v,"zone","Select zone","select",false,first);v(a,v,"module","Select module","select",true,first);
        a.add(new Step("manual","Map location","Confirm the actual business pin in QuickDash",true,first));
        v(a,v,"address","Address","text",true,first);v(a,v,"city","City","text",true,first);v(a,v,"state","State","text",true,first);v(a,v,"postal_code","Postal Code","text",true,first);v(a,v,"vat_tax","Vat/Tax","text",false,first);v(a,v,"tin","Shop TIN Number","manual",true,first);v(a,v,"preparation_time","Select Time","manual",false,first);
        a.add(new Step("transition","Continue vendor registration","Review page one, tap Submit in QuickDash, then tap Continue when Owner Information appears.",true,first));
        v(a,owner,"first_name","First name","text",true,second);v(a,owner,"last_name","Last name","text",true,second);v(a,owner,"phone","Phone","text",true,second);v(a,owner,"email","E-mail","text",true,second);
        a.add(new Step("manual","Password and confirmation","Owner enters credentials locally. Assistant never reads or stores passwords.",true,second));v(a,owner,"date_of_birth","Date of Birth","manual",true,second);
        v(a,p,"method","Payment Information","manual",true,second);v(a,p,"provider","Mobile money provider","manual",false,second);v(a,p,"payout_schedule","Payout Schedule","manual",false,second);
        a.add(new Step("manual","Payment account details","Owner enters and verifies their own payment information locally.",true,second));a.add(new Step("review","Review vendor registration","Verify all details with the owner, then submit manually in QuickDash.",true,second));return a;
    }
}
