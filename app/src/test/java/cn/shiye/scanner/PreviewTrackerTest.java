package cn.shiye.scanner;

import java.nio.ByteBuffer;
import org.junit.Test;
import static org.junit.Assert.*;

public class PreviewTrackerTest {
    @Test public void paddedYPlaneRespectsCropAndBufferPosition(){
        int stride=384;
        ByteBuffer plane=ByteBuffer.allocate(stride*235);
        plane.position(9);
        for(int y=38;y<=195;y++)for(int x=38;x<=143;x++)
            plane.put(9+y*stride+x*2,(byte)228);
        PreviewTracker tracker=new PreviewTracker();
        assertArrayEquals(new float[]{38,38,143,38,143,195,38,195},
            tracker.locate(plane,stride,2,12,16,163,202),2f);
        assertEquals(9,plane.position());
        assertNull(tracker.locate(plane,stride,2,12,16,163,230));
        assertNull(tracker.locate(ByteBuffer.allocate(20000),100,1,0,0,100,200));
    }
    @Test public void partialPageCannotLockEvenInLetterboxedPreview(){
        ByteBuffer frame=ByteBuffer.allocate(240*320);
        for(int y=20;y<=290;y++)for(int x=62;x<220;x++)
            frame.put(y*240+x,(byte)218);
        PreviewTracker detector=new PreviewTracker(),tracker=new PreviewTracker();
        float[] q=detector.locate(frame,240,1,20,0,200,320);
        assertNotNull(q);
        assertTrue(detector.clipped());
        for(int i=0;i<5;i++)tracker.track(q,120*i,detector.clipped());
        assertFalse(tracker.stable());
    }
    @Test public void locksAfterThreeFramesAndReleasesOnMotionOrTimeout(){
        PreviewTracker tracker=new PreviewTracker();
        float[] page={.1f,.1f,.8f,.1f,.8f,.9f,.1f,.9f};
        tracker.track(page,100,false);tracker.track(page,220,false);
        assertFalse(tracker.stable());
        tracker.track(page,340,false);assertTrue(tracker.stable());
        float[] moved={.3f,.1f,.95f,.1f,.95f,.9f,.3f,.9f};
        assertArrayEquals(moved,tracker.track(moved,460,false),0f);
        assertFalse(tracker.stable());
        assertNotNull(tracker.track(null,590,false));
        assertNull(tracker.track(null,461+PreviewTracker.TIMEOUT_MS,false));
    }
}
