package cn.shiye.scanner;

import java.nio.ByteBuffer;
import java.util.Arrays;

/** Low-resolution luma analysis, independent of camera rotations and screen size. */
final class PreviewTracker {
    private float[] current;
    private int seen;
    private long lastSeen;
    private int[] luma;
    private boolean clipped;
    static final long TIMEOUT_MS=470;

    float[] locate(ByteBuffer plane,int stride,int step,int left,int top,int width,int height){
        clipped=false;
        if(width<32||height<32||stride<1||step<1)return null;
        double scale=Math.min(1,288.0/Math.max(width,height));
        int w=Math.max(1,(int)Math.round(width*scale)),h=Math.max(1,(int)Math.round(height*scale));
        if(luma==null||luma.length!=w*h)luma=new int[w*h];
        int start=plane.position()+top*stride+left*step;
        if(start<0||start+(height-1)*stride+(width-1)*step>=plane.limit())return null;
        for(int y=0;y<h;y++){
            int row=start+(int)((y+.5)*height/h)*stride;
            for(int x=0;x<w;x++){
                int col=(int)((x+.5)*width/w)*step;
                luma[y*w+x]=plane.get(row+col)&255;
            }
        }
        float[] q=Edges.detect(luma,w,h);
        if(Arrays.equals(q,Edges.whole())||!Edges.valid(q))return null;
        for(int i=0;i<8;i+=2){
            // Check in the camera crop, before letterboxing and rotation.
            if(q[i]<.012f||q[i]>.988f||q[i+1]<.012f||q[i+1]>.988f)clipped=true;
            q[i]=left+q[i]*width;
            q[i+1]=top+q[i+1]*height;
        }
        return q;
    }
    boolean clipped(){return clipped;}

    // Sensor coordinates can start on any corner after rotation or mirroring.
    // Keep that order stable and smooth only small movements.
    float[] track(float[] q,long now,boolean touchingEdge){
        if(now-lastSeen>TIMEOUT_MS){current=null;seen=0;}
        if(q==null){seen=0;return current;}
        lastSeen=now;
        float delta=0;
        if(current!=null)for(int i=0;i<8;i++)delta=Math.max(delta,Math.abs(q[i]-current[i]));
        if(current==null||delta>.12f){
            current=q.clone();seen=1;
        }else{
            float mix=delta<.014f?.30f:.68f;
            for(int i=0;i<8;i++)current[i]+=(q[i]-current[i])*mix;
            seen=delta<.04f?seen+1:1;
        }
        if(touchingEdge)seen=0;
        return current;
    }
    boolean stable(){return seen>=3;}
}
