package cn.shiye.scanner;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import androidx.core.graphics.PathParser;

final class Art extends View {
    static final int BLUE=0xff315eed,INK=0xff162444,MUTED=0xff697990,BG=0xfff5f7fc,WHITE=Color.WHITE,PALE=0xffeaf0ff;
    static final String
    SEARCH="M16 16L21 21 M18 10.5A7.5 7.5 0 1 1 3 10.5A7.5 7.5 0 1 1 18 10.5",
    HOME="M3 10L12 3L21 10V20Q21 21 20 21H15V14H9V21H4Q3 21 3 20Z",
    FOLDER="M2 8V6Q2 4 4 4H9L11 6H20Q22 6 22 8V18Q22 20 20 20H4Q2 20 2 18Z M3 10H21",
    SCAN="M3 9V5Q3 3 5 3H9 M15 3H19Q21 3 21 5V9 M21 15V19Q21 21 19 21H15 M9 21H5Q3 21 3 19V15 M2 12H22",
    PHOTO="M5 3H19Q21 3 21 5V19Q21 21 19 21H5Q3 21 3 19V5Q3 3 5 3 M3 17L8 12L12 16L17 10L21 14 M10 8A1.5 1.5 0 1 1 7 8A1.5 1.5 0 1 1 10 8",
    TEXT="M3 8V4H8 M16 4H21V8 M21 16V20H16 M8 20H3V16 M8 8H16M12 8V16M10 16H14",
    ID="M4 5H20Q22 5 22 7V17Q22 19 20 19H4Q2 19 2 17V7Q2 5 4 5 M10 10A2 2 0 1 1 6 10A2 2 0 1 1 10 10 M5 16Q8 11 11 16 M14 10H19 M14 14H17",
    PDF="M6 2H14L20 8V20Q20 22 18 22H6Q4 22 4 20V4Q4 2 6 2 M14 2V8H20 M8 13H16 M8 17H13",
    BACK="M15 5L8 12L15 19",NEXT="M9 5L16 12L9 19", MORE="M5 12h.1M12 12h.1M19 12h.1",
    STAR="M12 2L15 8.3L22 9.3L17 14.3L18.2 21L12 17.7L5.8 21L7 14.3L2 9.3L9 8.3Z",
    ADD="M4 12H20 M12 4V20", CLOSE="M5 5L19 19 M19 5L5 19",
    SHIELD="M12 2L20 5V11Q20 18 12 22Q4 18 4 11V5Z M8.5 11.5L11 14L15.5 9.5",
    SHARE="M9 5L12 2L15 5 M12 2V15 M6 9H4Q3 9 3 10V20Q3 21 4 21H20Q21 21 21 20V10Q21 9 20 9H18",
    CROP="M3 8H7V3 M17 3V8H21 M21 16H17V21 M7 21V16H3 M10 10H14V14H10Z",
    ROTATE="M3 9Q5 3 12 3A9 9 0 1 1 3 15 M3 3V9H9",
    EDIT="M5 15L16 4Q17 3 18 4L20 6Q21 7 20 8L9 19L4 20Z M14 6L18 10 M14 20H21",
    FLASH="M14 2L4 14H11L10 22L20 10H13Z",
    CAMERA="M3 7H7L9 4H15L17 7H21Q22 7 22 9V18Q22 20 20 20H4Q2 20 2 18V9Q2 7 3 7 M16 13A4 4 0 1 1 8 13A4 4 0 1 1 16 13",
    TICK="M4 12L10 18L20 6",COPY="M9 8H19Q21 8 21 10V20Q21 22 19 22H9Q7 22 7 20V10Q7 8 9 8 M16 5V4Q16 2 14 2H5Q3 2 3 4V16H4";
    private final String kind;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int color;
    private final Path path;
    Art(Context ctx,String kind,int color){
        super(ctx);this.kind=kind;this.color=color;
        path=kind.startsWith("M")?PathParser.createPathFromPathData(kind):null;
    }
    private void rect(Canvas c,float l,float t,float r,float b,float radius,int color){
        p.setColor(color);c.drawRoundRect(l,t,r,b,radius,radius,p);
    }
    @Override protected void onDraw(Canvas c){
        float unit=Math.min(getWidth(),getHeight());
        c.translate(getWidth()/2f,getHeight()/2f);
        if(path!=null){
            c.scale(unit/24,unit/24);c.translate(-12,-12);
            p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(kind.equals(MORE)?3.6f:1.9f);
            if(kind.equals(STAR)&&color==0xffffaa32)p.setStyle(Paint.Style.FILL_AND_STROKE);
            c.drawPath(path,p);return;
        }
        c.scale(unit/160,unit/160);
        if(kind.equals("hero")){
            p.setColor(0x16ffffff);c.drawCircle(45,-22,94,p);c.drawCircle(66,-19,83,p);
            c.rotate(15);
            rect(c,-25,-58,48,43,9,0xff87aaff);
            c.rotate(-25);
            rect(c,-41,-50,34,48,8,0x3524369f);
            rect(c,-43,-55,34,44,8,WHITE);
            rect(c,-31,-40,4,-34,3,0xff5176f4);
            for(int i=0;i<5;i++)rect(c,-31,-24+i*11,i==4?6:21,-20+i*11,2,0xffc6d7ff);
            c.rotate(10);
            p.setShader(new LinearGradient(0,-12,0,31,0xad40f9ee,0x0033ffe8,Shader.TileMode.CLAMP));
            c.drawRect(-59,-12,53,31,p);p.setShader(null);
            rect(c,-59,-14,53,-10,2,0xff79fff0);
            rect(c,-57,36,52,61,10,0x2d1a2e99);
            rect(c,-58,29,52,55,9,0xffc5dcff);
            rect(c,-58,29,52,45,8,WHITE);
            rect(c,-43,34,37,40,3,0xff456eef);
            rect(c,29,48,40,51,2,0xff17c7be);
            p.setColor(WHITE);c.drawPath(PathParser.createPathFromPathData("M50 -59Q51 -47 62 -46Q51 -45 50 -33Q49 -45 38 -46Q49 -47 50 -59"),p);
        }else{
            c.rotate(-10);
            rect(c,-51,-40,35,59,9,0xffd7e2fc);
            c.rotate(20);
            rect(c,-32,-55,51,46,9,0xffafc8fd);
            c.rotate(-10);
            rect(c,-37,-51,36,49,7,WHITE);
            rect(c,-22,-34,2,-29,3,0xff7197f5);
            for(int i=0;i<4;i++)rect(c,-22,-17+i*11,22,-13+i*11,2,0xffe0eafb);
            p.setColor(BLUE);c.drawCircle(31,34,21,p);
            rect(c,20,32,42,36,2,WHITE);rect(c,29,23,33,45,2,WHITE);
        }
    }
}
