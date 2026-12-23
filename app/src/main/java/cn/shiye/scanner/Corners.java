package cn.shiye.scanner;

/** Conservative margin cleanup. Coordinates are relative to the nearest corner. */
final class Corners {
    static final int ERASE=0x00ffffff;
    private final int[] rgb;
    private final int origin,dx,dy,shortSide;
    private final double scale;
    private final int[] light;
    private static final int N=240;
    private Corners(int[] rgb,int w,int h,int corner){
        this.rgb=rgb;
        boolean right=(corner&1)!=0,bottom=(corner&2)!=0;
        origin=(right?w-1:0)+(bottom?(h-1)*w:0);
        dx=right?-1:1;dy=bottom?-w:w;
        shortSide=Math.min(w,h);scale=shortSide/600.;
        light=new int[N*N];
        for(int y=0;y<N;y++)for(int x=0;x<N;x++)light[y*N+x]=Paper.gray(rgb[index(x,y)]);
    }
    private int index(int x,int y){
        return origin+(int)(x*scale)*dx+(int)(y*scale)*dy;
    }
    static void clean(int[] rgb,int w,int h){
        for(int i=0;i<4;i++){
            Corners c=new Corners(rgb,w,h,i);
            if(!c.fold()){c.clip(false);c.clip(true);}
        }
    }

    // Look for a continuous diagonal trough between two illuminated sheets.
    // Test both sides of the seam so text baselines do not count as folds.
    private boolean fold(){
        int best=0,bx=0,by=0;
        for(int a=38;a<=208;a+=2)for(int b=Math.max(38,a/3);b<=Math.min(218,a*3);b+=2){
            int sum=0,valid=0;
            for(int i=4;i<=44;i++){
                int x=(a*i+24)/48,y=(b*(48-i)+24)/48;
                int pos=y*N+x;
                int center=light[pos];
                if(center<80||center>225)continue;
                int outside=light[Math.max(0,y-9)*N+Math.max(0,x-9)];
                int inside=light[pos+12*N+12];
                int depth=Math.min(inside-center,outside-center);
                if(depth<10||inside<155||outside<145)continue;
                valid++;sum+=Math.min(60,depth);
            }
            if(valid>=30&&sum>best){best=sum;bx=a;by=b;}
        }
        if(best<730)return false;
        double length=Math.hypot(bx,by);
        int width=(int)((bx+60)*scale),height=(int)((by+60)*scale);
        for(int y=0;y<height;y++)for(int x=0;x<width;x++){
            double d=(x*by+y*bx-bx*by*scale)/length;
            if(d>26*scale)break;
            int i=origin+x*dx+y*dy;
            // Only feather into light paper on the inside of the fold.
            if(d<=3*scale||!nearInk(x,y))rgb[i]=ERASE;
        }
        return true;
    }

    private boolean nearInk(int x,int y){
        // Dark stroke cores are surrounded by antialiased edge pixels.
        // Keep a small halo, including the light edges of thin letters.
        if(x<2||y<2)return false;
        for(int v=y-2;v<=y+2;v++)for(int u=x-2;u<=x+2;u++)
            if(Paper.gray(rgb[origin+u*dx+v*dy])<127)return true;
        return false;
    }

