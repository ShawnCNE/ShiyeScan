package cn.shiye.scanner;

import android.graphics.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import androidx.camera.core.*;
import androidx.camera.core.Camera;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import java.io.File;
import java.util.Collections;
import static cn.shiye.scanner.Art.*;
import static cn.shiye.scanner.Ui.*;

final class CameraScreen {
    final MainActivity a;
    ProcessCameraProvider provider;
    ImageCapture capture;
    Camera camera;
    boolean torch,closed;
    CameraScreen(MainActivity a){this.a=a;}
    void show(){
        LinearLayout bar=a.bar(MainActivity.modes[a.mode],true);
        TextView flash=a.put(bar,a.button("补光",WHITE,0xff31415b,18,()->toggle(bar)),78,36);
        flash.setTextSize(14);
        FrameLayout frame=a.put(a.panel,new FrameLayout(a),F,0,1);
        PreviewView view=a.layer(frame,new PreviewView(a),F,F,Gravity.CENTER);
        view.setScaleType(PreviewView.ScaleType.FIT_CENTER);
        view.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        boolean card=a.mode==2;
        a.layer(frame,new View(a){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c){
                float w=Math.min(getWidth()*.84f,getHeight()*(card?1.25f:.65f)),h=w*(card?.631f:1.32f);
                c.translate(getWidth()/2f,getHeight()/2f);
                p.setStrokeWidth(a.dp(3));p.setStrokeCap(Paint.Cap.ROUND);p.setColor(0xddffffff);
                for(int i=0;i<4;i++){
                    c.save();c.scale(i%2==0?1:-1,i<2?1:-1);
                    c.drawLine(-w/2,-h/2,-w/2+a.dp(24),-h/2,p);
                    c.drawLine(-w/2,-h/2,-w/2,-h/2+a.dp(24),p);c.restore();
                }
            }
        },F,F,Gravity.CENTER);
        TextView guide=a.put(a.panel,a.label(card?(a.doc.pages.size()%2==0?"横向拍摄证件正面":"横向拍摄证件反面"):"对齐文档边缘，轻触画面对焦",14,WHITE,false),F,45);
        guide.setGravity(Gravity.CENTER);
        LinearLayout foot=a.put(a.panel,a.row(),F,116);a.pad(foot,16,4);
        a.put(foot,a.tool(PHOTO,"相册",WHITE,0,a::pick),0,F,1);
        FrameLayout shutter=a.put(foot,new FrameLayout(a),74,74);shutter.setBackground(a.bg(WHITE,37));
        View inner=a.layer(shutter,new View(a),66,66,Gravity.CENTER);
        android.graphics.drawable.GradientDrawable ring=a.bg(WHITE,33);ring.setStroke(a.dp(3),0xff17223b);inner.setBackground(ring);
        shutter.setContentDescription("拍照");a.click(shutter,this::shoot);
        a.put(foot,a.tool(CLOSE,"取消",WHITE,0,a.back),0,F,1);
        var future=ProcessCameraProvider.getInstance(a);
        future.addListener(()->{
            if(closed)return;
            try{
                provider=future.get();provider.unbindAll();
                Preview preview=new Preview.Builder().build();
                preview.setSurfaceProvider(view.getSurfaceProvider());
                capture=new ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build();
                CameraSelector lens=provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)?
                    CameraSelector.DEFAULT_BACK_CAMERA:CameraSelector.DEFAULT_FRONT_CAMERA;
                camera=provider.bindToLifecycle(a,lens,preview,capture);
                view.setOnTouchListener((v,event)->{
                    if(event.getAction()==MotionEvent.ACTION_UP){
                        MeteringPoint point=view.getMeteringPointFactory().createPoint(event.getX(),event.getY());
                        camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(point).build());
                        v.performClick();
                    }
                    return true;
                });
            }catch(Exception e){
                guide.setText("相机无法启动，请从相册导入");capture=null;
            }
        },ContextCompat.getMainExecutor(a));
    }
    void toggle(LinearLayout bar){
        if(camera==null||!camera.getCameraInfo().hasFlashUnit()){a.toast("此设备无法补光");return;}
        torch=!torch;camera.getCameraControl().enableTorch(torch);
        ((TextView)bar.getChildAt(bar.getChildCount()-1)).setText(torch?"关闭灯":"补光");
    }
    void shoot(){
        if(capture==null){a.toast("相机尚未就绪");return;}
        a.busy=true;
        File file=new File(a.getCacheDir(),"capture-"+System.nanoTime()+".jpg");
        capture.takePicture(new ImageCapture.OutputFileOptions.Builder(file).build(),
          ContextCompat.getMainExecutor(a),new ImageCapture.OnImageSavedCallback(){
              @Override public void onImageSaved(ImageCapture.OutputFileResults r){
                  a.busy=false;if(closed||a.isDestroyed()){file.delete();return;}
                  a.importPages(Collections.singletonList(Uri.fromFile(file)),false);
              }
              @Override public void onError(ImageCaptureException e){a.busy=false;file.delete();a.toast("拍摄失败，请重试");}
          });
    }
    void close(){closed=true;if(provider!=null)provider.unbindAll();}
}
