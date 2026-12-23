package cn.shiye.scanner;

import java.util.Arrays;

/** Estimate the paper separately from the ink. All operations run on-device. */
final class Paper {
    static final int DEFAULT_INK=55;
    static int gray(int c){return (77*(c>>16&255)+150*(c>>8&255)+29*(c&255))>>8;}
    static int clamp(int v){return Math.max(0,Math.min(255,v));}
    static int mono(int v){return 0xff000000|v*0x10101;}

    // High quantiles avoid treating fine text as illumination. Interpolate
    // between cell centers to avoid seams on soft shadows.
    private static int[] illumination(byte[] y,int w,int h,int cell,int cols,int rows,int[] gain){
        int[] hist=new int[256],levels=new int[cols*rows];
        for(int row=0;row<rows;row++)for(int col=0;col<cols;col++){
            int l=col*cell,r=Math.min(l+cell,w),t=row*cell,b=Math.min(t+cell,h);
            Arrays.fill(hist,0);
            for(int j=t;j<b;j++)for(int i=j*w+l;i<j*w+r;i++)hist[y[i]&255]++;
            int rank=(r-l)*(b-t)*4/5,v=0;
            while(v<255&&rank>=hist[v])rank-=hist[v++];
            int idx=row*cols+col;
            levels[idx]=Math.max(137,v);
            // Raise contrast locally for faded print, with a cap so blank
            // areas and JPEG noise cannot become full-black pixels.
            int dark=0,tail=(r-l)*(b-t)/32;
            while(dark<255&&tail>=hist[dark])tail-=hist[dark++];
            gain[idx]=Math.max(0,Math.min(55,112-(v-dark)));
        }
        return levels;
    }
    static void apply(int[] rgb,int w,int h,int mode,boolean clean,int ink){
        apply(rgb,w,h,mode,clean,ink,null,new Corners.Report());
    }
    static void apply(int[] rgb,int w,int h,int mode,boolean clean,int ink,CornerCut manual,Corners.Report report){
        if(mode==0)return;
        if(mode==3){
            for(int i=0;i<rgb.length;i++)rgb[i]=mono(gray(rgb[i]));
            return;
        }
        int cell=Math.max(12,Math.min(40,Math.min(w,h)/44));
        int cols=(w+cell-1)/cell,rows=(h+cell-1)/cell;
        byte[] lum=new byte[rgb.length];
        for(int i=0;i<rgb.length;i++)lum[i]=(byte)gray(rgb[i]);
        int[] gain=new int[cols*rows];
        int[] grid=illumination(lum,w,h,cell,cols,rows,gain);
        // Compute exposure before marking artifacts. The mask survives tone
        // mapping so its fill can match the final paper, including its tint.
        if(clean){
            if(Math.min(w,h)>=180)Corners.clean(rgb,w,h,manual,report);
            else if(manual!=null)manual.erase(rgb,w,h);
        }
        int[] x0=new int[w],x1=new int[w],wx=new int[w];
        for(int x=0;x<w;x++){
            int u=Math.max(0,x-cell/2);
            x0[x]=u/cell;x1[x]=Math.min(cols-1,x0[x]+1);wx[x]=u%cell;
        }
        // A continuous tone curve retains subpixel strokes that a binary
        // threshold would drop from small characters.
        int strength=Math.max(0,Math.min(100,ink));
        int floor=mode==2?18-strength/7:7;
        int contrast=mode==2?174+strength*2:224;
        for(int y=0;y<h;y++){
            int v=Math.max(0,y-cell/2);
            int a=(v/cell)*cols,b=Math.min(a+cols,(rows-1)*cols),sy=v%cell;
            int prev=y==0?0:-w,next=y==h-1?0:w;
            for(int x=0,i=y*w;x<w;x++,i++){
                if(rgb[i]==Corners.ERASE)continue;
                int sa=grid[a+x0[x]]*(cell-wx[x])+grid[a+x1[x]]*wx[x];
                int sb=grid[b+x0[x]]*(cell-wx[x])+grid[b+x1[x]]*wx[x];
                int white=(sa*(cell-sy)+sb*sy+cell*cell/2)/(cell*cell);
                int center=lum[i]&255;
                int neighbors=(lum[i+prev]&255)+(lum[i+next]&255)
                    +(lum[x==0?i:i-1]&255)+(lum[x==w-1?i:i+1]&255);
                int detail=(neighbors-4*center)/4;
                int depth=white-center;
                int darkness=depth+Math.max(-Math.max(0,depth/2),detail*5/4)-floor;
                if(mode==2&&darkness>0){
                    int ga=gain[a+x0[x]]*(cell-wx[x])+gain[a+x1[x]]*wx[x];
                    int gb=gain[b+x0[x]]*(cell-wx[x])+gain[b+x1[x]]*wx[x];
                    int boost=(ga*(cell-sy)+gb*sy)/(cell*cell);
                    darkness+=Math.min(darkness,Math.max(0,detail*3+depth/2))*boost/100;
                }
                int g=255-clamp((darkness*contrast)/128);
                if(mode==2){rgb[i]=mono(g);continue;}
                int c=rgb[i],r=c>>16&255,green=c>>8&255,blue=c&255;
                int chroma=Math.max(r,Math.max(green,blue))-Math.min(r,Math.min(green,blue));
                int mix=Math.max(0,Math.min(100,(chroma-10)*3));
                // Preserve colored annotations and stamps.
                int offset=(g-center)*(100-mix)/100+((255-white)*center/255)*mix/100;
                rgb[i]=0xff000000|clamp(r+offset)<<16|clamp(green+offset)<<8|clamp(blue+offset);
            }
        }
        if(clean){
            if(Math.min(w,h)>=180)Corners.trimStrips(rgb,w,h);
            PaperFill.apply(rgb,w,h);
        }
    }
}
