package cn.shiye.scanner;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.view.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import static cn.shiye.scanner.Art.*;

abstract class Ui extends ComponentActivity {
    static final int F=-1,W=-2;
    FrameLayout outer;
    LinearLayout panel;
    String screen;
    Runnable back;
    boolean busy;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        outer=new FrameLayout(this);
        ViewCompat.setOnApplyWindowInsetsListener(outer,(v,insets)->{
            androidx.core.graphics.Insets pad=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout()|WindowInsetsCompat.Type.ime());
            v.setPadding(pad.left,pad.top,pad.right,pad.bottom);return insets;
        });
        setContentView(outer);
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){if(!busy)back.run();}
        });
    }
    @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}
    int dp(float val){return Math.round(val*getResources().getDisplayMetrics().density);}
    int dim(int val){return val<=0?val:dp(val);}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    <T extends View> T put(LinearLayout l,T v,int w,int h){return put(l,v,w,h,0);}
    <T extends View> T put(LinearLayout l,T v,int w,int h,float weight){
        l.addView(v,new LinearLayout.LayoutParams(dim(w),dim(h),weight));return v;
    }
    <T extends View> T layer(FrameLayout parent,T v,int w,int h,int gravity){
        parent.addView(v,new FrameLayout.LayoutParams(dim(w),dim(h),gravity));return v;
    }
    void space(LinearLayout l,int n){put(l,new Space(this),n,n);}
    void spring(LinearLayout l){put(l,new Space(this),0,0,1);}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    GradientDrawable bg(int color,int r){
        GradientDrawable gd=new GradientDrawable();gd.setColor(color);gd.setCornerRadius(dp(r));return gd;
    }
    void click(View v,Runnable action){
        v.setOnClickListener(x->{if(!busy)action.run();});
        v.setForeground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x203b60ca),null,bg(WHITE,14)));
        v.setFocusable(true);
    }
    TextView label(String text,float size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);t.setIncludeFontPadding(false);
        if(bold)t.getPaint().setFakeBoldText(true);
        return t;
    }
    TextView one(String s,int size,int color,boolean bold){
        TextView t=label(s,size,color,bold);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);return t;
    }
    TextView button(String s,int color,int fill,int r,Runnable action){
        TextView t=one(s,15,color,true);t.setGravity(Gravity.CENTER);t.setBackground(bg(fill,r));pad(t,10,0);click(t,action);return t;
    }
    TextView primary(String s,Runnable action){return button(s,WHITE,BLUE,15,action);}
    FrameLayout icon(String path,int color,int size,String desc,Runnable action){
        FrameLayout b=new FrameLayout(this);layer(b,new Art(this,path,color),size,size,Gravity.CENTER);
        b.setContentDescription(desc);if(action!=null)click(b,action);return b;
    }
    LinearLayout tool(String path,String text,int color,int fill,Runnable action){
        LinearLayout cell=col();cell.setGravity(Gravity.CENTER);
        FrameLayout f=icon(path,color,fill==0?23:25,null,null);
        if(fill!=0)f.setBackground(bg(fill,15));
        int size=fill==0?30:47;put(cell,f,size,size);space(cell,fill==0?3:8);
        put(cell,one(text,fill==0?12:13,fill==0?color:INK,false),W,W);
        click(cell,action);return cell;
    }
    void hideIme(){
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(outer.getWindowToken(),0);
    }
    void start(String name,int color,Runnable onBack){
        hideIme();screen=name;back=onBack;outer.removeAllViews();outer.setBackgroundColor(color);
        boolean light=Color.red(color)>130;
        WindowInsetsControllerCompat ctl=WindowCompat.getInsetsController(getWindow(),outer);
        ctl.setAppearanceLightStatusBars(light);ctl.setAppearanceLightNavigationBars(light);
        getWindow().setNavigationBarColor(light?WHITE:color);
        panel=layer(outer,col(),F,F,Gravity.CENTER);
    }
    LinearLayout bar(String title,boolean dark){
        int color=dark?WHITE:INK;
        LinearLayout b=put(panel,row(),F,58);pad(b,8,0);
        put(b,icon(BACK,color,23,"返回",()->back.run()),44,46);
        put(b,one(title,18,color,true),0,F,1);return b;
    }
    LinearLayout scroll(LinearLayout parent,int padding){
        ScrollView sc=put(parent,new ScrollView(this),F,0,1);
        sc.setVerticalScrollBarEnabled(false);sc.setFillViewport(true);
        LinearLayout body=col();sc.addView(body,new ScrollView.LayoutParams(F,W));pad(body,padding,0);return body;
    }
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    void error(Throwable e){
        android.util.Log.e("Shiye","Operation failed",e);
        toast(e instanceof java.io.IOException&&e.getMessage()!=null?e.getMessage():"操作失败，请检查文件和剩余空间后重试");
    }
    void confirm(String title,String note,String positive,Runnable action){
        new android.app.AlertDialog.Builder(this).setTitle(title).setMessage(note)
          .setNegativeButton("取消",null).setPositiveButton(positive,(d,i)->action.run()).show();
    }
    void sheet(String title,String[] options,Consumer<Integer> onSelect){
        android.app.Dialog dialog=new android.app.Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout body=col();pad(body,16,12);body.setBackground(bg(WHITE,23));
        TextView header=put(body,one(title,14,MUTED,false),F,42);header.setGravity(Gravity.CENTER);
        for(int i=0;i<options.length;i++){
            int n=i;
            TextView v=button(options[i],options[i].startsWith("删除")?0xffd63346:INK,WHITE,12,()->{dialog.dismiss();onSelect.accept(n);});
            put(body,v,F,51);
        }
        space(body,4);put(body,button("取消",MUTED,BG,13,dialog::dismiss),F,48);
        dialog.setContentView(body);Window win=dialog.getWindow();win.setGravity(Gravity.BOTTOM);
        win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));win.setDimAmount(.33f);
        win.setLayout(F,W);dialog.show();
    }
    <T> void task(String message,Callable<T> fn,Consumer<T> done){
        if(busy)return;
        busy=true;
        FrameLayout mask=layer(outer,new FrameLayout(this),F,F,Gravity.CENTER);
        mask.setBackgroundColor(0x55213957);mask.setClickable(true);
        LinearLayout box=layer(mask,col(),W,W,Gravity.CENTER);
        box.setBackground(bg(WHITE,18));box.setGravity(Gravity.CENTER);pad(box,28,20);
        put(box,new ProgressBar(this),36,36);space(box,12);put(box,label(message,15,INK,true),W,W);
        worker.execute(()->{
            T result=null;Throwable failure=null;
            try{result=fn.call();}catch(Exception|OutOfMemoryError ex){failure=ex;}
            final T value=result;final Throwable problem=failure;
            runOnUiThread(()->{
                if(isDestroyed())return;
                outer.removeView(mask);busy=false;
                if(problem!=null)error(problem);else done.accept(value);
            });
        });
    }
}
