package cn.shiye.scanner;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class PaperTest {
    private static final int W=600,H=820;
    private static int[] page(){
        int[] data=new int[W*H];
        Arrays.fill(data,Paper.mono(226));
        return data;
    }
    private static void rect(int[] data,int x,int y,int w,int h,int value){
        for(int j=y;j<y+h;j++)Arrays.fill(data,j*W+x,j*W+x+w,value);
    }
    @Test public void clipRemovalPreservesNeighboringTextAndHandwriting(){
        int[] a=page();
        rect(a,0,37,23,40,0xffda6387);
        rect(a,20,43,54,3,0xff535353);
        rect(a,20,68,54,3,0xff535353);
        rect(a,71,43,3,26,0xff535353);
        rect(a,82,45,2,9,0xff181818);
        rect(a,92,510,1,59,0xff282828);
        int[] untreated=a.clone();
        Paper.apply(a,W,H,1,true,55);
        Paper.apply(untreated,W,H,1,false,55);
        assertEquals(-1,a[51*W+9]);
        assertEquals(-1,a[44*W+50]);
        assertNotEquals(-1,untreated[51*W+9]);
        assertEquals(untreated[47*W+82],a[47*W+82]);
        assertTrue(Paper.gray(a[530*W+92])<40);
    }
    @Test public void diagonalSeamSuppressesPreviousPageButNotHeader(){
        int[] p=page();
        for(int y=0;y<=150;y++)for(int x=0;x<130;x++){
            double dist=(x-108+y*.72);
            if(Math.abs(dist)<5)p[y*W+x]=Paper.mono(162);
        }
        rect(p,15,18,13,4,0xff151515);
        rect(p,86,58,2,9,0xff191919);
        Paper.apply(p,W,H,2,true,55);
        assertEquals(-1,p[19*W+18]);
        assertEquals(-1,p[75*W+54]);
        assertEquals(0,Paper.gray(p[59*W+86]));
    }
    @Test public void originalBypassesBothCleanupAndToneMapping(){
        int[] p=page();rect(p,0,35,30,55,0xffc32938);int[] old=p.clone();
        Paper.apply(p,W,H,0,true,100);assertArrayEquals(old,p);
    }
    @Test public void preserveAnOrdinaryLogoNearTheCorner(){
        int[] p=page();rect(p,6,37,89,29,0xffab1533);
        int[] q=p.clone();
        Paper.apply(p,W,H,1,true,55);Paper.apply(q,W,H,1,false,55);
        assertArrayEquals(p,q);
    }
    @Test public void faintStrokeHasAdjustableDensityInShadow(){
        int[] p=page();
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int shade=185+x*48/W;
            p[y*W+x]=Paper.mono(shade-(x==120||x==535?29:0));
        }
        int[] low=p.clone(),high=p.clone();
        Paper.apply(low,W,H,2,false,0);Paper.apply(high,W,H,2,false,100);
        for(int x:new int[]{120,535}){
            assertTrue(Paper.gray(high[400*W+x])<170);
            assertTrue(Paper.gray(high[400*W+x])<Paper.gray(low[400*W+x]));
            assertEquals(-1,high[400*W+x-1]);
        }
    }
    @Test public void recoverLowContrastSheetOverlappingAnotherSheet(){
        int[] image=new int[W*H];Arrays.fill(image,198);
        rect(image,48,64,502,713,225);
        for(int i=0;i<10;i++)rect(image,100,180+32*i,380,3,36);
        rect(image,0,0,W,24,16);
        rect(image,0,785,W,35,16);
        float[] q=Edges.detect(image,W,H);
        assertArrayEquals(new float[]{.08f,.078f,.917f,.078f,.917f,.947f,.08f,.947f},q,.02f);
    }
}