    // Clips have a compact jaw on the edge and two narrow wire runs
    // separated by a paper-colored opening. Inspect the two edge directions.
    private void clip(boolean transposed){
        final int w=132,h=186;
        byte[] mask=new byte[w*h];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int u=transposed?y:x,v=transposed?x:y;
            int c=rgb[index(u,v)],r=c>>16&255,g=c>>8&255,b=c&255;
            int sat=Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b));
            if(sat>37||light[v*N+u]<155)mask[y*w+x]=1;
        }
        int[] queue=new int[mask.length];
        int previous=0;
        for(int y=1;y<h-1;y++)for(int x=0;x<=9;x++){
            int start=y*w+x;
            if(mask[start]!=1)continue;
            for(int j=0;j<previous;j++)mask[queue[j]]=0;
            int end=1,l=x,r=x,t=y,b=y;
            queue[0]=start;mask[start]=2;
            for(int j=0;j<end;j++){
                int xx=queue[j]%w,yy=queue[j]/w;
                l=Math.min(xx,l);r=Math.max(xx,r);t=Math.min(yy,t);b=Math.max(yy,b);
                for(int ny=Math.max(0,yy-2);ny<=Math.min(h-1,yy+2);ny++){
                    for(int nx=Math.max(0,xx-2);nx<=Math.min(w-1,xx+2);nx++){
                        int idx=ny*w+nx;
                        if(mask[idx]==1){mask[idx]=2;queue[end++]=idx;}
                    }
                }
            }
            previous=end;
            int width=r-l+1,height=b-t+1;
            if(r>=w-1||b>=h-1||width<28||height<13||height>91
                    ||width<height*1.12||width>height*4.6||end<width*height*.105)continue;
            int solid=0,open=0;
            for(int u=l;u<=r;u++){
                int min=b,max=t,count=0;
                for(int v=t;v<=b;v++)if(mask[v*w+u]==2){
                    count++;min=Math.min(min,v);max=Math.max(max,v);
                }
                if(u<=l+width*.52&&count>=height*.46)solid++;
                if(u>=l+width*.32&&max-min>height*.19&&count<(max-min)*.65)open++;
            }
            if(solid<width*.075||open<width*.2)continue;
            int x0=Math.max(0,(int)((l-7)*scale)),x1=(int)Math.ceil((r+4)*scale);
            int y0=Math.max(0,(int)((t-6)*scale)),y1=(int)Math.ceil((b+7)*scale);
            // Leave lettering outside the jaw and inside the wire opening
            // alone. Grow only the detected connected component.
            boolean[] around=new boolean[w*h];
            for(int j=0;j<end;j++){
                int cx=queue[j]%w,cy=queue[j]/w;
                for(int v=Math.max(0,cy-5);v<=Math.min(h-1,cy+6);v++)
                    for(int u=Math.max(0,cx-5);u<=Math.min(w-1,cx+4);u++)around[v*w+u]=true;
            }
            for(int v=y0;v<=y1;v++)for(int u=x0;u<=x1;u++){
                int row=Math.min(h-1,(int)(v/scale)),col=Math.min(w-1,(int)(u/scale));
                int i=origin+u*(transposed?dy:dx)+v*(transposed?dx:dy);
                if(around[row*w+col]||Paper.gray(rgb[i])>161)rgb[i]=ERASE;
            }
            return;
        }
    }

    // Remove narrow strips of the desk left by a slightly curved paper
    // edge. Require contact with the frame and a continuous run along it.
    static void trimStrips(int[] rgb,int w,int h){
        int band=Math.max(3,Math.min(w,h)/48);
        trim(rgb,0,w,1,h,band);
        trim(rgb,w-1,w,-1,h,band);
        trim(rgb,0,1,w,w,band);
        trim(rgb,(h-1)*w,1,-w,w,band);
    }
    private static void trim(int[] rgb,int from,int along,int in,int span,int band){
        // A bowed edge can leave an isolated hairline a few pixels from
        // the frame. Only clear it if a blank gutter separates it from ink.
        int fringe=Math.max(2,band/3);
        for(int t=0;t<span;t++){
            int start=from+t*along,k=fringe;
            while(k<band&&Paper.gray(rgb[start+k*in])>244)k++;
            if(k==band)for(int i=0;i<fringe;i++)rgb[start+i*in]=0xffffffff;
        }
        int low=0;
        while(low<span){
            if(Paper.gray(rgb[from+low*along])>=249){low++;continue;}
            int high=low;
            while(high<span&&Paper.gray(rgb[from+high*along])<249)high++;
            if(high-low>=band/2){
                for(int t=low;t<high;t++){
                    int start=from+t*along,k=0;
                    while(k<band&&Paper.gray(rgb[start+k*in])<249)k++;
                    if(k==band)continue;
                    for(int i=0;i<k;i++)rgb[start+i*in]=0xffffffff;
                }
            }
            low=high;
        }
    }
}
