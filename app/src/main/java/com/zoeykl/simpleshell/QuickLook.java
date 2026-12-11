package com.zoeykl.simpleshell;

import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

final class QuickLook extends LinearLayout {
    private final Desk desk;
    private final Explorer.Entry entry;
    private final FrameLayout content;
    private final TextView summary;
    private final boolean pdf;
    private final boolean quick;
    private int pageCount,page,request;
    private File cachedPdf;
    private volatile boolean closed;

    static void open(Desk desk,Explorer.Entry entry,boolean quick){
        if(quick)for(Desk.Pane existing:new java.util.ArrayList<>(desk.panes))
            if(existing.body instanceof QuickLook&&((QuickLook)existing.body).quick){
                QuickLook old=(QuickLook)existing.body;
                boolean same=old.entry.file!=null?old.entry.file.equals(entry.file):old.entry.uri.equals(entry.uri);
                existing.close();
                if(same)return;
            }
        desk.pane((quick?"Quick Look — ":"")+entry.name,new QuickLook(desk,entry,quick),680,504,-1);
    }

    private QuickLook(Desk desk,Explorer.Entry entry,boolean quick){
        super(desk.c);this.desk=desk;this.entry=entry;this.quick=quick;
        setOrientation(VERTICAL);
        pdf="application/pdf".equals(entry.mime)||"pdf".equals(Explorer.ext(entry.name));
        LinearLayout toolbar=desk.row(false);
        toolbar.setBackground(new Glass(Glass.BAR,desk.dp(4)));
        summary=desk.label("Loading preview…",14);
        toolbar.addView(summary,desk.flex());
        if(pdf){
            toolbar.addView(desk.button("Previous",()->step(-1)),desk.dp(88),-1);
            toolbar.addView(desk.button("Next",()->step(1)),desk.dp(68),-1);
        }
        if(entry.mime.startsWith("image/"))toolbar.addView(desk.button("Edit image…",()->GalleryPane.edit(desk,entry)),desk.dp(110),-1);
        addView(toolbar,-1,desk.dp(40));
        content=new FrameLayout(desk.c);
        addView(content,desk.fill());
        renderPage();
    }

    static InputStream stream(Home home,Explorer.Entry entry)throws IOException{
        InputStream in=entry.file!=null?new FileInputStream(entry.file):home.getContentResolver().openInputStream(entry.uri);
        if(in==null)throw new IOException("File is unavailable.");
        return in;
    }

    static Bitmap image(Home home,Explorer.Entry entry,int limit)throws IOException{
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        try(InputStream in=stream(home,entry)){BitmapFactory.decodeStream(in,null,opts);}
        opts.inSampleSize=1;
        while(Math.max(opts.outHeight,opts.outWidth)/opts.inSampleSize>limit)opts.inSampleSize*=2;
        opts.inJustDecodeBounds=false;
        try(InputStream in=stream(home,entry)){
            Bitmap image=BitmapFactory.decodeStream(in,null,opts);
            if(image==null)throw new IOException("Android could not decode this image.");
            return image;
        }
    }

    private ParcelFileDescriptor pdfFile()throws IOException {
        if(entry.file!=null)return ParcelFileDescriptor.open(entry.file,ParcelFileDescriptor.MODE_READ_ONLY);
        if(cachedPdf==null){
            File cache=File.createTempFile("preview-", ".pdf",desk.h.getCacheDir());
            try(InputStream in=stream(desk.h,entry);OutputStream out=new FileOutputStream(cache)){
                byte[] bytes=new byte[65536];
                long total=0;
                for(int n;(n=in.read(bytes))>=0;){
                    total+=n;
                    if(total>48L*1024*1024)throw new IOException("This provider PDF exceeds the 48 MiB preview limit.");
                    out.write(bytes,0,n);
                }
            }catch(IOException|RuntimeException e){cache.delete();throw e;}
            cachedPdf=cache;
        }
        return ParcelFileDescriptor.open(cachedPdf,ParcelFileDescriptor.MODE_READ_ONLY);
    }

    private void step(int delta){
        int next=page+delta;
        if(next>=0&&next<pageCount){page=next;renderPage();}
    }

    private void renderPage(){
        int version=++request,index=page;
        desk.h.worker.execute(()->{
            if(closed)return;
            Bitmap bitmap=null;
            String text=null,detail=entry.name;
            int pages=0;
            try{
                if(pdf){
                    ParcelFileDescriptor fd=pdfFile();
                    PdfRenderer opened;
                    try{opened=new PdfRenderer(fd);}
                    catch(Exception e){fd.close();throw e;}
                    try(PdfRenderer renderer=opened;PdfRenderer.Page print=renderer.openPage(index)){
                        pages=renderer.getPageCount();
                        float factor=Math.min(2f,1500f/Math.max(print.getWidth(),print.getHeight()));
                        bitmap=Bitmap.createBitmap(Math.max(1,Math.round(print.getWidth()*factor)),
                                Math.max(1,Math.round(print.getHeight()*factor)),Bitmap.Config.ARGB_8888);
                        bitmap.eraseColor(Color.WHITE);print.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    }
                    detail="Page "+(index+1)+" of "+pages;
                }else if(entry.mime.startsWith("image/")){
                    bitmap=image(desk.h,entry,1800);
                }else if(entry.mime.startsWith("text/")||java.util.Arrays.asList("json","xml","log","ini","md","java","csv").contains(Explorer.ext(entry.name))){
                    ByteArrayOutputStream out=new ByteArrayOutputStream();
                    try(InputStream in=stream(desk.h,entry)){
                        byte[] bytes=new byte[8192];
                        while(out.size()<262144){
                            int n=in.read(bytes,0,Math.min(bytes.length,262144-out.size()));
                            if(n<0)break;
                            out.write(bytes,0,n);
                        }
                    }
                    text=new String(out.toByteArray(),StandardCharsets.UTF_8)+(out.size()==262144?"\n\nPreview truncated.":"");
                }else text=Explorer.kind(entry)+"\n\n"+(entry.folder?"Folder":Explorer.size(entry.bytes));
            }catch(Exception e){
                if(bitmap!=null){bitmap.recycle();bitmap=null;}
                text="Preview unavailable. "+String.valueOf(e.getMessage());
            }
            final Bitmap frame=bitmap;
            final String copy=text,title=detail;
            final int total=pages;
            desk.h.runOnUiThread(()->{
                if(closed||version!=request){if(frame!=null)frame.recycle();return;}
                content.removeAllViews();pageCount=total;summary.setText(title);
                if(frame!=null){
                    ImageView preview=new ImageView(desk.c);preview.setImageBitmap(frame);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    content.addView(preview,new FrameLayout.LayoutParams(-1,-1));
                }else{
                    TextView preview=desk.label(copy==null?"No preview available.":copy,14);preview.setTextIsSelectable(true);
                    content.addView(desk.scroll(preview),new FrameLayout.LayoutParams(-1,-1));
                }
            });
        });
    }

    boolean isQuick(){return quick;}

    @Override protected void onDetachedFromWindow(){
        closed=true;
        if(!desk.h.worker.isShutdown())desk.h.worker.execute(()->{if(cachedPdf!=null)cachedPdf.delete();});
        super.onDetachedFromWindow();
    }
}
