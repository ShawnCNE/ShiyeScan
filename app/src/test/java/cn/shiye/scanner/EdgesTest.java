package cn.shiye.scanner;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
public class EdgesTest {
    @Test public void uniformImage(){assertArrayEquals(Edges.whole(),Edges.detect(new int[6000],60,100),0f);}
    @Test public void paperOnDesk(){
        int[] g=new int[120*180];Arrays.fill(g,75);
        for(int y=20;y<=160;y++)for(int x=20;x<=100;x++)if(y%20!=0||x<25||x>90)g[y*120+x]=230;
        assertArrayEquals(new float[]{.168f,.112f,.84f,.112f,.84f,.894f,.168f,.894f},Edges.detect(g,120,180),.01f);
    }
    @Test public void rotation(){
        float[] q={.2f,.11f,.83f,.21f,.92f,.87f,.04f,.96f};
        assertArrayEquals(q,Edges.rotate(Edges.rotate(Edges.rotate(Edges.rotate(q)))),.0001f);
    }
    @Test public void rejectCrossedEdges(){assertFalse(Edges.valid(new float[]{0,0,1,1,1,0,0,1}));}
    @Test public void preservePageContainingBanner(){
        int[] g=new int[180*390];Arrays.fill(g,248);
        for(int y=50;y<123;y++)for(int x=9;x<171;x++)g[y*180+x]=96;
        assertArrayEquals(Edges.whole(),Edges.detect(g,180,390),0f);
    }
    @Test public void perspectivePaper(){
        int[] g=new int[300*300];Arrays.fill(g,60);
        for(int y=40;y<=260;y++)for(int x=25+(y-40)/5;x<=275-(y-40)/5;x++)g[y*300+x]=240;
        assertArrayEquals(new float[]{.084f,.134f,.92f,.134f,.773f,.87f,.231f,.87f},Edges.detect(g,300,300),.02f);
    }
}
