package cn.shiye.scanner;

/** Conservative margin cleanup. Coordinates are relative to the nearest corner. */
final class Corners {
    static final int ERASE=0x00ffffff;
    private final int[] rgb;
    private final int origin,dx,dy,shortSide;
    private final double scale;
    private final int[] light;
    private static final int N=344;
    static final class Report {
        CornerCut fold;
        boolean clip;
    }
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
        clean(rgb,w,h,null,new Report());
    }
    static void clean(int[] rgb,int w,int h,CornerCut manual,Report report){
        for(int i=0;i<4;i++){
            // An explicit selection replaces automatic removal at this corner.
            if(manual!=null&&i==manual.corner()){
                // A faint shadow can extend past the user-selected crease.
                // Suppress only light, low-detail pixels on the paper side.
                softenShadow(rgb,w,h,manual);
                continue;
            }
            Corners c=new Corners(rgb,w,h,i);
            CornerCut found=c.fold(i,w,h);
            if(found!=null){
                if(report.fold==null)report.fold=found;
            }else{
                report.clip|=c.clip(false);
                report.clip|=c.clip(true);
            }
        }
        if(manual!=null)manual.erase(rgb,w,h);
    }

    private static void softenShadow(int[] rgb,int w,int h,CornerCut cut){
        float a=w*cut.width(),b=h*cut.height();
        double band=Math.min(Math.min(a,b)*.18,Math.min(w,h)*.035)*Math.hypot(a,b);
        int dx=(cut.corner()&1)==0?1:-1,dy=cut.corner()<2?w:-w;
        int origin=(dx>0?0:w-1)+(dy>0?0:(h-1)*w);
        // Defer the writes until after sampling to keep the neighborhood intact.
        java.util.BitSet shadow=new java.util.BitSet();
        for(int y=2;y<h-2&&y*a<a*b+band;y++){
            int start=Math.max(2,(int)(a-y*a/b));
            for(int x=start;x<w-2&&x*b+y*a<a*b+band;x++){
                int i=origin+x*dx+y*dy,c=rgb[i],value=Paper.gray(c);
                if(value<145||Math.abs((c>>16&255)-(c&255))>30)continue;
                int low=value,high=value;
                for(int v=-2;v<=2;v++)for(int u=-2;u<=2;u++){
                    int s=Paper.gray(rgb[i+v*w+u]);
                    low=Math.min(low,s);high=Math.max(high,s);
                }
                if(high-low<=26)shadow.set(i);
            }
        }
        for(int i=shadow.nextSetBit(0);i>=0;i=shadow.nextSetBit(i+1))rgb[i]=ERASE;
    }

    // A turned leaf often starts partway along the seam and ends on a
    // different sheet. Seek a sustained trough, with gaps allowed for print.
    // Compare both sides locally so dim scenes need no fixed exposure.
    private CornerCut fold(int corner,int w,int h){
        int best=0,bx=0,by=0;
        for(int a=30;a<=318;a+=3)for(int b=Math.max(30,a/3);b<=Math.min(318,a*3);b+=3){
            int score=0,valid=0,run=0,gap=0,longest=0,wide=0;
            for(int i=2;i<=46;i++){
                int x=(a*i+24)/48,y=(b*(48-i)+24)/48;
                int pos=y*N+x;
                int center=light[pos];
                int outside=light[Math.max(0,y-10)*N+Math.max(0,x-10)];
                int inside=light[pos+13*N+13];
                int paper=Math.min(inside,outside);
                int depth=paper-center;
                if(paper<105||center<55||depth*16<paper||center*2<paper){
                    if(++gap>2)run=0;
                    continue;
                }
                gap=0;longest=Math.max(longest,++run);
                valid++;score+=Math.min(60,depth*225/paper);
                if(light[pos+2*N+2]<inside-5||light[pos-1-N]<outside-5)wide++;
            }
            // For incomplete seams demand a long connected middle segment
            // and a broad penumbra. Thin slanted rules alone are insufficient.
            if(valid<24||longest<18||wide*2<valid||score<valid*17)continue;
            if(valid<31&&(longest<22||a+b<160))continue;
            if(score>best){best=score;bx=a;by=b;}
        }
        if(best==0)return null;
        double length=Math.hypot(bx,by);
        int width=(int)((bx+90)*scale),height=(int)((by+90)*scale);
        for(int y=0;y<height;y++)for(int x=0;x<width;x++){
            double d=(x*by+y*bx-bx*by*scale)/length;
            if(d>28*scale)break;
            int i=origin+x*dx+y*dy;
            // Only feather into light paper on the inside of the fold.
            if(d<=3*scale||!nearInk(x,y))rgb[i]=ERASE;
        }
        return new CornerCut(corner,(float)(bx*scale/w),(float)(by*scale/h));
    }

    private boolean nearInk(int x,int y){
        // Dark stroke cores are surrounded by antialiased edge pixels.
        // Keep a small halo, including the light edges of thin letters.
        if(x<2||y<2)return false;
        int tx=Math.min(N-1,(int)(x/scale)+13),ty=Math.min(N-1,(int)(y/scale)+13);
        int paper=Math.max(light[ty*N+tx],Math.max(light[(ty-6)*N+tx],light[ty*N+tx-6]));
        int threshold=Math.min(140,paper*3/5);
        for(int v=y-2;v<=y+2;v++)for(int u=x-2;u<=x+2;u++)
            if(Paper.gray(rgb[origin+u*dx+v*dy])<threshold)return true;
        return false;
    }

    // Measure color relative to bright paper. A warm page can itself
    // exceed the saturation threshold intended for a colored clip.
    private int[] paperTint(){
        int[] rg=new int[511],bg=new int[511];int n=0;
        for(int y=0;y<200;y+=3)for(int x=0;x<200;x+=3){
            if(light[y*N+x]<174)continue;
            int c=rgb[index(x,y)],green=c>>8&255;
            rg[255+(c>>16&255)-green]++;
            bg[255+(c&255)-green]++;
            n++;
        }
        if(n==0)return new int[]{0,0};
        return new int[]{median(rg,n),median(bg,n)};
    }
    private static int median(int[] bins,int count){
        int i=0,rank=count/2;
        while(rank>=bins[i])rank-=bins[i++];
        return i-255;
    }

    // Clips have a compact jaw on the edge and two narrow wire runs
    // separated by a paper-colored opening. Inspect the two edge directions.
    private boolean clip(boolean transposed){
        final int w=132,h=186;
        byte[] mask=new byte[w*h];
        int[] tint=paperTint();
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int u=transposed?y:x,v=transposed?x:y;
            int c=rgb[index(u,v)],r=c>>16&255,g=c>>8&255,b=c&255;
            int sat=Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b));
            int difference=Math.max(Math.abs(r-g-tint[0]),Math.abs(b-g-tint[1]));
            if((sat>37&&difference>25)||light[v*N+u]<155)mask[y*w+x]=1;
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
            return true;
        }
        return false;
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
            if(k==band)for(int i=0;i<fringe;i++)rgb[start+i*in]=ERASE;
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
                    for(int i=0;i<k;i++)rgb[start+i*in]=ERASE;
                }
            }
            low=high;
        }
    }
}
