package cn.shiye.scanner;

import android.graphics.BitmapFactory;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import static cn.shiye.scanner.Library.*;

/** Stream encoded JPEGs into A4 pages without rasterizing the entire document. */
final class Pdf {
    private final ArrayList<Long> offsets=new ArrayList<>();
    private final OutputStream out;
    private long pos=0;
    private Pdf(OutputStream out){this.out=out;}
    private void write(String s)throws IOException{
        byte[] b=s.getBytes(StandardCharsets.ISO_8859_1);out.write(b);pos+=b.length;
    }
    private void begin(int i)throws IOException{
        if(i!=offsets.size()+1)throw new IOException("PDF 页码错误");
        offsets.add(pos);write(i+" 0 obj\n");
    }
    private void end()throws IOException{write("\nendobj\n");}
    static void export(Library store,Doc d,File target)throws IOException{
        try(OutputStream out=new BufferedOutputStream(new FileOutputStream(target))){
            new Pdf(out).writeDocument(store,d);
        }
    }
    private void writeDocument(Library store,Doc d)throws IOException{
        write("%PDF-1.4\n%âãÏÓ\n");
        int group=d.card?2:1,n=d.pages.size(),count=(n+group-1)/group;
        int imgBase=3+2*count;
        begin(1);write("<< /Type /Catalog /Pages 2 0 R >>");end();
        begin(2);write("<< /Type /Pages /Count "+count+" /Kids [");
        for(int i=0;i<count;i++)write((3+2*i)+" 0 R ");
        write("] >>");end();
        for(int i=0;i<count;i++){
            int id=3+i*2;
            begin(id);
            StringBuilder content=new StringBuilder();
            write("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /XObject << ");
            for(int j=i*group;j<Math.min(n,i*group+group);j++){
                write("/Im"+j+" "+(imgBase+j)+" 0 R ");
                BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
                BitmapFactory.decodeFile(store.file(d,d.pages.get(j).image).getPath(),o);
                if(o.outWidth<=0||o.outHeight<=0)throw new IOException("文档图片损坏");
                double scale=Math.min(559.0/o.outWidth,806.0/o.outHeight);
                double w=d.card?242.65:o.outWidth*scale,h=d.card?153.07:o.outHeight*scale;
                double x=(595-w)/2,y=d.card?(j%2==0?462:226):(842-h)/2;
                content.append(String.format(Locale.US,"q %.3f 0 0 %.3f %.3f %.3f cm /Im%d Do Q\n",w,h,x,y,j));
            }
            write(">> >> /Contents "+(id+1)+" 0 R >>");end();
            begin(id+1);write("<< /Length "+content.length()+" >>\nstream\n"+content+"endstream");end();
        }
        byte[] buf=new byte[32768];
        for(int i=0;i<n;i++){
            File file=store.file(d,d.pages.get(i).image);
            BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(file.getPath(),o);
            begin(imgBase+i);
            write("<< /Type /XObject /Subtype /Image /Width "+o.outWidth+" /Height "+o.outHeight+
                " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length "+file.length()+" >>\nstream\n");
            try(InputStream in=new FileInputStream(file)){
                for(int read;(read=in.read(buf))!=-1;){out.write(buf,0,read);pos+=read;}
            }
            write("\nendstream");end();
        }
        long xref=pos;int size=offsets.size()+1;
        write("xref\n0 "+size+"\n0000000000 65535 f \n");
        for(long off:offsets)write(String.format(Locale.US,"%010d 00000 n \n",off));
        write("trailer\n<< /Size "+size+" /Root 1 0 R >>\nstartxref\n"+xref+"\n%%EOF\n");
    }
}
