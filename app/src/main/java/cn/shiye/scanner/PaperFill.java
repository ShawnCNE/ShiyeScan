package cn.shiye.scanner;

import java.util.Arrays;

/** Reconstruct only masked background, in the same color space as the rendered page. */
final class PaperFill {
    private static final int EMPTY=Corners.ERASE;

    static void apply(int[] pixels,int width,int height){
        int first=0;
        while(first<pixels.length&&pixels[first]!=EMPTY)first++;
        if(first==pixels.length)return;
        int step=Math.max(6,Math.min(30,Math.min(width,height)/68));
        int cols=(width+step-1)/step,rows=(height+step-1)/step;
        int[] grid=new int[cols*rows],hist=new int[256];
        for(int y=0;y<rows;y++)for(int x=0;x<cols;x++){
            int l=x*step,t=y*step;
            grid[y*cols+x]=sample(pixels,width,l,t,Math.min(l+step,width),Math.min(t+step,height),hist);
        }
        extend(grid,cols,rows);
        // Bilinear sampling across cell centers avoids square patches. Do not
        // crossfade the removed content back in, even at a mask boundary.
        for(int y=first/width;y<height;y++){
            int v=Math.max(0,2*y+1-step),row=v/(step*2);
            int a=row*cols,b=Math.min(rows-1,row+1)*cols;
            float fy=v%(step*2)/(2f*step);
            for(int x=0,i=y*width;x<width;x++,i++){
                if(pixels[i]!=EMPTY)continue;
                int u=Math.max(0,2*x+1-step),l=u/(step*2),r=Math.min(cols-1,l+1);
                float fx=u%(step*2)/(2f*step);
                int c0=grid[a+l],c1=grid[a+r],c2=grid[b+l],c3=grid[b+r];
                int fill=0xff000000;
                for(int shift=0;shift<=16;shift+=8){
                    float top=(c0>>shift&255)*(1-fx)+(c1>>shift&255)*fx;
                    float bottom=(c2>>shift&255)*(1-fx)+(c3>>shift&255)*fx;
                    fill|=Math.round(top*(1-fy)+bottom*fy)<<shift;
                }
                pixels[i]=fill;
            }
        }
    }

    // Use the bright half of the paper distribution and reject colored ink,
    // dark print and sparse highlights. A blank ivory sheet stays ivory.
    private static int sample(int[] pixels,int w,int l,int t,int r,int b,int[] hist){
        Arrays.fill(hist,0);
        int count=0;
        for(int y=t;y<b;y++)for(int i=y*w+l;i<y*w+r;i++){
            int color=pixels[i];
            if(!paper(color))continue;
            hist[Paper.gray(color)]++;count++;
        }
        if(count==0||count*4<(r-l)*(b-t))return 0;
        int reference=255,rank=count/3;
        while(reference>0&&rank>=hist[reference])rank-=hist[reference--];
        int red=0,green=0,blue=0,n=0;
        for(int y=t;y<b;y++)for(int i=y*w+l;i<y*w+r;i++){
            int color=pixels[i];
            if(!paper(color)||Math.abs(Paper.gray(color)-reference)>9)continue;
            red+=color>>16&255;green+=color>>8&255;blue+=color&255;n++;
        }
        if(n*3<count)return 0;
        return average(red,green,blue,n);
    }
    private static boolean paper(int color){
        if(color==EMPTY||Paper.gray(color)<178)return false;
        int r=color>>16&255,g=color>>8&255,b=color&255;
        return Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<=75;
    }
    private static int average(int r,int g,int b,int n){
        return 0xff000000|((r+n/2)/n)<<16|((g+n/2)/n)<<8|(b+n/2)/n;
    }

    // Propagate one ring at a time. Reading the preceding ring in all
    // directions prevents a single row of text from streaking across a fold.
    private static void extend(int[] grid,int cols,int rows){
        int[] next=grid.clone();
        while(true){
            int changed=0;
            for(int i=0;i<grid.length;i++){
                if(grid[i]!=0)continue;
                int x=i%cols,y=i/cols,r=0,g=0,b=0,n=0;
                for(int v=Math.max(0,y-1);v<=Math.min(rows-1,y+1);v++)
                    for(int u=Math.max(0,x-1);u<=Math.min(cols-1,x+1);u++){
                        int c=grid[v*cols+u];
                        if(c==0)continue;
                        r+=c>>16&255;g+=c>>8&255;b+=c&255;n++;
                    }
                if(n>0){next[i]=average(r,g,b,n);changed++;}
            }
            if(changed==0)break;
            System.arraycopy(next,0,grid,0,grid.length);
        }
        // A wholly dark frame has no reliable paper samples.
        if(grid[0]==0)Arrays.fill(grid,0xffffffff);
    }
}
