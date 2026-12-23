package cn.shiye.scanner;

import android.graphics.Bitmap;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Library {
    static final class Page {
        String source, image, text="";
        int rotation, filter, ink=Paper.DEFAULT_INK;
        static final int CLEAN_REVISION=2;
        int cleanRevision=CLEAN_REVISION;
        CornerCut cut;
        boolean clean;
        float[] corners;
        Page(String source){this.source=source;}
        Page(JSONObject o)throws JSONException{
            source=o.getString("source");image=o.getString("image");text=o.optString("text");
            rotation=o.getInt("rotation");filter=o.getInt("filter");corners=new float[8];
            clean=o.optBoolean("clean",false);
            cleanRevision=o.optInt("cleanRevision",0);
            JSONObject mask=o.optJSONObject("cornerCut");
            if(mask!=null)cut=new CornerCut(mask.getInt("corner"),
                (float)mask.getDouble("width"),(float)mask.getDouble("height"));
            ink=o.optInt("ink",Paper.DEFAULT_INK);
            for(int i=0;i<8;i++)corners[i]=(float)o.getJSONArray("corners").getDouble(i);
        }
        JSONObject json()throws JSONException{
            return new JSONObject().put("source",source).put("image",image).put("text",text)
                .put("rotation",rotation).put("filter",filter).put("corners",new JSONArray(corners))
                .put("clean",clean).put("ink",ink).put("cleanRevision",cleanRevision)
                .put("cornerCut",cut==null?null:new JSONObject().put("corner",cut.corner())
                    .put("width",cut.width()).put("height",cut.height()));
        }
    }
    static final class Doc {
        String id=UUID.randomUUID().toString(),name;
        boolean card,star;
        long time;
        ArrayList<Page> pages=new ArrayList<>();
        Doc(String name,boolean card){this.name=name;this.card=card;}
        Doc(JSONObject o)throws JSONException{
            id=o.getString("id");name=o.getString("name");time=o.getLong("time");
            card=o.optBoolean("card");star=o.optBoolean("star");
            JSONArray a=o.getJSONArray("pages");
            for(int i=0;i<a.length();i++)pages.add(new Page(a.getJSONObject(i)));
        }
        JSONObject json()throws JSONException{
            JSONArray a=new JSONArray();
            for(Page p:pages)a.put(p.json());
            return new JSONObject().put("id",id).put("name",name).put("time",time).put("card",card).put("star",star).put("pages",a);
        }
        Doc copy(){
            try{return new Doc(json());}catch(JSONException e){throw new IllegalStateException(e);}
        }
        boolean matches(String q){
            if(name.toLowerCase(Locale.ROOT).contains(q))return true;
            for(Page p:pages)if(p.text.toLowerCase(Locale.ROOT).contains(q))return true;
            return false;
        }
        String allText(){
            StringBuilder b=new StringBuilder();
            for(Page p:pages)if(!p.text.trim().isEmpty()){
                if(b.length()!=0)b.append("\n\n");
                b.append(p.text);
            }
            return b.toString();
        }
    }
    final File root;
    Library(File root){this.root=root;}
    File dir(Doc d){return new File(root,d.id);}
    File file(Doc d,String s){return new File(dir(d),s);}
    File thumb(Doc d,Page p){return file(d,p.image+".thumb");}
    private AtomicFile meta(Doc d){return new AtomicFile(file(d,"document.json"));}
    List<Doc> list(){
        List<Doc> docs=new ArrayList<>();
        File[] entries=root.listFiles(File::isDirectory);
        if(entries!=null)for(File f:entries){
            try{
                byte[] data=new AtomicFile(new File(f,"document.json")).readFully();
                Doc d=new Doc(new JSONObject(new String(data,StandardCharsets.UTF_8)));
                if(f.getName().equals(d.id)&&!d.pages.isEmpty())docs.add(d);
            }catch(Exception ignored){}
        }
        docs.sort((a,b)->Long.compare(b.time,a.time));
        return docs;
    }
    void save(Doc d)throws IOException, JSONException{
        d.time=System.currentTimeMillis();
        byte[] bytes=d.json().toString().getBytes(StandardCharsets.UTF_8);
        AtomicFile a=meta(d);
        FileOutputStream out=a.startWrite();
        try{out.write(bytes);a.finishWrite(out);}catch(IOException e){a.failWrite(out);throw e;}
        Set<String> used=new HashSet<>();
        for(Page p:d.pages){
            used.add(p.image);used.add(p.source);used.add(p.image+".thumb");
        }
        File[] files=dir(d).listFiles();
        if(files!=null)for(File f:files)if(f.getName().contains(".jpg")&&!used.contains(f.getName()))f.delete();
    }
    void delete(Doc d)throws IOException{
        File[] files=dir(d).listFiles();
        if(files!=null)for(File f:files)if(!f.delete())throw new IOException("删除失败，请重试");
        if(dir(d).exists()&&!dir(d).delete())throw new IOException("文件夹删除失败");
    }
    void setImage(Doc d,Page p,Bitmap b)throws IOException{
        String file=UUID.randomUUID()+".jpg";
        Images.save(b,file(d,file),97);
        Bitmap thumb=Images.scaled(b,225);
        Images.save(thumb,file(d,file+".thumb"),86);
        if(thumb!=b)thumb.recycle();
        p.image=file;
    }
    void addCard(Doc d,Bitmap cropped)throws IOException{
        if(!dir(d).isDirectory()&&!dir(d).mkdirs())throw new IOException("无法创建证件文件夹");
        Page p=new Page("");
        p.corners=Edges.whole();
        setImage(d,p,cropped);
        // Re-editing can recover the original card, never the surrounding scene.
        p.source=p.image;
        d.pages.add(p);
    }
    Page add(Doc d,Bitmap b,int filter,boolean detect)throws IOException{
        if(!dir(d).isDirectory()&&!dir(d).mkdirs())throw new IOException("无法创建文件夹，请检查剩余空间");
        Page p=new Page(UUID.randomUUID()+".jpg");
        Images.save(b,file(d,p.source),96);
        p.corners=detect?Images.detect(b):Edges.whole();
        p.filter=filter;
        p.clean=detect&&!d.card;
        Bitmap result=Images.render(b,p.corners,filter,p.clean,p.ink);
        try{setImage(d,p,result);}finally{result.recycle();}
        d.pages.add(p);return p;
    }
}
