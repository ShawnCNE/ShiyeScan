package cn.shiye.scanner;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.function.Consumer;
import static cn.shiye.scanner.Art.*;
import static cn.shiye.scanner.Ui.*;

/** Lets the user position the crease on the unfiltered, perspective-corrected page. */
final class FoldView extends View {
    final Bitmap page;
    final RectF bounds=new RectF();
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final Path triangle=new Path();
    final float dp;
    int corner,active=-1;
    float width,height;
    private FoldView(Ui a,Bitmap page,CornerCut cut){
        super(a);this.page=page;dp=getResources().getDisplayMetrics().density;
        corner=cut.corner();width=cut.width();height=cut.height();
        setContentDescription("拖动两个圆点设置翻页范围");
    }
    private float x(){return (corner&1)==0?bounds.left:bounds.right;}
    private float y(){return corner<2?bounds.top:bounds.bottom;}
    private float endX(){return x()+((corner&1)==0?1:-1)*width*bounds.width();}
    private float endY(){return y()+(corner<2?1:-1)*height*bounds.height();}
    @Override protected void onDraw(Canvas c){
        float scale=Math.min((getWidth()-dp*48)/page.getWidth(),(getHeight()-dp*48)/page.getHeight());
        if(scale<=0)return;
        float w=page.getWidth()*scale,h=page.getHeight()*scale;
        bounds.set((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);
        paint.setColor(WHITE);c.drawBitmap(page,null,bounds,paint);
        triangle.reset();triangle.moveTo(x(),y());triangle.lineTo(endX(),y());triangle.lineTo(x(),endY());triangle.close();
        paint.setColor(0x66ff715c);c.drawPath(triangle,paint);
        paint.setColor(0xfff45543);paint.setStrokeWidth(2*dp);c.drawLine(endX(),y(),x(),endY(),paint);
        for(int i=0;i<2;i++){
            float cx=i==0?endX():x(),cy=i==0?y():endY();
            paint.setColor(0xffdc422f);c.drawCircle(cx,cy,(active==i?15:11)*dp,paint);
            paint.setColor(WHITE);c.drawCircle(cx,cy,6*dp,paint);
        }
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        float u=e.getX(),v=e.getY();
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                double top=Math.hypot(u-endX(),v-y()),side=Math.hypot(u-x(),v-endY());
                if(Math.min(top,side)>44*dp)return false;
                active=top<side?0:1;break;
            case MotionEvent.ACTION_MOVE:
                if(active==0)width=Math.min(1,Math.max(.025f,(u-x())*((corner&1)==0?1:-1)/bounds.width()));
                if(active==1)height=Math.min(1,Math.max(.025f,(v-y())*(corner<2?1:-1)/bounds.height()));
                break;
            case MotionEvent.ACTION_UP:performClick();active=-1;break;
            case MotionEvent.ACTION_CANCEL:active=-1;break;
        }
        invalidate();return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}

    static void show(Ui a,Bitmap page,CornerCut initial,Consumer<CornerCut> apply){
        LinearLayout modal=a.layer(a.outer,a.col(),F,F,Gravity.CENTER);
        modal.setClickable(true);modal.setBackgroundColor(0xff121b30);
        Runnable previous=a.back;
        int access=a.panel.getImportantForAccessibility();
        a.panel.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        Runnable dismiss=()->{
            a.outer.removeView(modal);a.back=previous;
            a.panel.setImportantForAccessibility(access);
        };
        a.back=dismiss;
        LinearLayout bar=a.put(modal,a.row(),F,58);a.pad(bar,10,0);
        a.put(bar,a.button("取消",WHITE,Color.TRANSPARENT,16,dismiss),W,40);
        a.put(bar,a.label("手动去翻页",17,WHITE,true),0,F,1).setGravity(Gravity.CENTER);
        FoldView overlay=new FoldView(a,page,initial==null?new CornerCut(0,.20f,.22f):initial);
        a.put(bar,a.button("预览",WHITE,BLUE,18,()->{
            dismiss.run();apply.accept(new CornerCut(overlay.corner,overlay.width,overlay.height));
        }),70,38);
        a.put(modal,overlay,F,0,1);
        a.put(modal,a.label("拖动两个圆点贴合折痕，红色区域将被擦除",13,0xffffc3bb,false),F,42)
            .setGravity(Gravity.CENTER);
        LinearLayout row=a.put(modal,a.row(),F,52);a.pad(row,12,4);
        String[] labels={"左上","右上","左下","右下"};
        Runnable highlight=()->{
            for(int i=0;i<4;i++)row.getChildAt(i*2).setBackground(a.bg(overlay.corner==i?BLUE:0xff29354d,13));
            overlay.invalidate();
        };
        for(int i=0;i<4;i++){
            int index=i;
            if(i>0)a.space(row,8);
            a.put(row,a.button(labels[i],WHITE,0xff29354d,13,()->{
                overlay.corner=index;highlight.run();
            }),0,F,1);
        }
        highlight.run();
        a.put(modal,a.button("恢复自动识别",0xffa6c6ff,Color.TRANSPARENT,12,()->{
            dismiss.run();apply.accept(null);
        }),F,52);
    }
}
