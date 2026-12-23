package cn.shiye.scanner;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Document detection on a small luminance image. Corners are normalized, clockwise. */
final class Edges {
    static float[] whole() { return new float[]{0,0, 1,0, 1,1, 0,1}; }

    private record P(int x,int y) {}
    private static int cross(P a,P b,P c) {
        return (b.x-a.x)*(c.y-a.y)-(b.y-a.y)*(c.x-a.x);
    }
    private static void push(List<P> hull,P pt,int base){
        while(hull.size()>=base+2 && cross(hull.get(hull.size()-2),hull.get(hull.size()-1),pt)<=0)
            hull.remove(hull.size()-1);
        hull.add(pt);
    }
    static float[] detect(int[] gray,int w,int h) {
        int n=w*h;
        if(w<16 || h<16) return whole();
        int[] hist=new int[256];
        double sum=0;
        for(int v:gray){hist[v]++;sum+=v;}
        double best=0,s0=0;
        int split=0, count=0;
        for(int i=0;i<255;i++){
            count+=hist[i]; s0+=i*hist[i];
            if(count==0 || count==n) continue;
            double gap=(sum-s0)/(n-count)-s0/count;
            double score=gap*gap*count*(n-count);
            if(score>best){best=score;split=i;}
        }
        if(best<100.0*n*n) return whole();
        boolean[] visited=new boolean[n];
        int[] queue=new int[n], left=new int[h],right=new int[h];
        double top=0;
        float[] result=whole();
        for(int i=0;i<n;i++){
            if(visited[i]) continue;
            boolean light=gray[i]>split;
            queue[0]=i; visited[i]=true;
            int end=1,borders=0;
            for(int j=0;j<end;j++){
                int pos=queue[j],x=pos%w, y=pos/w;
                if(x==0||y==0||x==w-1||y==h-1)borders++;
                for(int k=0;k<4;k++){
                    if(k==0&&x==0||k==1&&x==w-1)continue;
                    int nb=pos+(k==0?-1:k==1?1:k==2?-w:w);
                    if(nb>=0&&nb<n&&!visited[nb]&&(gray[nb]>split)==light){
                        queue[end++]=nb;visited[nb]=true;
                    }
                }
            }
            // A small dark rectangle on a light page is often a figure or a banner.
            if(end<n*(light?.105:.36) || borders>(w+h)*.36) continue;
            Arrays.fill(left,w); Arrays.fill(right,-1);
            for(int j=0;j<end;j++){
                int x=queue[j]%w,y=queue[j]/w;
                left[y]=Math.min(left[y],x);right[y]=Math.max(right[y],x);
            }
            List<P> hull=new ArrayList<>();
            for(int y=0;y<h;y++) if(right[y]>=0)push(hull,new P(right[y],y),0);
            int base=hull.size();
            for(int y=h-1;y>=0;y--) if(left[y]!=w)push(hull,new P(left[y],y),base);
            while(hull.size()>4){
                int low=Integer.MAX_VALUE, remove=0,m=hull.size();
                for(int k=0;k<m;k++){
                    int a=cross(hull.get((k+m-1)%m),hull.get(k),hull.get((k+1)%m));
                    if(a<low){low=a; remove=k;}
                }
                hull.remove(remove);
            }
            if(hull.size()!=4) continue;
            int start=0, min=Integer.MAX_VALUE;
            double area=0;
            for(int k=0;k<4;k++){
                P a=hull.get(k),b=hull.get((k+1)%4);
                area+=.5*(a.x*b.y-b.x*a.y);
                if(a.x+a.y<min){min=a.x+a.y;start=k;}
            }
            if(area<n*(light?.13:.42)||area>n*.98||end/area<.52||end/area>1.18) continue;
            float[] q=new float[8];
            for(int k=0;k<4;k++){
                P p=hull.get((k+start)%4);
                q[2*k]=p.x/(float)(w-1); q[2*k+1]=p.y/(float)(h-1);
            }
            double score=area*(light?1:.85);
            if(score>top&&valid(q)){top=score;result=q;}
        }
        return top==0?PageLines.find(gray,w,h):result;
    }
    static boolean valid(float[] q) {
        for(int i=0;i<8;i+=2){
            int j=(i+2)%8,k=(i+4)%8;
            float cross=(q[j]-q[i])*(q[k+1]-q[i+1])-(q[j+1]-q[i+1])*(q[k]-q[i]);
            if(cross<.004f)return false;
        }
        return true;
    }
    static float[] rotate(float[] q){
        float[] dest=new float[8];
        for(int i=0;i<8;i+=2){dest[(i+2)%8]=1-q[i+1];dest[(i+3)%8]=q[i];}
        return dest;
    }
}
