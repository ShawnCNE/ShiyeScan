package cn.shiye.scanner;

/**
 * Locate long paper boundaries when a connected component leaks into another
 * sheet or a corner falls outside the viewfinder. All distances here are in
 * the reduced image. A missing edge is kept at the frame boundary.
 */
final class PageLines {
    private record Side(double intercept,double slope,double quality) {
        double at(double t){return intercept+t*slope;}
    }

    static float[] find(int[] gray,int w,int h){
        if(Math.min(w,h)<90)return Edges.whole();
        Side left=side(gray,w,h,0,1,w);
        Side right=side(gray,w,h,w-1,-1,w);
        Side top=side(gray,h,w,0,w,1);
        Side bottom=side(gray,h,w,(h-1)*w,-w,1);
        int reliable=0;
        for(Side s:new Side[]{left,right,top,bottom})if(s.quality>=.30)reliable++;
        if(reliable<2||Math.max(left.quality,right.quality)<.28||Math.max(top.quality,bottom.quality)<.28)
            return Edges.whole();
        float[] q=new float[8];
        for(int i=0;i<4;i++){
            boolean fromRight=i==1||i==2,fromBottom=i>=2;
            Side vertical=fromRight?right:left,horizontal=fromBottom?bottom:top;
            double x=fromRight?w-1:0,y=fromBottom?h-1:0;
            for(int j=0;j<4;j++){
                double u=Math.max(0,vertical.at(y)),v=Math.max(0,horizontal.at(x));
                x=fromRight?w-1-u:u;y=fromBottom?h-1-v:v;
            }
            q[i*2]=(float)(x/(w-1));q[i*2+1]=(float)(y/(h-1));
        }
        if(!Edges.valid(q))return Edges.whole();
        double area=0;
        for(int i=0;i<8;i+=2)area+=q[i]*q[(i+3)%8]-q[(i+2)%8]*q[i+1];
        if(area<1.04||area>1.995)return Edges.whole();
        return q;
    }

    // Express each side in the same coordinate system: t runs along the
    // frame, x increases inwards. Clip gradients so a keyboard or a small
    // patch of dark ink cannot outweigh a long, low-contrast sheet edge.
    private static Side side(int[] gray,int depth,int span,int origin,int dx,int dt){
        int limit=(int)(depth*.27),samples=Math.min(148,span),stride=limit+1;
        int[] evidence=new int[stride*samples];
        for(int j=0;j<samples;j++){
            int t=(int)((j+.5)*span/samples);
            int base=origin+t*dt;
            for(int x=2;x<limit;x++){
                int k=base+x*dx;
                int outside=gray[k-2*dx],inside=gray[k+2*dx];
                int stable=gray[k+6*dx];
                if(inside<125||stable<120||Math.abs(stable-inside)>46)continue;
                int edge=inside-outside;
                int step=gray[k+dx]-gray[k-dx];
                int far=gray[base+Math.max(0,x-5)*dx];
                if(edge<10||step<4||inside-far<6)continue;
                int weight=Math.min(100,20+2*edge+step);
                int line=j*stride+x;
                for(int r=-2;r<=2;r++)
                    if(x+r>=0&&x+r<limit)evidence[line+r]=Math.max(evidence[line+r],weight-(Math.abs(r)*18));
            }
        }
        double best=0;
        int start=0,delta=0;
        int maxShift=Math.min((int)(span*.27),limit);
        for(int shift=-maxShift;shift<=maxShift;shift+=2){
            for(int x=-Math.max(0,shift);x<limit;x++){
                int sum=0,sections=0,run=0,longest=0;
                int pos=(x<<16)+(int)(shift*32768.0/samples)+32768;
                int inc=(int)(shift*65536.0/samples);
                for(int j=0;j<samples;j++,pos+=inc){
                    int d=pos>>16;
                    int s=(d<0||d>=limit)?0:evidence[j*stride+d];
                    if(s>0){sum+=s;run++;longest=Math.max(longest,run);sections|=1<<(j*10/samples);}
                    else run=0;
                }
                double score=(sum/100.0+longest*.16)/samples;
                if(Integer.bitCount(sections)<3)continue;
                if(score>best){best=score;start=x;delta=shift;}
            }
        }
        // Partial perspective edges may leave the image before reaching
        // the opposite corner. Demand stronger support for interior lines.
        double end=start+delta;
        if(best<.265&&!(best>.164&&Math.min(start,end)<=2&&Math.max(start,end)>span*.025))
            return new Side(0,0,0);
        // A large sheet underneath the document may have the strongest
        // boundary. Prefer a second, brighter, sustained step just inside it.
        if(best>.65){
            int inset=0,strongest=0;
            for(int offset=6;offset<Math.min(limit,depth/12);offset++){
                int count=0,total=0;
                for(int j=0;j<samples;j++){
                    int t=(int)((j+.5)*span/samples);
                    int x=(int)Math.round(start+delta*(j+.5)/samples);
                    if(x<0||x+offset>=limit||evidence[j*stride+x+offset]<55)continue;
                    int base=origin+t*dt+x*dx;
                    int rise=gray[base+(offset+2)*dx]-gray[base+3*dx];
                    if(rise>9){count++;total+=Math.min(40,rise);}
                }
                if(count>samples*.60&&total>strongest){inset=offset;strongest=total;}
            }
            start+=inset;
        }
        return new Side(start+1.8,delta/(double)span,best);
    }
}
