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
import androidx.core.view.OneShotPreDrawListener;
import java.io.File;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.os.SystemClock;
import static cn.shiye.scanner.Art.*;
import static cn.shiye.scanner.Ui.*;

final class CameraScreen {
    final MainActivity a;
    ProcessCameraProvider provider;
    ImageCapture capture;
    Camera camera;
    boolean torch;
    volatile boolean closed;
    final ExecutorService analyzer=Executors.newSingleThreadExecutor();
    final PreviewTracker detector=new PreviewTracker();
    ImageAnalysis analysis;
    LiveFrame overlay;
    CardFrame cardFrame;
    long lastFrame;
    CameraScreen(MainActivity a){this.a=a;}
    void show(){
        LinearLayout bar=a.bar(MainActivity.modes[a.mode],true);
        TextView flash=a.put(bar,a.button("补光",WHITE,0xff31415b,18,()->toggle(bar)),78,36);
        flash.setTextSize(14);
        FrameLayout frame=a.put(a.panel,new FrameLayout(a),F,0,1);
        PreviewView view=a.layer(frame,new PreviewView(a),F,F,Gravity.CENTER);
        boolean card=a.doc.card;
        view.setScaleType(card?PreviewView.ScaleType.FILL_CENTER:PreviewView.ScaleType.FIT_CENTER);
        view.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        String idle=card?(a.doc.pages.size()%2==0?"将证件正面对齐框内":"将证件反面对齐框内"):"将纸张四边放入画面，轻触对焦";
        TextView guide=a.put(a.panel,a.label(idle,14,WHITE,false),F,45);
        guide.setGravity(Gravity.CENTER);
        if(card)cardFrame=a.layer(frame,new CardFrame(a,null),F,F,Gravity.CENTER);
        else overlay=a.layer(frame,new LiveFrame(a,guide,idle),F,F,Gravity.CENTER);
        LinearLayout foot=a.put(a.panel,a.row(),F,116);a.pad(foot,16,4);
        a.put(foot,a.tool(PHOTO,"相册",WHITE,0,a::pick),0,F,1);
        FrameLayout shutter=a.put(foot,new FrameLayout(a),74,74);shutter.setBackground(a.bg(WHITE,37));
        View inner=a.layer(shutter,new View(a),66,66,Gravity.CENTER);
        android.graphics.drawable.GradientDrawable ring=a.bg(WHITE,33);ring.setStroke(a.dp(3),0xff17223b);inner.setBackground(ring);
        shutter.setContentDescription("拍照");a.click(shutter,this::shoot);
        a.put(foot,a.tool(CLOSE,"取消",WHITE,0,a.back),0,F,1);
        var future=ProcessCameraProvider.getInstance(a);
        // Request the shared viewport only after PreviewView has real bounds.
        OneShotPreDrawListener.add(view,()->future.addListener(()->{
            if(closed)return;
            try{
                provider=future.get();provider.unbindAll();
                Preview preview=new Preview.Builder().build();
                preview.setSurfaceProvider(view.getSurfaceProvider());
                capture=new ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build();
                CameraSelector lens=provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)?
                    CameraSelector.DEFAULT_BACK_CAMERA:CameraSelector.DEFAULT_FRONT_CAMERA;
                UseCaseGroup.Builder group=new UseCaseGroup.Builder().addUseCase(preview).addUseCase(capture);
                ViewPort port=view.getViewPort();
                if(port!=null)group.setViewPort(port);
                if(!card){
                    analysis=new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
                    analysis.setAnalyzer(analyzer,image->analyze(image,view));
                    group.addUseCase(analysis);
                }
                try{
                    camera=provider.bindToLifecycle(a,lens,group.build());
                }catch(IllegalArgumentException unsupported){
                    if(card)throw unsupported;
                    // Some legacy cameras cannot stream three outputs together.
                    analysis.clearAnalyzer();provider.unbindAll();
                    camera=provider.bindToLifecycle(a,lens,preview,capture);
                    guide.setText("此相机仅支持拍后裁边，轻触画面对焦");
                }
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
        },ContextCompat.getMainExecutor(a)));
    }
    void toggle(LinearLayout bar){
        if(camera==null||!camera.getCameraInfo().hasFlashUnit()){a.toast("此设备无法补光");return;}
        torch=!torch;camera.getCameraControl().enableTorch(torch);
        ((TextView)bar.getChildAt(bar.getChildCount()-1)).setText(torch?"关闭灯":"补光");
    }
    void shoot(){
        if(capture==null){a.toast("相机尚未就绪");return;}
        if(cardFrame!=null){
            if(cardFrame.box!=null)shootCard(cardFrame.box);
            return;
        }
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
    private void shootCard(CardBox box){
        a.busy=true;
        capture.takePicture(ContextCompat.getMainExecutor(a),new ImageCapture.OnImageCapturedCallback(){
            @Override public void onCaptureSuccess(ImageProxy image){
                a.busy=false;
                if(closed||a.isDestroyed()){image.close();return;}
                a.task("正在截取框内",()->{
                    try{return CardFlow.cropCapture(image,box);}
                    finally{image.close();}
                },result->new CardFlow(a,Collections.emptyList()).review(result,null));
            }
            @Override public void onError(ImageCaptureException failure){
                a.busy=false;
                if(!closed)a.toast("拍摄失败，请重试");
            }
        });
    }
    private void analyze(ImageProxy image,PreviewView view){
        try{
            long now=SystemClock.elapsedRealtime();
            if(closed||now-lastFrame<110)return;
            lastFrame=now;
            Rect r=image.getCropRect();
            ImageProxy.PlaneProxy y=image.getPlanes()[0];
            float[] q=detector.locate(y.getBuffer(),y.getRowStride(),y.getPixelStride(),
                r.left,r.top,r.width(),r.height());
            boolean clipped=detector.clipped();
            if(q!=null){
                // Use sensor space to bridge the different buffer crops, rotation
                // and mirroring of analysis and the displayed preview.
                Matrix inverse=new Matrix();
                if(!image.getImageInfo().getSensorToBufferTransformMatrix().invert(inverse))return;
                inverse.mapPoints(q);
            }
            view.post(()->{
                if(closed||a.busy||!view.isAttachedToWindow())return;
                if(q!=null){
                    Matrix display=view.getSensorToViewTransform();
                    if(display==null)return;
                    display.mapPoints(q);
                }
                overlay.update(q,clipped);
            });
        }finally{image.close();}
    }
    void close(){
        closed=true;
        if(overlay!=null)overlay.stop();
        if(analysis!=null)analysis.clearAnalyzer();
        if(provider!=null)provider.unbindAll();
        analyzer.shutdown();
    }
}
