package cn.shiye.scanner;

import org.junit.Test;
import static org.junit.Assert.*;

public class CardBoxTest {
    @Test public void centeredAndSameAspectInDifferentWindows(){
        for(int[] dims:new int[][]{{720,1014},{1080,2120},{960,450},{1440,1650}}){
            CardBox box=new CardBox(dims[0],dims[1]);
            assertEquals(dims[0],box.left*2+box.width,.001);
            assertEquals(dims[1],box.top*2+box.height,.001);
            assertEquals(85.6/53.98,box.width/box.height,.0001);
            assertTrue(box.left>0&&box.top>0);
        }
    }
    @Test public void cameraViewportAndSensorRotationAgree(){
        CardBox box=new CardBox(720,1014);
        for(int rot:new int[]{0,90,180,270}){
            boolean sideways=rot%180!=0;
            int w=sideways?1280:908,h=sideways?908:1280;
            CardBox.Region r=box.capture(25,19,w,h,rot);
            assertEquals(w+50,2*r.left()+r.width());
            assertEquals(h+38,2*r.top()+r.height());
            float scale=Math.max(720f/(sideways?h:w),1014f/(sideways?w:h));
            float visibleWidth=(sideways?r.height():r.width())*scale;
            float visibleHeight=(sideways?r.width():r.height())*scale;
            assertTrue(visibleWidth<=box.width+.001f&&box.width-visibleWidth<2*scale);
            assertTrue(visibleHeight<=box.height+.001f&&box.height-visibleHeight<2*scale);
        }
    }
    @Test public void letterboxCropCannotLeakOuterPixels(){
        CardBox box=new CardBox(720,1014);
        CardBox.Region r=box.capture(0,0,960,1280,0);
        assertEquals(808,r.width());
        assertEquals(76,r.left());
        assertEquals(510,r.height(),2);
        assertEquals(r,box.capture(0,0,960,1280,180));
    }
    @Test public void albumUsesTheDisplayedPanAndZoom(){
        CardBox box=new CardBox(810,1234);
        float scale=box.minimumScale(500,1200);
        CardBox.Region centered=box.gallery((810-500*scale)/2,(1234-1200*scale)/2,scale,500,1200);
        assertEquals(0,centered.left());assertEquals(500,centered.width());
        assertEquals(1200,centered.top()*2+centered.height());
        CardBox.Region moved=box.gallery(box.left-52*scale*2,box.top-69*scale*2,scale*2,500,1200);
        assertEquals(52,moved.left());assertEquals(69,moved.top());
        assertEquals(250,moved.width());assertTrue(moved.height()<=250/CardBox.ASPECT);
    }
}
