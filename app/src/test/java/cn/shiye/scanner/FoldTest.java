package cn.shiye.scanner;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class FoldTest {
    private static final int W=600,H=820;
    private static int[] turnedPage(int white){
        int[] image=new int[W*H];
        Arrays.fill(image,Paper.mono(white));
        // Only the middle 60 percent of this crease is visible.
        for(int y=47;y<=199;y++)for(int x=0;x<180;x++){
            double d=x+y*.62-155;
            if(Math.abs(d)<5)image[y*W+x]=Paper.mono(white*3/4);
        }
        for(int y=35;y<78;y++)image[y*W+35+y/3]=Paper.mono(35);
        for(int y=110;y<117;y++)Arrays.fill(image,y*W+98,y*W+174,Paper.mono(47));
        return image;
    }
    @Test public void partialSeamAtDifferentExposures(){
        for(int white:new int[]{151,228})for(int mode:new int[]{1,2}){
            int[] p=turnedPage(white);
            Corners.Report report=new Corners.Report();
            Paper.apply(p,W,H,mode,true,55,null,report);
            assertNotNull(report.fold);
            assertEquals(0,report.fold.corner());
            assertEquals(-1,p[50*W+51]);
            assertEquals(-1,p[120*W+81]);
            assertTrue(Paper.gray(p[111*W+98])<100);
        }
    }
    @Test public void thinLineAndHeadingDoNotTriggerFold(){
        int[] p=turnedPage(224);
        Arrays.fill(p,Paper.mono(224));
        for(int y=0;y<200;y++)p[y*W+200-y]=Paper.mono(136);
        for(int y=41;y<54;y++)Arrays.fill(p,y*W+22,y*W+144,Paper.mono(42));
        int[] untouched=p.clone();
        Corners.clean(p,W,H);
        assertArrayEquals(untouched,p);
    }
    @Test public void manualCutLightensSoftShadowButProtectsAdjacentPrint(){
        int[] p=new int[W*H];
        Arrays.fill(p,Paper.mono(222));
        for(int y=0;y<180;y++)for(int x=0;x<180;x++)
            if(x+y<163)p[y*W+x]=Paper.mono(182);
        p[84*W+76]=Paper.mono(54);
        Corners.clean(p,W,H,new CornerCut(0,150f/W,150f/H),new Corners.Report());
        assertEquals(Corners.ERASE,p[74*W+84]);
        assertEquals(Paper.mono(54),p[84*W+76]);
        assertEquals(Paper.mono(182),p[85*W+76]);
        assertEquals(Paper.mono(222),p[111*W+111]);
    }
    @Test public void manualCutReplacesAutomaticSelectionAndRotates(){
        int[] p=turnedPage(226);
        CornerCut small=new CornerCut(0,.1f,.08f);
        p[W+1]=Paper.mono(12);
        int[] disabled=p.clone();
        Paper.apply(disabled,W,H,1,false,55,small,new Corners.Report());
        Paper.apply(p,W,H,1,true,55,small,new Corners.Report());
        assertEquals(-1,p[W+1]);
        assertNotEquals(-1,disabled[W+1]);
        assertNotEquals(-1,p[50*W+51]);
        CornerCut cut=small;
        for(int n:new int[]{0,1,3,2}){
            assertEquals(n,cut.corner());
            int[] pixels=new int[100*150];cut.erase(pixels,100,150);
            assertEquals(Corners.ERASE,pixels[(n>=2?14900:0)+((n&1)==0?0:99)]);
            assertEquals(0,pixels[7500+50]);cut=cut.rotate();
        }
        assertEquals(small,cut);
    }
}
