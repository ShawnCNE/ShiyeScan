package cn.shiye.scanner;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;

/** A detected polygon is visually distinct from the passive aiming guide. */
final class LiveFrame extends View {
    final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path=new Path();
    final PreviewTracker tracker=new PreviewTracker();
    final float density;
    final TextView prompt;
    final boolean card;
    final String idle;
    private float[] quad;
    private final Runnable expire=()->update(null,false);

    LiveFrame(Context context,boolean card,TextView prompt,String idle){
        super(context);this.card=card;this.idle=idle;this.prompt=prompt;
        density=getResources().getDisplayMetrics().density;
        pen.setStrokeJoin(Paint.Join.ROUND);pen.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void update(float[] points,boolean clipped){
        if(points!=null){
            if(getWidth()==0||getHeight()==0)return;
            for(int i=0;i<8;i++){
                float v=points[i]/(i%2==0?getWidth():getHeight());
                if(!Float.isFinite(v)||v<-.05f||v>1.05f){points=null;break;}
                points[i]=Math.max(0,Math.min(1,v));
            }
        }
        quad=tracker.track(points,SystemClock.elapsedRealtime(),clipped);
        if(points!=null){
            removeCallbacks(expire);
            postDelayed(expire,PreviewTracker.TIMEOUT_MS+30);
        }
        String message=quad==null?idle:clipped?"纸边靠近画面边缘，请稍微移远":
            tracker.stable()?"已锁定纸边，点击拍照":"已检测到纸张，请保持平稳";
        if(!message.contentEquals(prompt.getText()))prompt.setText(message);
        invalidate();
    }
    void stop(){removeCallbacks(expire);}
    @Override protected void onDetachedFromWindow(){stop();super.onDetachedFromWindow();}
    @Override protected void onDraw(Canvas canvas){
        float w=getWidth(),h=getHeight();
        if(quad==null){
            float bw=Math.min(w*.85f,h*(card?1.22f:.64f)),bh=bw*(card?.631f:1.32f);
            canvas.translate(w/2,h/2);pen.setStyle(Paint.Style.STROKE);
            pen.setColor(0x8affffff);pen.setStrokeWidth(1.2f*density);
            pen.setPathEffect(new DashPathEffect(new float[]{5*density,5*density},0));
            canvas.drawRoundRect(-bw/2,-bh/2,bw/2,bh/2,6*density,6*density,pen);
            pen.setPathEffect(null);pen.setStrokeWidth(3*density);pen.setColor(Color.WHITE);
            for(int i=0;i<4;i++){
                canvas.save();canvas.scale(i%2==0?1:-1,i<2?1:-1);
                canvas.drawLine(-bw/2,-bh/2,-bw/2+density*23,-bh/2,pen);
                canvas.drawLine(-bw/2,-bh/2,-bw/2,-bh/2+density*23,pen);
                canvas.restore();
            }
            return;
        }
        int color=tracker.stable()?0xff33edbd:0xff53c6ff;
        path.reset();path.moveTo(quad[0]*w,quad[1]*h);
        for(int i=2;i<8;i+=2)path.lineTo(quad[i]*w,quad[i+1]*h);
        path.close();
        canvas.save();canvas.clipOutPath(path);canvas.drawColor(0x60121a30);canvas.restore();
        pen.setStyle(Paint.Style.FILL);pen.setColor((color&0xffffff)|0x16000000);canvas.drawPath(path,pen);
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(4*density);
        pen.setColor(0x69072439);canvas.drawPath(path,pen);
        pen.setStrokeWidth(2.5f*density);pen.setColor(color);canvas.drawPath(path,pen);
        pen.setStyle(Paint.Style.FILL);
        for(int i=0;i<8;i+=2){
            pen.setColor(color);canvas.drawCircle(quad[i]*w,quad[i+1]*h,5*density,pen);
            pen.setColor(Color.WHITE);canvas.drawCircle(quad[i]*w,quad[i+1]*h,2.8f*density,pen);
        }
    }
}
