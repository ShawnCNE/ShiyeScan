package cn.shiye.scanner;

import android.content.Context;
import android.graphics.*;
import android.view.*;

/** A fixed aperture. On gallery imports only the photo can move beneath it. */
final class CardFrame extends View {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF window=new RectF();
    private final Matrix transform=new Matrix();
    private final float dp;
    private final ScaleGestureDetector pinch;
    private final GestureDetector drag;
    private Bitmap photo;
    private float x,y,scale,min;
    CardBox box;

    CardFrame(Context c,Bitmap photo){
        super(c);this.photo=photo;
        dp=getResources().getDisplayMetrics().density;
        setContentDescription(photo==null?"证件取景框":"拖动或双指缩放照片，将证件对齐框内");
        pinch=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){
                zoom(d.getScaleFactor(),d.getFocusX(),d.getFocusY());return true;
            }
        });
        drag=new GestureDetector(c,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onDoubleTap(MotionEvent e){
                if(scale>min*1.05f)fit();else zoom(2,e.getX(),e.getY());
                return true;
            }
            @Override public boolean onScroll(MotionEvent e,MotionEvent f,float dx,float dy){
                if(!pinch.isInProgress()&&f.getPointerCount()==1){x-=dx;y-=dy;clamp();}
                return true;
            }
        });
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        if(w<=0||h<=0)return;
        box=new CardBox(w,h);
        window.set(box.left,box.top,box.left+box.width,box.top+box.height);
        fit();
    }
    void rotate(){
        photo=Images.rotate(photo,1);fit();
    }
    void fit(){
        if(photo==null||box==null)return;
        min=scale=box.minimumScale(photo.getWidth(),photo.getHeight());
        x=(getWidth()-photo.getWidth()*scale)/2;
        y=(getHeight()-photo.getHeight()*scale)/2;
        clamp();
    }
    private void zoom(float by,float px,float py){
        float next=Math.max(min,Math.min(min*8,scale*by));
        x=px-(px-x)*next/scale;y=py-(py-y)*next/scale;
        scale=next;clamp();
    }
    private void clamp(){
        x=Math.min(window.left,Math.max(window.right-photo.getWidth()*scale,x));
        y=Math.min(window.top,Math.max(window.bottom-photo.getHeight()*scale,y));
        transform.setScale(scale,scale);transform.postTranslate(x,y);
        invalidate();
    }
    Bitmap crop(){
        CardBox.Region r=box.gallery(x,y,scale,photo.getWidth(),photo.getHeight());
        return Bitmap.createBitmap(photo,r.left(),r.top(),r.width(),r.height());
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(photo==null||box==null)return false;
        pinch.onTouchEvent(event);drag.onTouchEvent(event);
        if(event.getActionMasked()==MotionEvent.ACTION_UP)performClick();
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    @Override protected void onDraw(Canvas c){
        if(box==null)return;
        if(photo!=null){
            pen.setColor(Color.WHITE);pen.setStyle(Paint.Style.FILL);
            c.drawBitmap(photo,transform,pen);
        }
        c.save();c.clipOutRect(window);c.drawColor(0x99061124);c.restore();
        pen.setStyle(Paint.Style.STROKE);pen.setColor(0xeaffffff);pen.setStrokeWidth(1.4f*dp);
        c.drawRect(window,pen);
        pen.setColor(0xff44ead3);pen.setStrokeWidth(3.5f*dp);pen.setStrokeCap(Paint.Cap.ROUND);
        float arm=Math.min(20*dp,box.height/5);
        for(int i=0;i<4;i++){
            float u=(i&1)==0?window.left:window.right,v=i<2?window.top:window.bottom;
            c.drawLine(u,v,u+((i&1)==0?arm:-arm),v,pen);
            c.drawLine(u,v,u,v+(i<2?arm:-arm),pen);
        }
    }
}
