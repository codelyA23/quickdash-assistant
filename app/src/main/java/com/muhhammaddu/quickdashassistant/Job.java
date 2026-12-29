package com.muhhammaddu.quickdashassistant;

import android.content.*;
import android.net.Uri;
import android.provider.MediaStore;
import android.graphics.BitmapFactory;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

final class Job {
    static final int MAX_IMAGE = 2_000_000, MAX_JSON = 1_000_000;
    static final long MAX_PACKAGE = 100_000_000L;
    static final Set<String> CATEGORIES = new HashSet<>(Arrays.asList("Rice & Noodles","Snacks","Chicken & Meat","Soups","Vegetarian","Drinks & Beverage","Burgers","Sides","Sandwiches","Smoothie","Ice Cream","Asian","Healthy","European","Sushi","African","Thai","Middle East","Soul Food/Black America","American","Indian","Dairy","Italian","Seafood","Breakfast","Main Course","Desserts","Starters","Salads","Bakery","Chinese","Fast Food","Mexican","Pizza"));
    final JSONObject data; final File dir; final String id; final JSONArray items;
    Job(JSONObject data, File dir) throws Exception {
        this.data=data; this.dir=dir; this.id=data.getString("job_id"); this.items=data.getJSONArray("items");
        validate();
    }
    static String s(JSONObject o,String k) { return o==null || o.isNull(k) ? "" : o.optString(k, "").trim(); }
    static boolean safeId(String s) { return s.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,79}"); }
    static Job load(Context c) throws Exception {
        String selected=c.getSharedPreferences("profiles",0).getString("active","");
        if(!safeId(selected)) return null;
        File f=new File(c.getFilesDir(),"jobs/"+selected+"/manifest.json");
        if(!f.isFile()) return null;
        return new Job(new JSONObject(new String(read(new FileInputStream(f),MAX_JSON),StandardCharsets.UTF_8)), f.getParentFile());
    }
    static byte[] read(InputStream in, long max) throws IOException {
        try(InputStream src=in; ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            copy(src,out,max); return out.toByteArray();
        }
    }
    static long copy(InputStream in,OutputStream out,long max) throws IOException {
        byte[] b=new byte[8192]; long n=0; int l;
        while((l=in.read(b))!=-1) { n+=l; if(n>max) throw new IOException("File exceeds permitted size"); out.write(b,0,l); }
        return n;
    }
    static void delete(File f) { if(f.isDirectory()) { File[] list=f.listFiles(); if(list!=null) for(File x:list) delete(x); } f.delete(); }
    static Job importFile(Context c, Uri uri) throws Exception {
        File stage=new File(c.getFilesDir(),"staging"); delete(stage); if(!stage.mkdirs()) throw new IOException("Cannot create staging directory");
        try {
            InputStream raw=c.getContentResolver().openInputStream(uri); if(raw==null) throw new IOException("Cannot open file");
            try(BufferedInputStream in=new BufferedInputStream(raw)) {
                in.mark(4); int a=in.read(),b=in.read(); in.reset();
                if(a=='P' && b=='K') {
                    Set<String> names=new HashSet<>(); long total=0; int count=0;
                    try(ZipInputStream zip=new ZipInputStream(in)) {
                        ZipEntry e; while((e=zip.getNextEntry())!=null) {
                            String n=e.getName(); if(++count>1000) throw new IOException("Too many ZIP entries");
                            if(e.isDirectory()) { if(!n.equals("images/")) throw new IOException("Unexpected ZIP directory"); continue; }
                            if(!n.equals("manifest.json") && !n.matches("images/[A-Za-z0-9][A-Za-z0-9_.-]{0,150}\\.(?i:jpg|jpeg|png|webp)")) throw new IOException("Unexpected ZIP path: "+n);
                            if(!names.add(n)) throw new IOException("Duplicate ZIP entry: "+n);
                            File f=new File(stage,n); if(!f.getCanonicalPath().startsWith(stage.getCanonicalPath()+File.separator)) throw new IOException("Invalid ZIP path");
                            f.getParentFile().mkdirs(); try(FileOutputStream o=new FileOutputStream(f)) { total+=copy(zip,o,n.equals("manifest.json")?MAX_JSON:MAX_IMAGE); }
                            if(total>MAX_PACKAGE) throw new IOException("Package exceeds 100 MB expanded"); zip.closeEntry();
                        }
                    }
                } else { try(FileOutputStream out=new FileOutputStream(new File(stage,"manifest.json"))) { copy(in,out,MAX_JSON); } }
            }
            File manifest=new File(stage,"manifest.json"); if(!manifest.isFile()) throw new IOException("ZIP needs manifest.json at its root");
            JSONObject data=new JSONObject(new String(read(new FileInputStream(manifest),MAX_JSON),StandardCharsets.UTF_8)); Job candidate=new Job(data,stage);
            File parent=new File(c.getFilesDir(),"jobs"); parent.mkdirs();
            File dest=new File(parent,candidate.id), backup=new File(c.getFilesDir(),"previous"); delete(backup);
            if(dest.exists()&&!dest.renameTo(backup)) throw new IOException("Could not preserve previous job");
            if(!stage.renameTo(dest)) { backup.renameTo(dest); throw new IOException("Could not install new job"); }
            delete(backup); c.getSharedPreferences("profiles",0).edit().putString("active",candidate.id).apply(); return new Job(data,dest);
        } finally { delete(stage); }
    }
    void validate() throws Exception {
        if(data.getInt("schema_version")!=1 || !safeId(id)) throw new IOException("Unsupported schema version or job ID");
        if(!"NLE".equals(data.getString("currency"))) throw new IOException("Currency must be NLE; confirm QuickDash displays NLE");
        if(s(data,"business_name").isEmpty()) throw new IOException("business_name is required");
        JSONObject defaults=data.optJSONObject("defaults"); if(defaults!=null) { nonnegative(defaults,"quantity",false); JSONObject time=defaults.optJSONObject("availability"); if(time!=null) for(String k:new String[]{"start","end"}) if(!s(time,k).matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]")) throw new IOException("Default times must use HH:mm"); }
        JSONObject vendor=data.optJSONObject("vendor");
        if(vendor!=null) {
            JSONObject branding=vendor.optJSONObject("branding"); if(branding!=null) { checkImage(s(branding,"logo")); checkImage(s(branding,"cover")); }
            JSONObject owner=vendor.optJSONObject("owner"); if(owner!=null && (owner.has("password")||owner.has("confirm_password")||owner.has("pin")||owner.has("otp"))) throw new IOException("Passwords must not be in the import package");
            JSONObject pay=vendor.optJSONObject("payment"); if(pay!=null && (pay.has("pin")||pay.has("otp")||pay.has("password")||pay.has("account_number")||pay.has("routing_number")||pay.has("mobile_money_number"))) throw new IOException("Enter payment credentials locally, not in packages"); if(pay!=null && "Mobile Money".equals(s(pay,"method")) && !"Q Money".equals(s(pay,"provider"))) throw new IOException("Only Q Money is supported by the captured mobile money form");
        }
        if(items.length()>500) throw new IOException("Maximum 500 items per job");
        Set<String> ids=new HashSet<>();
        for(int i=0;i<items.length();i++) {
            JSONObject x=items.getJSONObject(i); String key=s(x,"id");
            if(!safeId(key)||!ids.add(key)||s(x,"name").isEmpty()) throw new IOException("Item "+(i+1)+": missing name or invalid/duplicate ID");
            if(!s(x,"category").isEmpty()&&!CATEGORIES.contains(s(x,"category"))) throw new IOException(key+": invalid QuickDash category");
            nonnegative(x,"price",false); nonnegative(x,"quantity",false);
            if(x.has("quantity")&&!x.isNull("quantity") && x.getDouble("quantity")%1!=0) throw new IOException(key+": quantity must be whole");
            JSONObject discount=x.optJSONObject("discount"); if(discount!=null) {
                nonnegative(discount,"value",true); String t=s(discount,"type"); double d=discount.getDouble("value");
                if(!(t.equals("Percent")&&d<=100 || t.equals("Amount")&&(!x.has("price")||x.isNull("price")||d<=x.getDouble("price")))) throw new IOException(key+": invalid discount");
            }
            JSONObject time=x.optJSONObject("availability"); if(time!=null) for(String k:new String[]{"start","end"}) if(!s(time,k).matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]")) throw new IOException(key+": availability must use HH:mm");
            JSONArray v=x.optJSONArray("variations"); if(v!=null) for(int j=0;j<v.length();j++) {
                JSONObject group=v.getJSONObject(j); if(s(group,"name").isEmpty()||!Arrays.asList("Single","Multiple").contains(s(group,"type"))||!(group.opt("required") instanceof Boolean)) throw new IOException(key+": invalid variation");
                JSONArray opts=group.getJSONArray("options"); if(opts.length()==0) throw new IOException(key+": empty variation");
                for(int k=0;k<opts.length();k++){ JSONObject option=opts.getJSONObject(k); if(s(option,"name").isEmpty()) throw new IOException(key+": empty variation option"); nonnegative(option,"additional_price",true); }
            }
            JSONObject images=x.optJSONObject("images"); if(images!=null) { checkImage(s(images,"thumbnail")); JSONArray more=images.optJSONArray("gallery"); if(more!=null) for(int k=0;k<more.length();k++) checkImage(more.getString(k)); }
        }
    }
    static void nonnegative(JSONObject o,String k,boolean required) throws Exception {
        if(!o.has(k)||o.isNull(k)) { if(required) throw new IOException("Missing "+k); return; }
        if(!(o.opt(k) instanceof Number)||!Double.isFinite(o.getDouble(k))||o.getDouble(k)<0) throw new IOException(k+" must be a nonnegative number");
    }
    void checkImage(String p) throws Exception {
        if(p.isEmpty()) return;
        if(!p.matches("images/[A-Za-z0-9][A-Za-z0-9_.-]{0,150}\\.(?i:jpg|jpeg|png|webp)")) throw new IOException("Invalid image path: "+p);
        File f=new File(dir,p); if(!f.isFile()||f.length()>MAX_IMAGE||f.length()==0) throw new IOException("Missing or oversized image: "+p);
        BitmapFactory.Options o=new BitmapFactory.Options(); o.inJustDecodeBounds=true; BitmapFactory.decodeFile(f.getPath(),o);
        if(o.outWidth<=0||o.outHeight<=0) throw new IOException("Invalid image: "+p);
        String mime=imageMime(f.getName()); if(!mime.equals(o.outMimeType)) throw new IOException("Image format does not match extension: "+p);
    }
    static String imageMime(String p) { String n=p.toLowerCase(Locale.ROOT); return n.endsWith(".png")?"image/png":n.endsWith(".webp")?"image/webp":"image/jpeg"; }
    String imageName(JSONObject item,String path,int position) { return id+"_"+s(item,"id")+"_"+(position==0?"thumbnail":"gallery_"+position)+path.substring(path.lastIndexOf('.')).toLowerCase(Locale.ROOT); }
    List<String> exportImages(Context c,JSONObject item) throws Exception {
        List<String> names=new ArrayList<>(); JSONObject im=item.optJSONObject("images"); if(im==null) return names;
        String thumb=s(im,"thumbnail"); if(!thumb.isEmpty()&&!Planner.mode(this,item,"thumbnail").equals("disabled")) names.add(export(c,thumb,imageName(item,thumb,0)));
        JSONArray g=im.optJSONArray("gallery"); if(g!=null&&!Planner.mode(this,item,"gallery").equals("disabled")) for(int i=0;i<g.length();i++) { String p=g.getString(i); names.add(export(c,p,imageName(item,p,i+1))); }
        return names;
    }
    String export(Context c,String source,String name) throws Exception {
        File f=new File(dir,source); checkImage(source); String rel="Pictures/QuickDashAssistant/"+id+"/";
        ContentResolver cr=c.getContentResolver(); Uri collection=MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        // Avoid duplicates on repeated exports; do not overwrite other apps' media.
        try(android.database.Cursor cur=cr.query(collection,new String[]{MediaStore.Images.Media._ID,MediaStore.Images.Media.SIZE},MediaStore.Images.Media.DISPLAY_NAME+"=? AND "+MediaStore.Images.Media.RELATIVE_PATH+"=?",new String[]{name,rel},null)) {
            if(cur!=null&&cur.moveToFirst()) { if(cur.getLong(1)==f.length()){ Uri old=ContentUris.withAppendedId(collection,cur.getLong(0)); InputStream oldIn=cr.openInputStream(old); if(oldIn!=null&&Arrays.equals(read(oldIn,MAX_IMAGE),read(new FileInputStream(f),MAX_IMAGE))) return name; } throw new IOException("Image name collision; remove old exported image: "+name); }
        }
        ContentValues cv=new ContentValues(); cv.put(MediaStore.Images.Media.DISPLAY_NAME,name); cv.put(MediaStore.Images.Media.MIME_TYPE,imageMime(name)); cv.put(MediaStore.Images.Media.RELATIVE_PATH,rel); cv.put(MediaStore.Images.Media.IS_PENDING,1);
        Uri u=cr.insert(collection,cv); if(u==null) throw new IOException("Could not export image");
        try { try(InputStream in=new FileInputStream(f); OutputStream out=cr.openOutputStream(u)) { if(out==null) throw new IOException("Cannot write media"); copy(in,out,MAX_IMAGE); } cv.clear(); cv.put(MediaStore.Images.Media.IS_PENDING,0); cr.update(u,cv,null,null); } catch(Exception e){ cr.delete(u,null,null); throw e; }
        return name;
    }
    void persist() throws Exception {
        validate(); byte[] bytes=data.toString(2).getBytes(StandardCharsets.UTF_8); if(bytes.length>MAX_JSON) throw new IOException("Manifest exceeds size limit");
        android.util.AtomicFile file=new android.util.AtomicFile(new File(dir,"manifest.json")); FileOutputStream out=file.startWrite();
        try { out.write(bytes); file.finishWrite(out); } catch(Exception e) { file.failWrite(out); throw e; }
    }
    static List<String> profiles(Context c) { List<String> names=new ArrayList<>(); File[] list=new File(c.getFilesDir(),"jobs").listFiles(); if(list!=null) for(File f:list) if(f.isDirectory()&&safeId(f.getName())&&new File(f,"manifest.json").isFile()) names.add(f.getName()); Collections.sort(names); return names; }
    static void select(Context c,String id) { if(safeId(id)) c.getSharedPreferences("profiles",0).edit().putString("active",id).apply(); }
    boolean saved(Context c, String key) { return c.getSharedPreferences("progress",0).getBoolean(id+"/"+key,false); }
    void saved(Context c,String key,boolean yes) { c.getSharedPreferences("progress",0).edit().putBoolean(id+"/"+key,yes).apply(); }
}
