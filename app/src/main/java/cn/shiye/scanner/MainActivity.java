package cn.shiye.scanner;

import android.Manifest;
import android.app.AlertDialog;
import android.content.*;
import android.content.ClipboardManager;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static cn.shiye.scanner.Art.*;
import static cn.shiye.scanner.Library.*;

public final class MainActivity extends Ui {
    Library store;
    Doc doc;
    int page,tab,filter;
    boolean newest=true,ocrOnImport;
    String query="";
    LinearLayout entries;
    List<Doc> docs=new ArrayList<>();
    CameraScreen capture;
    EditText transcript;
    File exportFile;
    static final String[] modes={"文档扫描","提取文字","证件扫描","图片转 PDF"};
    int mode;
    final ActivityResultLauncher<String> permission=registerForActivityResult(
        new ActivityResultContracts.RequestPermission(),ok->{
            if(ok)camera();else confirm("未开启相机","可以在手机设置中允许相机权限，也可以从相册导入。","相册导入",this::pick);
        });
    final ActivityResultLauncher<String[]> album=registerForActivityResult(
        new ActivityResultContracts.OpenMultipleDocuments(),items->{
            if(items!=null&&!items.isEmpty())importPages(items,false);
        });
    final ActivityResultLauncher<Intent> saveAs=registerForActivityResult(
        new ActivityResultContracts.StartActivityForResult(),result->{
            Intent data=result.getData();
            if(result.getResultCode()!=RESULT_OK||data==null||data.getData()==null)return;
            Uri dest=data.getData();File file=exportFile;
            task("正在保存",()->{
                try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(dest,"wt")){
                    if(out==null)throw new IOException("无法写入，请选择其他目录");
                    copyStream(in,out);
                }
                return true;
            },x->toast("文件已保存"));
        });

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        store=new Library(new File(getFilesDir(),"documents"));
        File exports=new File(getCacheDir(),"exports");File[] expired=exports.listFiles();
        if(expired!=null)for(File f:expired)if(System.currentTimeMillis()-f.lastModified()>86400000L)f.delete();
        if(state!=null){
            tab=state.getInt("tab");mode=state.getInt("mode");ocrOnImport=state.getBoolean("auto");
            String path=state.getString("out");
            if(path!=null)exportFile=new File(path);
        }
        home(tab);
        if(state!=null){
            String id=state.getString("doc");
            for(Doc d:docs)if(d.id.equals(id)){
                doc=d;page=Math.min(d.pages.size()-1,state.getInt("page"));detail();
                if(state.getBoolean("text"))textPage();
                break;
            }
            if(doc==null&&state.getBoolean("pending"))create(mode);
        }
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);state.putInt("tab",tab);state.putInt("mode",mode);
        state.putBoolean("auto",ocrOnImport);state.putBoolean("pending",doc!=null);
        if(doc!=null){state.putString("doc",doc.id);state.putInt("page",page);}
        state.putBoolean("text","text".equals(screen));
        if(exportFile!=null)state.putString("out",exportFile.getPath());
    }
    @Override protected void onPause(){
        if("text".equals(screen)&&!busy)saveText();
        super.onPause();
    }
    @Override protected void onDestroy(){
        if(capture!=null)capture.close();
        super.onDestroy();
    }
    @Override void start(String name,int color,Runnable onBack){
        if(capture!=null){capture.close();capture=null;}
        super.start(name,color,onBack);
    }
    static String date(String fmt,long ms){return new SimpleDateFormat(fmt,Locale.CHINA).format(new Date(ms));}
    void home(int target){
        tab=target;query="";filter=0;doc=null;page=0;
        start("home",BG,()->{if(tab==1)home(0);else finish();});
        docs=store.list();
        LinearLayout body=scroll(panel,19);
        space(body,10);
        LinearLayout header=put(body,row(),F,60);
        if(tab==0){
            ImageView logo=put(header,new ImageView(this),34,34);logo.setImageResource(R.drawable.launcher);
            space(header,10);
        }
        put(header,label(tab==0?"拾页扫描":"我的文件",23,INK,true),0,F,1);
        put(header,icon(SEARCH,INK,23,"搜索文件",this::search),44,46);
        put(header,icon(tab==0?SHIELD:MORE,INK,23,tab==0?"隐私说明":"排序方式",()->{
            if(tab==0)new AlertDialog.Builder(this).setTitle("本地识别与存储")
                .setMessage("识别模型已随应用安装。照片和识别文字在本机处理，应用没有联网权限。\n\n普通扫描保留原图，证件扫描只保存确认后的框内区域。卸载前请先导出重要文件。分享或导出后，文件由你选择的应用或位置管理。\n\n拾页扫描  1.3.0").setPositiveButton("知道了",null).show();
            else sheet("排序方式",new String[]{"最近修改在前","最早修改在前"},i->{newest=i==0;refresh();});
        }),38,46);
        if(tab==0){
            space(body,13);
            FrameLayout hero=put(body,new FrameLayout(this),F,155);
            GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff355bf0,0xff4573fb,0xff679aff});
            gradient.setCornerRadius(dp(23));hero.setBackground(gradient);hero.setClipToOutline(true);
            layer(hero,new Art(this,"hero",WHITE),150,155,Gravity.END|Gravity.CENTER_VERTICAL);
            LinearLayout copy=layer(hero,col(),W,F,Gravity.START);copy.setGravity(Gravity.CENTER_VERTICAL);
            copy.setPadding(dp(22),0,0,0);
            put(copy,label("扫描文档",24,WHITE,true),W,W);space(copy,6);
            put(copy,label("自动裁边  ·  透视校正",13,0xe6ffffff,false),W,W);
            space(copy,19);
            LinearLayout go=put(copy,row(),112,36);go.setGravity(Gravity.CENTER);go.setBackground(bg(WHITE,22));
            put(go,new Art(this,CAMERA,BLUE),18,18);space(go,6);put(go,label("开始扫描",14,BLUE,true),W,W);
            click(hero,()->{create(0);camera();});
            space(body,15);
            LinearLayout tools=put(body,row(),F,111);tools.setBackground(bg(WHITE,20));pad(tools,4,0);
            put(tools,tool(PHOTO,"相册导入",BLUE,PALE,()->{create(0);pick();}),0,F,1);
            put(tools,tool(TEXT,"提取文字",0xff8352e6,0xfff2ecff,()->choose(1)),0,F,1);
            put(tools,tool(ID,"证件扫描",0xff079e91,0xffdef8f3,()->{create(2);camera();}),0,F,1);
            put(tools,tool(PDF,"图片转PDF",0xffed6747,0xffffede7,()->{create(3);pick();}),0,F,1);
            space(body,17);
            LinearLayout recent=put(body,row(),F,52);
            put(recent,label("最近扫描",18,INK,true),0,F,1);
            LinearLayout all=put(recent,row(),W,F);put(all,label("查看全部",13,MUTED,false),W,F);
            put(all,new Art(this,NEXT,MUTED),17,17);click(all,()->home(1));
        }else{
            space(body,10);
            LinearLayout tabs=put(body,row(),F,39);
            String[] names={"全部","已收藏","已识别","证件"};
            for(int i=0;i<4;i++){
                int idx=i;
                TextView t=button(names[i],i==filter?WHITE:MUTED,i==filter?BLUE:WHITE,19,()->{
                    filter=idx;
                    for(int k=0;k<4;k++){
                        TextView v=(TextView)tabs.getChildAt(k*2);
                        v.setTextColor(k==idx?WHITE:MUTED);v.setBackground(bg(k==idx?BLUE:WHITE,19));
                    }
                    refresh();
                });t.setTextSize(14);pad(t,2,0);put(tabs,t,0,F,1);if(i<3)space(tabs,7);
            }
            space(body,20);
        }
        entries=put(body,col(),F,W);refresh();space(body,22);
        LinearLayout nav=put(panel,row(),F,78);nav.setBackgroundColor(WHITE);nav.setElevation(dp(7));pad(nav,8,2);
        put(nav,tool(HOME,"首页",tab==0?BLUE:MUTED,0,()->home(0)),0,F,1);
        FrameLayout trigger=put(nav,icon(SCAN,WHITE,28,"拍照扫描",()->{create(0);camera();}),58,58);
        trigger.setBackground(bg(BLUE,29));trigger.setElevation(dp(4));
        put(nav,tool(FOLDER,"文件",tab==1?BLUE:MUTED,0,()->home(1)),0,F,1);
    }
    void refresh(){
        entries.removeAllViews();int count=0;
        boolean searching="search".equals(screen);
        for(int a=0;a<docs.size();a++){
            Doc d=docs.get(tab==0||newest?a:docs.size()-a-1);
            if(!searching&&(filter==1&&!d.star||filter==2&&d.allText().isEmpty()||filter==3&&!d.card))continue;
            if(searching&&!d.matches(query.toLowerCase(Locale.ROOT)))continue;
            if(tab==0&&!searching&&count>=4)break;
            count++;
            LinearLayout item=put(entries,row(),F,99);item.setBackground(bg(WHITE,17));
            item.setPadding(dp(12),dp(10),dp(4),dp(10));
            ImageView image=put(item,new ImageView(this),57,73);
            image.setBackground(bg(BG,7));image.setClipToOutline(true);
            image.setImageBitmap(BitmapFactory.decodeFile(store.thumb(d,d.pages.get(0)).getPath()));
            space(item,14);LinearLayout info=put(item,col(),0,W,1);
            put(info,one(d.name,16,INK,true),F,W);space(info,9);
            put(info,one(date("MM月dd日 HH:mm",d.time)+"   ·   "+d.pages.size()+" 页"+(d.allText().isEmpty()?"":"   ·   已识别"),12,MUTED,false),F,W);
            if(d.star)put(item,new Art(this,STAR,0xffffaa32),17,17);
            put(item,icon(MORE,MUTED,22,"文档选项",()->options(d,false)),42,50);
            click(item,()->{doc=d;page=0;ocrOnImport=false;detail();});
            space(entries,10);
        }
        if(count==0){
            LinearLayout empty=put(entries,col(),F,W);empty.setGravity(Gravity.CENTER);empty.setBackground(bg(WHITE,19));
            space(empty,12);put(empty,new Art(this,"empty",BLUE),86,86);
            put(empty,label(searching?"没有匹配的文件":filter==0?"还没有扫描件":"此分类暂无文件",16,INK,true),W,W);
            space(empty,6);
            put(empty,label(searching?"换个文件名或识别内容试试":"扫描的文件会保存在这部手机上",13,MUTED,false),W,W);
            if(!searching&&filter==0){
                space(empty,15);TextView demo=button("体验 AI 识字",BLUE,PALE,18,()->{create(1);doc.name="城市自然观察计划 · 示例";importPages(Collections.emptyList(),true);});
                demo.setTextSize(13);put(empty,demo,126,36);
            }
            space(empty,23);
        }
    }
    void search(){
        start("search",BG,()->home(tab));
        LinearLayout b=put(panel,row(),F,68);pad(b,9,8);
        put(b,icon(BACK,INK,24,"返回",back),43,F);
        EditText box=put(b,new EditText(this),0,46,1);
        box.setBackground(bg(WHITE,15));pad(box,15,0);box.setHint("搜索文件名或识别文字");box.setTextSize(15);box.setSingleLine();
        put(b,icon(CLOSE,MUTED,20,"清空",()->box.setText("")),42,F);
        entries=scroll(panel,19);query="";refresh();
        box.addTextChangedListener(new TextWatcher(){
            public void onTextChanged(CharSequence s,int a,int b,int c){query=s.toString().trim();refresh();}
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable e){}
        });
        box.requestFocus();box.postDelayed(()->((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(box,0),150);
    }
    void options(Doc d,boolean opened){
        sheet(d.name,new String[]{"重命名",d.star?"取消收藏":"收藏文件","分享 PDF","删除文件"},i->{
            if(i==0)rename(d,opened);
            if(i==1){d.star=!d.star;persist(d,()->{if(opened)detail();else refresh();});}
            if(i==2)export(d,0,true);
            if(i==3)confirm("删除文件？","“"+d.name+"”的所有页面和识别结果都将被删除。","删除",()->{
                task("正在删除",()->{store.delete(d);return true;},v->home(tab));
            });
        });
    }
    void rename(Doc d,boolean opened){
        EditText input=new EditText(this);input.setSingleLine();input.setText(d.name);input.selectAll();
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(64)});
        FrameLayout layout=new FrameLayout(this);layer(layout,input,F,58,Gravity.CENTER);pad(layout,22,4);
        new AlertDialog.Builder(this).setTitle("重命名").setView(layout).setNegativeButton("取消",null)
            .setPositiveButton("保存",(dlg,i)->{
                String name=input.getText().toString().trim();
                if(name.isEmpty()){toast("文件名不能为空");return;}
                d.name=name;persist(d,()->{if(opened)detail();else refresh();});
            }).show();
    }
    void persist(Doc d,Runnable next){
        try{store.save(d);next.run();}catch(Exception e){error(e);}
    }

    void create(int what){
        mode=what;ocrOnImport=what==1;page=0;
        doc=new Doc((what==2?"证件 ":"扫描 ")+date("yyyyMMdd HHmmss",System.currentTimeMillis()),what==2);
    }
    void choose(int what){
        create(what);
        sheet("提取图片中的中英文文字",
            new String[]{"拍照扫描","相册导入"},i->{if(i==0)camera();else pick();});
    }
    void pick(){album.launch(new String[]{"image/*"});}
    void camera(){
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            permission.launch(Manifest.permission.CAMERA);return;
        }
        start("camera",0xff10182a,()->{if(doc.pages.isEmpty())home(tab);else detail();});
        capture=new CameraScreen(this);capture.show();
    }
    void importPages(List<Uri> uris,boolean demo){
        if(doc==null)create(0);
        if(doc.card&&!demo){new CardFlow(this,uris).load();return;}
        Doc next=doc.copy();int index=next.pages.size();
        boolean recognize=ocrOnImport;
        task(uris.size()>1?"正在处理 "+uris.size()+" 张图片":"正在校正文档",()->{
            int skipped=0;
            if(demo){
                Bitmap b=Images.sample();
                try{store.add(next,b,1,true);}finally{b.recycle();}
            }else for(Uri uri:uris){
                Bitmap b=null;
                try{
                    b=Images.load(getContentResolver(),uri);
                    store.add(next,b,mode==3?0:1,mode!=3);
                }catch(IOException|SecurityException ex){skipped++;}
                finally{
                    if(b!=null)b.recycle();
                    if("file".equals(uri.getScheme())&&uri.getPath()!=null){
                        File tmp=new File(uri.getPath());
                        if(getCacheDir().equals(tmp.getParentFile())&&tmp.getName().startsWith("capture-"))tmp.delete();
                    }
                }
            }
            if(index==next.pages.size())throw new IOException("无法导入图片，请尝试其他照片或检查可用空间");
            store.save(next);
            return skipped;
        },skipped->{
            doc=next;page=index;ocrOnImport=false;detail();
            if(skipped>0)toast(skipped+" 张图片未能导入");
            if(recognize)recognize(doc.pages.size()>1);
            else if(mode==3&&index==0)export(doc,0,false);
        });
    }
    Page current(){return doc.pages.get(page);}
    void detail(){
        start("detail",BG,()->home(tab));
        LinearLayout b=bar(doc.name,false);
        click(b.getChildAt(1),()->rename(doc,true));
        put(b,icon(STAR,doc.star?0xffffaa32:MUTED,22,"收藏",()->{doc.star=!doc.star;persist(doc,this::detail);}),42,F);
        put(b,icon(MORE,INK,22,"文件选项",()->options(doc,true)),42,F);
        FrameLayout frame=put(panel,new FrameLayout(this),F,0,1);pad(frame,20,8);
        ImageView image=layer(frame,new ImageView(this),F,F,Gravity.CENTER);
        try{image.setImageBitmap(Images.read(store.file(doc,current().image),1480));}catch(IOException e){error(e);}
        image.setContentDescription("放大查看第 "+(page+1)+" 页");
        click(image,this::zoom);
        if(doc.card){
            TextView info=put(panel,label(doc.pages.size()%2==1?"点击加页添加反面，导出时正反面同页":"导出为 A4，每张纸排两面证件",13,MUTED,false),F,31);
            info.setGravity(Gravity.CENTER);
        }
        LinearLayout pages=put(panel,row(),F,52);pages.setGravity(Gravity.CENTER);
        FrameLayout prev=put(pages,icon(BACK,INK,19,"上一页",()->{if(page>0){page--;detail();}}),46,F);
        if(page==0)prev.setAlpha(.25f);
        TextView number=put(pages,button((page+1)+" / "+doc.pages.size(),INK,WHITE,17,this::pageMenu),W,34);
        number.setTextSize(13);pad(number,18,0);
        FrameLayout next=put(pages,icon(NEXT,INK,19,"下一页",()->{if(page<doc.pages.size()-1){page++;detail();}}),46,F);
        if(page>=doc.pages.size()-1)next.setAlpha(.25f);
        LinearLayout footer=put(panel,col(),F,W);pad(footer,17,10);footer.setBackground(bg(WHITE,20));
        LinearLayout row=put(footer,row(),F,69);
        put(row,tool(ADD,"加页",INK,0,()->{
            mode=doc.card?2:0;ocrOnImport=false;
            if(doc.card)camera();
            else sheet("向文档添加页面",new String[]{"继续拍照","相册导入"},i->{if(i==0)camera();else pick();});
        }),0,F,1);
        put(row,tool(EDIT,"裁剪滤镜",INK,0,this::edit),0,F,1);
        put(row,tool(TEXT,current().text.isEmpty()?"AI 识字":"查看文字",BLUE,0,()->{
            if(!current().text.isEmpty())textPage();
            else if(doc.pages.size()==1)recognize(false);
            else sheet("提取文字",new String[]{"识别当前页","识别全部未识别页"},i->recognize(i==1));
        }),0,F,1);
        put(row,tool(FOLDER,"管理页面",INK,0,this::pageMenu),0,F,1);
        space(footer,7);
        LinearLayout actions=put(footer,row(),F,50);
        put(actions,button("分享",BLUE,PALE,15,()->format(true)),0,F,1);space(actions,11);
        put(actions,primary("导出文件",()->format(false)),0,F,2);
        space(footer,4);
    }
    void zoom(){
        start("zoom",0xff10182a,this::detail);bar("双指缩放",true);
        ZoomView zoom=put(panel,new ZoomView(this),F,0,1);
        try{zoom.setImageBitmap(Images.read(store.file(doc,current().image),2500));}catch(IOException e){error(e);}
    }
    void pageMenu(){
        List<String> items=new ArrayList<>();
        if(page>0)items.add("向前移动一页");
        if(page+1<doc.pages.size())items.add("向后移动一页");
        items.add("删除当前页");
        sheet("第 "+(page+1)+" 页，共 "+doc.pages.size()+" 页",items.toArray(new String[0]),i->{
            if(i==items.size()-1){
                confirm("确定删除当前页？",doc.pages.size()==1?"这是最后一页，删除后整个文件将被移除。":"此页图片和识别结果将被删除。","删除",()->{
                    if(doc.pages.size()==1){
                        try{store.delete(doc);home(tab);}catch(IOException e){error(e);}
                    }else{
                        Doc copy=doc.copy();copy.pages.remove(page);
                        persist(copy,()->{doc=copy;page=Math.min(page,copy.pages.size()-1);detail();});
                    }
                });
            }else{
                int pos=page+(items.get(i).startsWith("向前")?-1:1);
                Doc copy=doc.copy();Collections.swap(copy.pages,pos,page);
                persist(copy,()->{doc=copy;page=pos;detail();});
            }
        });
    }
    void edit(){
        Page p=current();
        task("正在载入原图",()->{
            Bitmap src=Images.read(store.file(doc,p.source),2500);
            Bitmap b=Images.rotate(src,p.rotation);if(src!=b)src.recycle();return b;
        },b->crop(b,p));
    }
    void crop(Bitmap b,Page p){
        int[] selected={p.filter},turns={p.rotation};
        start("edit",0xff121b30,this::detail);
        LinearLayout top=bar("编辑扫描件",true);
        FrameLayout frame=put(panel,new FrameLayout(this),F,0,1);
        CropView view=layer(frame,new CropView(this,b,p.corners.clone()),F,F,Gravity.CENTER);
        ZoomView preview=layer(frame,new ZoomView(this),F,F,Gravity.CENTER);
        preview.setVisibility(View.GONE);
        preview.setContentDescription("预览处理结果，可双击放大");
        TextView hint=put(panel,label("拖动四角调整范围，点滤镜预览",13,0xffb6c3d8,false),F,32);
        hint.setGravity(Gravity.CENTER);
        LinearLayout options=put(panel,row(),F,45);pad(options,16,0);
        Switch cleanup=put(options,new Switch(this),W,F);
        cleanup.setText("净化页角 ");cleanup.setTextColor(WHITE);cleanup.setTextSize(14);
        boolean[] enabled={p.clean},syncing={false};
        CornerCut[] manual={p.cut},detected={null};
        float[][] geometry={view.q.clone()};
        cleanup.setContentDescription("净化页角，自动去除长尾夹和翻页痕迹");
        space(options,10);
        LinearLayout intensity=put(options,row(),0,F,1);
        put(intensity,label("浅",12,WHITE,false),W,F);
        SeekBar ink=put(intensity,new SeekBar(this),0,F,1);
        ink.setMax(100);ink.setProgress(p.ink);ink.setContentDescription("黑白浓度");
        put(intensity,label("深",12,WHITE,false),W,F);
        TextView adjust=put(options,one("手动去翻页",13,WHITE,true),0,38,1);
        adjust.setGravity(Gravity.CENTER);
        adjust.setBackground(bg(0xff304569,13));
        LinearLayout filters=put(panel,row(),F,52);pad(filters,15,6);

        Runnable refreshControls=()->{
            boolean available=selected[0]==1||selected[0]==2;
            syncing[0]=true;cleanup.setChecked(enabled[0]&&available);syncing[0]=false;
            intensity.setVisibility(selected[0]==2?View.VISIBLE:View.GONE);
            adjust.setText(manual[0]==null?"手动去翻页":"调整翻页范围");
            adjust.setTextSize(selected[0]==2?12:14);
            for(int k=0;k<4;k++)filters.getChildAt(k*2).setBackground(bg(k==selected[0]?BLUE:0xff29354d,13));
        };
        Runnable reset=()->{
            preview.setImageDrawable(null);preview.setVisibility(View.GONE);
            view.setVisibility(View.VISIBLE);view.invalidate();
            hint.setText("正在裁剪原图 · 点滤镜查看处理结果");
        };
        Runnable checkGeometry=()->{
            if(!Arrays.equals(geometry[0],view.q)){
                if(manual[0]!=null)toast("裁剪范围已变，请重新调整翻页范围");
                manual[0]=null;detected[0]=null;geometry[0]=view.q.clone();
            }
        };
        Runnable render=()->{
            checkGeometry.run();
            refreshControls.run();
            int mode=selected[0],density=ink.getProgress();
            boolean clear=cleanup.isChecked();
            float[] q=view.q.clone();
            preview.setImageDrawable(null);
            Corners.Report report=new Corners.Report();
            task("正在处理扫描件",()->Images.render(view.image,q,mode,clear,density,manual[0],report),result->{
                view.setVisibility(View.GONE);preview.setVisibility(View.VISIBLE);
                preview.setImageBitmap(result);preview.post(preview::fit);
                if(clear)detected[0]=report.fold;
                if(!clear)hint.setText("净化已关闭 · 双击放大核对");
                else if(manual[0]!=null)hint.setText("已按手动范围去翻页 · 双击放大核对");
                else if(report.fold!=null)hint.setText("已清除翻页 · 双击放大核对");
                else if(report.clip)hint.setText("已清除边夹 · 可手动去翻页");
                else hint.setText("未识别到翻页，可点「手动去翻页」");
            });
        };
        click(adjust,()->{
            checkGeometry.run();
            float[] q=view.q.clone();
            task("正在载入页角",()->Images.render(view.image,q,0,false,0),raw->
                FoldView.show(this,raw,manual[0]!=null?manual[0]:detected[0],cut->{
                    manual[0]=cut;enabled[0]=true;
                    if(selected[0]!=2)selected[0]=1;
                    render.run();
                }));
        });
        for(int i=0;i<4;i++){
            int idx=i;
            TextView t=button(Images.FILTERS[i],WHITE,0xff29354d,13,()->{
                selected[0]=idx;render.run();
            });
            put(filters,t,0,F,1);if(i!=3)space(filters,9);
        }
        refreshControls.run();
        cleanup.setOnCheckedChangeListener((check,on)->{
            if(syncing[0])return;
            enabled[0]=on;
            if(on&&selected[0]!=2)selected[0]=1;
            render.run();
        });
        ink.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int value,boolean user){
                if(user)hint.setText("黑白浓度  "+value+"%");
            }
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){render.run();}
        });
        LinearLayout tools=put(panel,row(),F,82);pad(tools,12,4);
        put(tools,tool(CROP,"裁剪",WHITE,0,reset),0,F,1);
        put(tools,tool(SCAN,"自动裁边",WHITE,0,()->{
            task("正在查找纸张边缘",()->Images.detect(view.image),found->{
                view.q=found;
                if(Arrays.equals(found,Edges.whole())){
                    reset.run();hint.setText("纸边不明显，已保留完整画面，可拖动四角");
                }else render.run();
            });
        }),0,F,1);
        put(tools,tool(PHOTO,"完整画面",WHITE,0,()->{reset.run();view.q=Edges.whole();}),0,F,1);
        put(tools,tool(ROTATE,"旋转",WHITE,0,()->{
            checkGeometry.run();turns[0]=(turns[0]+1)%4;
            Bitmap src=view.image;view.image=Images.rotate(src,1);src.recycle();view.q=Edges.rotate(view.q);
            geometry[0]=view.q.clone();detected[0]=null;
            if(manual[0]!=null)manual[0]=manual[0].rotate();
            render.run();
        }),0,F,1);
        put(top,button("完成",WHITE,BLUE,20,()->{
            checkGeometry.run();
            boolean clean=cleanup.isChecked();
            int density=ink.getProgress();
            boolean same=turns[0]==p.rotation&&Arrays.equals(view.q,p.corners)&&selected[0]==p.filter
                    &&clean==p.clean&&density==p.ink&&Objects.equals(p.cut,manual[0]);
            if(same&&(!clean||p.cleanRevision>=Page.CLEAN_REVISION)){detail();return;}
            Runnable commit=()->{
                Doc copy=doc.copy();Page pageCopy=copy.pages.get(page);
                pageCopy.corners=view.q.clone();pageCopy.rotation=turns[0];pageCopy.filter=selected[0];
                if(!same)pageCopy.text="";
                pageCopy.clean=clean;pageCopy.ink=density;pageCopy.cut=manual[0];
                pageCopy.cleanRevision=Page.CLEAN_REVISION;
                preview.setImageDrawable(null);
                task("正在保存扫描件",()->{
                    Bitmap bm=Images.render(view.image,pageCopy.corners,pageCopy.filter,clean,density,
                            pageCopy.cut,new Corners.Report());
                    try{store.setImage(copy,pageCopy,bm);store.save(copy);}finally{bm.recycle();}
                    return copy;
                },saved->{doc=saved;detail();});
            };
            if(!same&&!p.text.isEmpty())confirm("更新扫描件？","修改图片后将清空本页已有的识别文字，需要重新识别。","更新",commit);
            else commit.run();
        }),78,38);
        render.run();
    }

    void recognize(boolean all){
        Doc copy=doc.copy();int focus=page;
        task(all?"正在逐页识别文字":"正在本机识别文字",()->{
            TextRecognizer recognizer=TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());
            try{
                for(int i=0;i<copy.pages.size();i++){
                    Page p=copy.pages.get(i);
                    if(all?!p.text.trim().isEmpty():i!=focus)continue;
                    Bitmap bitmap=Images.read(store.file(copy,p.image),2400);
                    try{
                        Text result=Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap,0)),90,TimeUnit.SECONDS);
                        p.text=result.getText().trim();
                    }finally{bitmap.recycle();}
                }
            }finally{recognizer.close();}
            store.save(copy);return copy;
        },d->{
            doc=d;
            if(current().text.isEmpty()){
                toast("此页未识别到文字，请尝试旋转图片或调整裁剪范围");
                if(!all){detail();return;}
            }
            textPage();
        });
    }
    boolean saveText(){
        if(transcript==null||doc==null)return true;
        Page p=current();String updated=transcript.getText().toString();
        if(p.text.equals(updated))return true;
        String before=p.text;
        try{p.text=updated;store.save(doc);return true;}
        catch(Exception e){p.text=before;error(e);return false;}
    }
    void textPage(){
        start("text",BG,()->{if(saveText())detail();});
        LinearLayout top=bar("识别结果",false);
        put(top,button("完成",BLUE,PALE,18,back),72,37);
        LinearLayout body=put(panel,col(),F,0,1);pad(body,16,6);
        LinearLayout info=put(body,row(),F,46);
        put(info,new Art(this,SHIELD,0xff079e91),18,18);space(info,6);
        put(info,one("本地识别",13,MUTED,false),0,F,1);
        if(doc.pages.size()>1){
            put(info,icon(BACK,page>0?INK:0xffadb5c6,18,"上一页",()->{if(page>0&&saveText()){page--;textPage();}}),34,44);
            put(info,label((page+1)+" / "+doc.pages.size(),13,INK,true),W,F);
            put(info,icon(NEXT,page+1<doc.pages.size()?INK:0xffadb5c6,18,"下一页",()->{if(page<doc.pages.size()-1&&saveText()){page++;textPage();}}),34,44);
        }
        ZoomView original=put(body,new ZoomView(this),F,0,.85f);
        original.setVisibility(View.GONE);
        original.setContentDescription("扫描件，可双击或双指缩放");
        TextView compare=put(info,button("对照原图",BLUE,PALE,15,()->{}),W,31);
        compare.setTextSize(13);
        click(compare,()->{
            boolean show=original.getVisibility()!=View.VISIBLE;
            if(show&&original.getDrawable()==null){
                try{original.setImageBitmap(Images.read(store.file(doc,current().image),1600));}
                catch(IOException e){error(e);return;}
            }
            original.setVisibility(show?View.VISIBLE:View.GONE);
            compare.setText(show?"收起原图":"对照原图");
            if(show){hideIme();original.post(original::fit);}
        });
        transcript=put(body,new EditText(this),F,0,1);pad(transcript,18,17);
        transcript.setBackground(bg(WHITE,17));transcript.setGravity(Gravity.TOP|Gravity.START);
        transcript.setTextColor(INK);transcript.setTextSize(17);transcript.setText(current().text);
        transcript.setHint("此页暂无文字，可点击下方识别");transcript.setLineSpacing(dp(5),1.1f);
        LinearLayout tools=put(body,row(),F,77);
        put(tools,tool(ROTATE,"重新识别",INK,0,()->{
            if(!saveText())return;
            if(current().text.isEmpty())recognize(false);
            else confirm("重新识别本页？","现有文字会被新的识别结果替换。","继续",()->recognize(false));
        }),0,F,1);
        if(doc.pages.size()>1)put(tools,tool(TEXT,"识别剩余页",INK,0,()->{if(saveText())recognize(true);}),0,F,1);
        put(tools,tool(COPY,"复制本页",INK,0,()->{
            String content=transcript.getText().toString();
            if(content.isEmpty()){toast("此页暂无文字");return;}
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(doc.name,content));toast("已复制");
        }),0,F,1);
        put(tools,tool(SHARE,"导出 TXT",BLUE,0,()->{if(saveText())export(doc,2,false);}),0,F,1);
    }
    void format(boolean share){
        String txt=doc.allText().isEmpty()?"TXT 文字（先识别）":"TXT 已识别文字";
        sheet(share?"选择分享格式":"保存到手机",new String[]{doc.card?"PDF 证件排版（A4）":"PDF 全部页面","JPG 当前页面",txt},i->{
            if(i==2&&doc.allText().isEmpty())recognize(true);
            else export(doc,i,share);
        });
    }
    static void copyStream(InputStream in,OutputStream out)throws IOException{
        byte[] bytes=new byte[32768];int len;
        while((len=in.read(bytes))!=-1)out.write(bytes,0,len);
    }
    void export(Doc d,int kind,boolean share){
        if(kind==2&&d.allText().trim().isEmpty()){toast("没有可导出的文字");return;}
        String mime=kind==0?"application/pdf":kind==1?"image/jpeg":"text/plain";
        String suffix=kind==0?".pdf":kind==1?"-"+(page+1)+".jpg":".txt";
        String name=d.name.replaceAll("[^\\p{L}\\p{N}._ -]","_")+suffix;
        File dir=new File(getCacheDir(),"exports");
        File target=new File(dir,name);
        task("正在生成文件",()->{
            if(!dir.exists()&&!dir.mkdirs())throw new IOException("文件夹创建失败");
            if(kind==0)Pdf.export(store,d,target);
            else try(OutputStream out=new FileOutputStream(target)){
                if(kind==1){
                    try(InputStream in=new FileInputStream(store.file(d,d.pages.get(page).image))){copyStream(in,out);}
                }else out.write(d.allText().getBytes(StandardCharsets.UTF_8));
            }
            return target;
        },file->{
            try{
                if(share){
                    Uri uri=FileProvider.getUriForFile(this,getPackageName()+".files",file);
                    Intent send=new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    send.setClipData(ClipData.newUri(getContentResolver(),name,uri));
                    startActivity(Intent.createChooser(send,"分享文件"));
                }else{
                    exportFile=file;
                    saveAs.launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,name));
                }
            }catch(ActivityNotFoundException e){toast("未找到可用的文件管理器");}
        });
    }
}
