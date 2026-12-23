package cn.shiye.scanner;

/** An explicit triangle in rectified page coordinates, measured from a corner. */
record CornerCut(int corner,float width,float height) {
    CornerCut {
        if(corner<0||corner>3||!(width>0&&width<=1&&height>0&&height<=1))
            throw new IllegalArgumentException("无效的页角范围");
    }
    CornerCut rotate(){
        return new CornerCut(((corner&1)<<1)|(1-(corner>>1)),height,width);
    }
    void erase(int[] pixels,int w,int h){
        int x0=(corner&1)==0?0:w-1,y0=corner<2?0:h-1;
        int dx=x0==0?1:-1,dy=y0==0?1:-1;
        for(int y=0;y+.5f<h*height;y++){
            double end=w*width*(1-(y+.5)/(h*height));
            int pos=(y0+dy*y)*w+x0;
            for(int x=0;x+.5<=end;x++)pixels[pos+x*dx]=Corners.ERASE;
        }
    }
}
