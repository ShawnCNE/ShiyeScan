package cn.shiye.scanner;

import android.content.Context;
import android.graphics.*;
import android.view.*;

final class CropView extends View {
    Bitmap image,preview;
    float[] q;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final RectF area=new RectF();
    final float dp;
    int active=-1;
    CropView(Context c,Bitmap b,float[] corners){
        super(c);image=b;q=corners;dp=getResources().getDisplayMetrics().density;
        setContentDescription("拖动文档四角调整扫描范围");
    }
    float x(int i){return area.left+area.width()*q[i];}
    float y(int i){return area.top+area.height()*q[i+1];}
    void clearPreview(){if(preview!=null){preview.recycle();preview=null;}invalidate();}
    @Override protected void onDraw(Canvas c){
        Bitmap b=preview==null?image:preview;
        float s=Math.min((getWidth()-42*dp)/b.getWidth(),(getHeight()-42*dp)/b.getHeight());
        if(s<=0)return;
        float w=b.getWidth()*s,h=b.getHeight()*s;
        area.set((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);
        paint.setColor(Color.WHITE);paint.setStyle(Paint.Style.FILL);c.drawBitmap(b,null,area,paint);
        if(preview!=null)return;
        Path path=new Path();path.moveTo(x(0),y(0));for(int i=2;i<8;i+=2)path.lineTo(x(i),y(i));path.close();
        c.save();c.clipRect(area);c.clipOutPath(path);c.drawColor(0x880a1430);c.restore();
        paint.setStyle(Paint.Style.STROKE);paint.setColor(0xff44e3db);paint.setStrokeWidth(2*dp);c.drawPath(path,paint);
        paint.setStyle(Paint.Style.FILL);
        for(int i=0;i<8;i+=2){
            paint.setColor(Color.WHITE);c.drawCircle(x(i),y(i),dp*(active==i?14:10),paint);
            paint.setColor(Art.BLUE);c.drawCircle(x(i),y(i),dp*5,paint);
        }
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(preview!=null)return false;
        float x=e.getX(),y=e.getY();
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
            double best=dp*45;
            for(int i=0;i<8;i+=2){double d=Math.hypot(x(i)-x,y(i)-y);if(d<best){active=i;best=d;}}
            if(active==-1)return false;
        }else if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&active>=0){
            float[] updated=q.clone();
            updated[active]=Math.max(0,Math.min(1,(x-area.left)/area.width()));
            updated[active+1]=Math.max(0,Math.min(1,(y-area.top)/area.height()));
            if(Edges.valid(updated))q=updated;
        }else if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){
            active=-1;performClick();
        }
        invalidate();return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
