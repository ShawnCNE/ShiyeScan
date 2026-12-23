package cn.shiye.scanner;

import android.graphics.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import androidx.camera.core.ImageProxy;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.*;

import static cn.shiye.scanner.Art.*;
import static cn.shiye.scanner.Ui.*;

/** Each side is reviewed before it becomes a page. Only the cropped bitmap is persisted. */
final class CardFlow {
    private final MainActivity a;
    private final List<Uri> photos;
    private int index;

    CardFlow(MainActivity a,List<Uri> photos){this.a=a;this.photos=photos;}
    private void exit(){
        if(a.doc.pages.isEmpty())a.home(a.tab);else a.detail();
    }
    private String side(){return a.doc.pages.size()%2==0?"证件正面":"证件反面";}
    void load(){
        a.task("正在载入证件",()->Images.load(a.getContentResolver(),photos.get(index)),
            bitmap->align(new CardFrame(a,bitmap)));
    }
    private void align(CardFrame frame){
        a.start("cardFrame",0xff10182a,this::exit);
        String count=photos.size()>1?"  "+(index+1)+" / "+photos.size():"";
        LinearLayout top=a.bar(side()+count,true);
        a.put(top,a.button("旋转",WHITE,0xff31415b,18,frame::rotate),74,36);
        if(frame.getParent() instanceof ViewGroup parent)parent.removeView(frame);
        a.put(a.panel,frame,F,0,1);
        message("拖动或双指缩放照片，让证件贴合取景框");
        controls("复位",frame::fit,"预览框内",()->{
            if(frame.box!=null)a.task("正在截取框内",frame::crop,bitmap->review(bitmap,frame));
        });
    }
    void review(Bitmap cropped,CardFrame original){
        Runnable retry=original==null?a::camera:()->align(original);
        a.start("cardPreview",0xff10182a,retry);
        LinearLayout bar=a.bar(side()+"预览",true);
        a.put(bar,a.button("取消",WHITE,0xff31415b,18,this::exit),72,36);
        FrameLayout area=a.put(a.panel,new FrameLayout(a),F,0,1);
        a.pad(area,16,10);
        ZoomView preview=a.layer(area,new ZoomView(a),F,F,Gravity.CENTER);
        preview.setContentDescription("证件裁剪结果，可双击放大核对");
        preview.setImageBitmap(cropped);
        message("仅保存框内内容，双击可放大核对");
        controls(original==null?"重拍":"重新取景",retry,"确认保存",()->{
            Library.Doc next=a.doc.copy();
            a.task("正在保存证件",()->{
                a.store.addCard(next,cropped);
                a.store.save(next);
                return next;
            },saved->{
                a.doc=saved;a.page=saved.pages.size()-1;a.detail();
                if(++index<photos.size())load();
            });
        });
    }
    private void message(String text){
        TextView hint=a.put(a.panel,a.label(text,14,0xffd4dff0,false),F,46);
        hint.setGravity(Gravity.CENTER);
    }
    private void controls(String left,Runnable reset,String right,Runnable confirm){
        LinearLayout foot=a.put(a.panel,a.row(),F,90);a.pad(foot,18,16);
        a.put(foot,a.button(left,WHITE,0xff30415d,16,reset),0,52,1);
        a.space(foot,12);a.put(foot,a.primary(right,confirm),0,52,2);
    }

    // The JPEG remains in memory until its crop has been decoded. Rotation
    // follows ImageInfo, as the underlying JPEG can have EXIF orientation.
    static Bitmap cropCapture(ImageProxy image,CardBox frame)throws IOException{
        Rect viewport=image.getCropRect();
        int rotation=image.getImageInfo().getRotationDegrees();
        CardBox.Region crop=frame.capture(viewport.left,viewport.top,viewport.width(),viewport.height(),rotation);
        Bitmap cut;
        if(image.getFormat()==ImageFormat.JPEG){
            ByteBuffer buffer=image.getPlanes()[0].getBuffer().duplicate();
            buffer.rewind();
            byte[] bytes=new byte[buffer.remaining()];buffer.get(bytes);
            BitmapRegionDecoder decoder=BitmapRegionDecoder.newInstance(bytes,0,bytes.length,false);
            if(decoder==null)throw new IOException("无法读取照片，请重拍");
            try{
                BitmapFactory.Options options=new BitmapFactory.Options();
                options.inSampleSize=1;
                while(Math.max(crop.width(),crop.height())/options.inSampleSize>3200)options.inSampleSize*=2;
                Rect region=new Rect(crop.left(),crop.top(),crop.left()+crop.width(),crop.top()+crop.height());
                cut=decoder.decodeRegion(region,options);
            }finally{decoder.recycle();}
        }else{
            Bitmap raw=image.toBitmap();
            cut=Bitmap.createBitmap(raw,crop.left(),crop.top(),crop.width(),crop.height());
            if(raw!=cut)raw.recycle();
        }
        if(cut==null)throw new IOException("无法截取证件，请重拍");
        Bitmap upright=Images.rotate(cut,rotation/90);
        if(cut!=upright)cut.recycle();
        Bitmap result=Images.scaled(upright,2304);
        if(upright!=result)upright.recycle();
        return result;
    }
}
