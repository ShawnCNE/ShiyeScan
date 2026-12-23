package cn.shiye.scanner;
import android.content.Context;
import android.graphics.Matrix;
import android.view.*;
import android.widget.ImageView;

final class ZoomView extends ImageView {
    final Matrix m=new Matrix();
    final ScaleGestureDetector scale;
    final GestureDetector move;
    float level=1;
    ZoomView(Context ctx){
        super(ctx);setScaleType(ScaleType.MATRIX);
        scale=new ScaleGestureDetector(ctx,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){
                float target=Math.max(1,Math.min(7,level*d.getScaleFactor()));
                m.postScale(target/level,target/level,d.getFocusX(),d.getFocusY());level=target;update();return true;
            }
        });
        move=new GestureDetector(ctx,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onDoubleTap(MotionEvent e){
                if(level>1)fit();
                else{level=2.5f;m.postScale(level,level,e.getX(),e.getY());update();}
                return true;
            }
            @Override public boolean onScroll(MotionEvent a,MotionEvent b,float x,float y){
                if(!scale.isInProgress()){m.postTranslate(-x,-y);update();}return true;
            }
        });
    }
    void update(){
        if(getDrawable()==null)return;
        android.graphics.RectF r=new android.graphics.RectF(0,0,getDrawable().getIntrinsicWidth(),getDrawable().getIntrinsicHeight());
        m.mapRect(r);
        float x=r.width()<=getWidth()?getWidth()/2f-r.centerX():r.left>0?-r.left:Math.max(0,getWidth()-r.right);
        float y=r.height()<=getHeight()?getHeight()/2f-r.centerY():r.top>0?-r.top:Math.max(0,getHeight()-r.bottom);
        m.postTranslate(x,y);setImageMatrix(m);
    }
    void fit(){
        if(getDrawable()==null)return;
        level=1;float s=Math.min((float)getWidth()/getDrawable().getIntrinsicWidth(),(float)getHeight()/getDrawable().getIntrinsicHeight());
        m.setScale(s,s);update();
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){super.onSizeChanged(w,h,oldW,oldH);fit();}
    @Override public boolean onTouchEvent(MotionEvent e){
        scale.onTouchEvent(e);move.onTouchEvent(e);
        if(e.getActionMasked()==MotionEvent.ACTION_UP)performClick();return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
