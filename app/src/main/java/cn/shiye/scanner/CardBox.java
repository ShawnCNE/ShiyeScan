package cn.shiye.scanner;

/** One centered ID-1 frame for the camera and for gallery photos. */
final class CardBox {
    static final float ASPECT=85.60f/53.98f;
    record Region(int left,int top,int width,int height){}
    final float left,top,width,height;
    final int viewWidth,viewHeight;

    CardBox(int w,int h){
        viewWidth=w;viewHeight=h;
        width=Math.min(w*.89f,h*.84f*ASPECT);
        height=width/ASPECT;
        left=(w-width)/2;top=(h-height)/2;
    }

    // Both use cases share the same CameraX viewport. Its crop rect is in
    // unrotated sensor buffer coordinates. Account for any remaining
    // center-crop from FILL_CENTER, including rounding in the viewport.
    Region capture(int l,int t,int w,int h,int degrees){
        boolean swap=degrees%180!=0;
        float scale=Math.max(viewWidth/(float)(swap?h:w),viewHeight/(float)(swap?w:h));
        float rw=(swap?height:width)/scale,rh=(swap?width:height)/scale;
        return inside((w-rw)/2,(h-rh)/2,rw,rh,w,h,l,t);
    }

    float minimumScale(int w,int h){
        return Math.max(width/w,height/h);
    }
    Region gallery(float x,float y,float scale,int w,int h){
        return inside((left-x)/scale,(top-y)/scale,width/scale,height/scale,w,h,0,0);
    }
    private static Region inside(float x,float y,float w,float h,int maxW,int maxH,int l,int t){
        // Round inward, never admitting pixels from the dimmed area.
        int x0=Math.max(0,(int)Math.ceil(x-.0001)),y0=Math.max(0,(int)Math.ceil(y-.0001));
        int x1=Math.min(maxW,(int)Math.floor(x+w+.0001)),y1=Math.min(maxH,(int)Math.floor(y+h+.0001));
        if(x1<=x0||y1<=y0)throw new IllegalArgumentException("请重新对齐证件");
        return new Region(l+x0,t+y0,x1-x0,y1-y0);
    }
}
