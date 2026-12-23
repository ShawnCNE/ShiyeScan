package cn.shiye.scanner;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class PaperFillTest {
    private static final int W=600,H=800;
    @Test public void manualCutUsesRenderedPaperColor(){
        for(int color:new int[]{0xffe4cfab,0xffcad8ed,0xffe6d4d9}){
            int[] p=new int[W*H];Arrays.fill(p,color);
            for(int y=0;y<70;y++)Arrays.fill(p,y*W,y*W+30,0xff7f2727);
            Paper.apply(p,W,H,1,true,55,new CornerCut(0,.32f,.27f),new Corners.Report());
            int reference=p[222*W+300];
            assertNotEquals(-1,reference);
            assertEquals(reference,p[51*W+16]);
            assertEquals(reference,p[0]);
            assertEquals(reference,p[179]);
        }
    }
    @Test public void inkAndStampsCannotTintTheFill(){
        int[] p=new int[W*H];Arrays.fill(p,0xfffff0d7);
        for(int y=0;y<120;y++)Arrays.fill(p,y*W,y*W+150,Corners.ERASE);
        for(int y=12;y<145;y+=8)Arrays.fill(p,y*W+150,y*W+330,0xff333333);
        for(int y=121;y<142;y++)Arrays.fill(p,y*W+20,y*W+140,0xffed4227);
        PaperFill.apply(p,W,H);
        assertEquals(0xfffff0d7,p[118*W+80]);
        assertEquals(0xfffff0d7,p[70*W+149]);
        assertEquals(0xff333333,p[12*W+159]);assertEquals(0xffed4227,p[122*W+27]);
    }
    @Test public void followsTheChangeOfTintAlongTheBoundary(){
        int[] p=new int[W*H];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++)
            p[y*W+x]=x+y<270?Corners.ERASE:0xffffed00|Math.min(250,190+y/5);
        int[] original=p.clone();
        PaperFill.apply(p,W,H);
        for(int y=9;y<256;y++){
            int i=y*W+269-y;
            assertTrue(Math.abs((p[i]&255)-(p[i+1]&255))<=3);
            assertEquals(original[i+1],p[i+1]);
        }
        assertTrue((p[248*W+5]&255)-(p[5*W+248]&255)>35);
    }
    @Test public void clipUsesLocalColorAndBlackAndWhiteIsNeutral(){
        for(int mode:new int[]{1,2}){
            int[] p=new int[W*H];Arrays.fill(p,0xffecd9af);
            for(int y=37;y<77;y++)for(int x=0;x<74;x++)
                if(x<23||x>=71||y>=43&&y<46||y>=68&&y<71)
                    p[y*W+x]=x<23?0xffda6387:0xff535353;
            Corners.Report report=new Corners.Report();
            Paper.apply(p,W,H,mode,true,55,null,report);
            assertTrue(report.clip);
            assertEquals(p[300*W+150],p[51*W+9]);
            if(mode==2)assertEquals(-1,p[51*W+9]);
        }
    }
    @Test public void darkFramesAndSmallMasksAreOpaque(){
        int[] p=new int[55];Arrays.fill(p,Corners.ERASE);p[2]=0xff101b25;
        PaperFill.apply(p,5,11);assertEquals(-1,p[35]);assertEquals(0xff101b25,p[2]);
    }
}
