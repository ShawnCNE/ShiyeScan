package cn.shiye.scanner;

import android.content.ContentResolver;
import android.graphics.*;
import android.net.Uri;
import androidx.exifinterface.media.ExifInterface;
import java.io.*;

final class Images {
    static final String[] FILTERS={"原图","增强","黑白","灰度"};
    private static final Paint SMOOTH=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);

    static Bitmap load(ContentResolver cr,Uri uri) throws IOException {
        BitmapFactory.Options o=new BitmapFactory.Options();
        o.inJustDecodeBounds=true;
        try(InputStream in=cr.openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}
        if(o.outWidth<16||o.outHeight<16)throw new IOException("图片无法读取，请换一张图片");
        int longEdge=Math.max(o.outWidth,o.outHeight);
        o.inJustDecodeBounds=false;
        o.inSampleSize=1;
        while(longEdge/o.inSampleSize>3200)o.inSampleSize*=2;
        Bitmap bm;
        try(InputStream in=cr.openInputStream(uri)){bm=BitmapFactory.decodeStream(in,null,o);}
        if(bm==null)throw new IOException("无法解码图片");
        int rotation=0; boolean flip=false;
        try(InputStream in=cr.openInputStream(uri)){
            if(in!=null){
                ExifInterface exif=new ExifInterface(in);
                rotation=exif.getRotationDegrees();flip=exif.isFlipped();
            }
        }catch(IOException ignored){}
        Matrix m=new Matrix();
        float s=Math.min(1f,2304f/Math.max(bm.getWidth(),bm.getHeight()));
        m.setScale(flip?-s:s,s);m.postRotate(rotation);
        Bitmap result=Bitmap.createBitmap(bm,0,0,bm.getWidth(),bm.getHeight(),m,true);
        if(result!=bm)bm.recycle();
        if(result.hasAlpha()){
            Bitmap solid=Bitmap.createBitmap(result.getWidth(),result.getHeight(),Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(solid);c.drawColor(Color.WHITE);c.drawBitmap(result,0,0,SMOOTH);
            result.recycle();result=solid;
        }
        return result;
    }
    static Bitmap rotate(Bitmap source,int turns){
        if(turns%4==0)return source;
        Matrix m=new Matrix();m.setRotate(turns*90);
        return Bitmap.createBitmap(source,0,0,source.getWidth(),source.getHeight(),m,true);
    }
    static Bitmap scaled(Bitmap b,int edge){
        float ratio=Math.min(1f,(float)edge/Math.max(b.getWidth(),b.getHeight()));
        return Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*ratio)),Math.max(1,Math.round(b.getHeight()*ratio)),true);
    }
    static float[] detect(Bitmap src){
        Bitmap b=scaled(src,400);
        int w=b.getWidth(),h=b.getHeight();
        int[] g=new int[w*h];b.getPixels(g,0,w,0,0,w,h);
        if(src!=b)b.recycle();
        for(int i=0;i<g.length;i++)g[i]=gray(g[i]);
        return Edges.detect(g,w,h);
    }
    static int gray(int c){return (77*((c>>16)&255)+150*((c>>8)&255)+29*(c&255))>>8;}
    static int clamp(int v){return Math.min(255,Math.max(0,v));}
    static int dist(float[] p,int i,int j){return (int)Math.round(Math.hypot(p[i]-p[j],p[i+1]-p[j+1]));}
    static Bitmap render(Bitmap b,float[] corners,int mode){
        float[] p=corners.clone();
        for(int i=0;i<8;i++)p[i]*=i%2==0?b.getWidth():b.getHeight();
        int w=Math.max(1,Math.max(dist(p,0,2),dist(p,4,6)));
        int h=Math.max(1,Math.max(dist(p,2,4),dist(p,6,0)));
        float ratio=Math.min(1f,2400f/Math.max(w,h));
        w=Math.max(1,Math.round(w*ratio));h=Math.max(1,Math.round(h*ratio));
        Matrix warp=new Matrix();
        if(!warp.setPolyToPoly(p,0,new float[]{0,0,w,0,w,h,0,h},0,4))
            throw new IllegalArgumentException("请调整裁剪范围");
        Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(out);c.drawColor(Color.WHITE);c.drawBitmap(b,warp,SMOOTH);
        if(mode==0)return out;
        int[] line=new int[w];
        // Estimate local illumination on a reduced image to avoid an integral table per full-size pixel.
        int sw=(w+3)/4,sh=(h+3)/4,stride=sw+1;
        int[] sums=new int[stride*(sh+1)];
        if(mode==2||mode==1){
            Bitmap sm=Bitmap.createScaledBitmap(out,sw,sh,true);
            for(int y=0;y<sh;y++){
                sm.getPixels(line,0,sw,0,y,sw,1);
                int sum=0;
                for(int x=0;x<sw;x++){
                    sum+=gray(line[x]);sums[(y+1)*stride+x+1]=sum+sums[y*stride+x+1];
                }
            }
            if(sm!=out)sm.recycle();
        }
        int r=Math.max(5,Math.min(sw,sh)/(mode==2?40:16));
        for(int y=0;y<h;y++){
            out.getPixels(line,0,w,0,y,w,1);
            int y0=Math.max(0,y/4-r),y1=Math.min(sh,y/4+r+1);
            for(int x=0;x<w;x++){
                int v=line[x],lum=gray(v);
                if(mode==3){line[x]=Color.rgb(lum,lum,lum);continue;}
                int x0=Math.max(0,x/4-r),x1=Math.min(sw,x/4+r+1);
                int avg=(sums[y1*stride+x1]-sums[y0*stride+x1]-sums[y1*stride+x0]+sums[y0*stride+x0])/((x1-x0)*(y1-y0));
                if(mode==2){
                    int g=clamp((lum-(avg*88/100-3))*8+128);
                    line[x]=Color.rgb(g,g,g);
                }else{
                    int shift=(lum-128)/5+Math.max(0,225-Math.max(160,avg))*lum/255;
                    line[x]=Color.rgb(clamp(Color.red(v)+shift),clamp(Color.green(v)+shift),clamp(Color.blue(v)+shift));
                }
            }
            out.setPixels(line,0,w,0,y,w,1);
        }
        return out;
    }
    static void save(Bitmap bitmap,File f,int quality)throws IOException{
        try(FileOutputStream out=new FileOutputStream(f)){
            if(!bitmap.compress(Bitmap.CompressFormat.JPEG,quality,out))throw new IOException("无法保存图片");
        }
    }
    static Bitmap read(File f,int edge)throws IOException{
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(f.getPath(),o);
        o.inJustDecodeBounds=false;o.inSampleSize=1;
        while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>edge*1.5)o.inSampleSize*=2;
        Bitmap b=BitmapFactory.decodeFile(f.getPath(),o);
        if(b==null)throw new IOException("图片读取失败");
        return b;
    }
    static Bitmap sample(){
        Bitmap b=Bitmap.createBitmap(1400,1900,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);c.drawColor(0xff8495ad);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        c.rotate(-4,700,950);
        p.setColor(Color.WHITE);c.drawRect(130,125,1270,1775,p);
        p.setColor(0xff315eed);c.drawRect(226,237,299,251,p);
        p.setTextSize(36);c.drawText("SHIYE   /   FIELD NOTES",225,322,p);
        p.setColor(0xff17233b);p.setFakeBoldText(true);p.setTextSize(78);
        c.drawText("城市自然观察计划",220,490,p);
        p.setFakeBoldText(false);p.setTextSize(41);p.setColor(0xff516280);
        c.drawText("记录一棵树的四季变化",225,590,p);
        p.setColor(0xffdce3ec);c.drawRect(225,682,1170,685,p);
        p.setColor(0xff16213b);p.setTextSize(46);
        String[] lines={"集合地点：滨河公园南门","集合时间：周六上午 09:30","活动编号：TREE 2026", "", "请携带笔记本、铅笔和饮用水。","观察树叶的形状，画出叶脉的纹理。","下次再来时，看看它有什么变化。"};
        int y=805;
        for(String line:lines){c.drawText(line,225,y,p);y+=99;}
        p.setTextSize(35);p.setColor(0xff315eed);c.drawText("拾页扫描    示例文档",225,1650,p);
        return b;
    }
}
