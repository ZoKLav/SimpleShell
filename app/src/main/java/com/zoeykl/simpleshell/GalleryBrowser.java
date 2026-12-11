package com.zoeykl.simpleshell;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.text.*;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.*;
import java.util.concurrent.*;

final class GalleryBrowser extends LinearLayout {
    static final int PICK_FOLDER=45,MEDIA_ACCESS=46;
    private final Desk desk;
    private final GalleryLibrary library;
    private final ExecutorService thumbnails=Executors.newFixedThreadPool(2);
    private final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(5*1024*1024){
        @Override protected int sizeOf(String key,Bitmap bitmap){return bitmap.getAllocationByteCount();}
    };
    private final FrameLayout content;
    private final LinearLayout toolbar;
    private final TextView albums,back,title,filter;
    private final EditText search;
    private final ArrayList<GalleryLibrary.Media> visible=new ArrayList<>();
    private final ArrayList<GalleryLibrary.Folder> trail=new ArrayList<>();
    private final TextView message;
    private final GridView grid;
    private GalleryLibrary.Feed feed;
    private String groupName="";
    private int selection=-1,kind,generation,viewerGeneration;
    private boolean closed,newest=true,showViewer;
    private Future<?> scan;
    private GalleryVideo video;

    static GalleryBrowser find(Desk desk){
        for(Desk.Pane pane:desk.panes)if(pane.body instanceof GalleryBrowser)return (GalleryBrowser)pane.body;
        return null;
    }
    static void open(Desk desk){
        for(Desk.Pane pane:desk.panes){
            if(pane.body instanceof GalleryBrowser){
                desk.dismissMenu();pane.focusPane();return;
            }
        }
        desk.pane("SimpleGallery",new GalleryBrowser(desk),866,540,-1);
    }

    static void granted(Desk desk,Intent result){
        Uri uri=result.getData();
        if(uri==null)return;
        try{
            int read=result.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION;
            if(read==0)throw new SecurityException();
            desk.h.getContentResolver().takePersistableUriPermission(uri,read);
            open(desk);
            GalleryBrowser browser=find(desk);
            GalleryLibrary.Folder folder=browser.library.rootForTree(uri);
            if(folder==null)browser.reload();
            else browser.scope(Collections.singletonList(folder));
        }catch(RuntimeException e){desk.info("SimpleGallery","Android did not grant access to that folder.");}
    }

    private GalleryBrowser(Desk desk){
        super(desk.c);this.desk=desk;library=new GalleryLibrary(desk.h);
        setOrientation(VERTICAL);
        toolbar=desk.row(false);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setBackground(new Glass(Glass.BAR,desk.dp(5)));
        back=desk.center("‹",this::back);
        back.setContentDescription("Back to gallery");
        toolbar.addView(back,desk.dp(39),-1);
        title=desk.label("All media",16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);
        toolbar.addView(title,desk.flex());
        albums=desk.button("Folders",this::folders);toolbar.addView(albums,desk.dp(73),-1);
        filter=desk.button("All media",this::filters);toolbar.addView(filter,desk.dp(82),-1);
        addView(toolbar,-1,desk.dp(44));

        search=new EditText(desk.c);
        search.setTextColor(desk.ink);search.setHintTextColor(0xffcbbfc3);
        search.setSingleLine();search.setTextSize(14);search.setHint("Search images and videos");
        search.setPadding(desk.dp(10),0,desk.dp(10),0);
        search.setBackground(new Glass(Glass.WELL,desk.dp(4)));
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable value){if(!showViewer)rebuild();}
        });
        addView(search,-1,desk.dp(40));

        content=new FrameLayout(desk.c);
        addView(content,desk.fill());
        grid=new GridView(desk.c);
        grid.setNumColumns(GridView.AUTO_FIT);grid.setColumnWidth(desk.dp(129));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(desk.dp(6));grid.setHorizontalSpacing(desk.dp(6));
        grid.setPadding(desk.dp(6),desk.dp(6),desk.dp(6),desk.dp(6));
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent,child,index,id)->view(index));
        grid.setOnItemLongClickListener((parent,child,index,id)->{
            GalleryLibrary.Media item=visible.get(index);mediaActions(item);return true;
        });
        message=desk.label("Reading your media library…",14);
        message.setGravity(Gravity.CENTER);
        content.addView(grid,new FrameLayout.LayoutParams(-1,-1));
        content.addView(message,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout footer=desk.row(false);
        footer.addView(desk.button("Add folder…",this::pick),desk.flex());
        footer.addView(desk.button("Photo access…",this::permissions),desk.flex());
        footer.addView(desk.button("Refresh",this::reload),desk.flex());
        addView(footer,-1,desk.dp(42));
        reload();
    }

    private final BaseAdapter adapter=new BaseAdapter(){
        @Override public int getCount(){return visible.size();}
        @Override public GalleryLibrary.Media getItem(int index){return visible.get(index);}
        @Override public long getItemId(int index){return index;}
        @Override public View getView(int index,View recycled,ViewGroup parent){
            GalleryLibrary.Media item=getItem(index);
            Tile tile=recycled instanceof Tile?(Tile)recycled:new Tile();
            tile.bind(item);
            return tile;
        }
    };

    private final class Tile extends LinearLayout{
        final ImageView image;
        final TextView label;
        String key;
        Tile(){
            super(desk.c);setOrientation(VERTICAL);
            setLayoutParams(new AbsListView.LayoutParams(-1,desk.dp(126)));
            setPadding(desk.dp(4),desk.dp(4),desk.dp(4),0);
            setBackground(new Glass(Glass.WELL,desk.dp(5)));
            image=new ImageView(desk.c);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            addView(image,new LinearLayout.LayoutParams(-1,0,1));
            label=desk.label("",12);label.setSingleLine();label.setEllipsize(TextUtils.TruncateAt.END);
            addView(label,-1,desk.dp(27));
        }
        void bind(GalleryLibrary.Media item){
            key=item.uri.toString();
            String request=key;
            label.setText((item.video?"▶  ":"")+item.name);
            Bitmap found=cache.get(request);
            if(found!=null){image.setImageBitmap(found);return;}
            image.setImageDrawable(desk.h.getDrawable(item.video?android.R.drawable.ic_media_play:android.R.drawable.ic_menu_gallery));
            if(closed||thumbnails.isShutdown())return;
            thumbnails.execute(()->{
                Bitmap thumbnail=thumbnail(item);
                if(thumbnail==null)return;
                cache.put(request,thumbnail);
                desk.h.runOnUiThread(()->{if(!closed&&request.equals(key))image.setImageBitmap(thumbnail);});
            });
        }
    }

    private Bitmap thumbnail(GalleryLibrary.Media item){
        if(Build.VERSION.SDK_INT>=29)try{
            return desk.h.getContentResolver().loadThumbnail(item.uri,new android.util.Size(184,144),null);
        }catch(Exception ignored){}
        if(!item.video)try{return StillImages.read(desk.h.getContentResolver(),item.uri,184);}
        catch(Exception ignored){}
        return null;
    }

    void reload(){
        if(closed)return;
        int request=++generation;
        int type=kind;
        ArrayList<GalleryLibrary.Folder> path=new ArrayList<>(trail);
        if(scan!=null)scan.cancel(true);
        if(!showViewer){message.setText("Reading your media library…");message.setVisibility(VISIBLE);}
        scan=thumbnails.submit(()->{
            GalleryLibrary.Feed result=library.feed(path,type);
            if(path.isEmpty())addWorkspace(result,type);
            desk.h.runOnUiThread(()->{
                if(closed||request!=generation)return;
                feed=result;
                if(!showViewer)rebuild();
            });
        });
    }

    private void addWorkspace(GalleryLibrary.Feed result,int type){
        File files=new File(desk.h.getFilesDir(),"SimpleFiles");
        File[] children=files.listFiles();
        if(children==null)return;
        ArrayList<GalleryLibrary.Folder> path=new ArrayList<>();
        path.add(GalleryLibrary.Folder.indexed("Workspace",""));
        GalleryLibrary.Section section=new GalleryLibrary.Section("workspace",path,true);
        for(File file:children){
            if(!file.isFile())continue;
            String mime=Explorer.type(file.getName());
            boolean movie=GalleryLibrary.Media.isVideo(file.getName(),mime);
            if(movie?type!=1:type!=2&&GalleryLibrary.Media.isImage(file.getName(),mime))
                section.add(new GalleryLibrary.Media(Uri.fromFile(file),file.getName(),mime,movie,file.lastModified()/1000,false));
        }
        if(!section.media.isEmpty())result.sections.add(0,section);
    }

    private void rebuild(){
        if(feed==null)return;
        String term=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        visible.clear();
        for(GalleryLibrary.Section section:feed.sections){
            if("Workspace".equals(groupName)&&!"workspace".equals(section.key))continue;
            for(GalleryLibrary.Media item:section.media)
                if(term.isEmpty()||(item.name+" "+section.path()).toLowerCase(Locale.ROOT).contains(term))visible.add(item);
        }
        if(newest)visible.sort(Comparator.comparingLong((GalleryLibrary.Media media)->media.date).reversed());
        else visible.sort(Comparator.comparing(media->media.name,String.CASE_INSENSITIVE_ORDER));
        adapter.notifyDataSetChanged();
        back.setEnabled(!trail.isEmpty()||!groupName.isEmpty());
        title.setText(groupName.isEmpty()?(trail.isEmpty()?"All media":GalleryLibrary.displayPath(trail)):groupName);
        message.setVisibility(visible.isEmpty()?VISIBLE:GONE);
        message.setText(feed.folderUnavailable?"Some folders are unavailable. Check folder access.":
                term.isEmpty()?"No media here yet. Grant photo access or add a folder.":"No matching media.");
    }

    private void folders(){
        LinearLayout list=desk.row(true);
        list.addView(desk.button("All media",()->{desk.hideSheet();scope(Collections.emptyList());}));
        if(feed!=null)for(GalleryLibrary.Section folder:feed.sections){
            String name="workspace".equals(folder.key)?"Workspace":folder.path();
            list.addView(desk.button(name+"   ·   "+folder.media.size(),()->{
                desk.hideSheet();
                if("workspace".equals(folder.key)){groupName="Workspace";rebuild();}
                else scope(folder.trail);
            }));
        }
        list.addView(desk.button("Add a folder…",()->{desk.hideSheet();pick();}));
        desk.sheet("Gallery folders",list,"Close",null);
    }

    private void scope(List<GalleryLibrary.Folder> path){
        groupName="";trail.clear();trail.addAll(path);search.setText("");reload();
    }

    private void filters(){
        LinearLayout list=desk.row(true);
        String[] names={"All media","Images","Videos"};
        for(int i=0;i<names.length;i++){
            int index=i;
            list.addView(desk.button(names[i],()->{desk.hideSheet();kind=index;filter.setText(names[index]);reload();}));
        }
        list.addView(desk.button(newest?"Sort by name":"Sort by newest",()->{desk.hideSheet();newest=!newest;rebuild();}));
        desk.sheet("View options",list,"Close",null);
    }

    private void pick(){
        try{desk.h.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),PICK_FOLDER);}
        catch(RuntimeException e){desk.info("SimpleGallery","This device does not provide a folder picker.");}
    }

    private void permissions(){
        String[] requested=Build.VERSION.SDK_INT>=34?new String[]{Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED}
                :Build.VERSION.SDK_INT>=33?new String[]{Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VIDEO}
                :new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
        desk.h.requestPermissions(requested,MEDIA_ACCESS);
    }

    boolean back(){
        if(showViewer){showGrid();return true;}
        if(!groupName.isEmpty()||!trail.isEmpty()){scope(Collections.emptyList());return true;}
        return false;
    }

    private void showGrid(){
        viewerGeneration++;showViewer=false;
        stopVideo();
        content.removeAllViews();
        content.addView(grid,new FrameLayout.LayoutParams(-1,-1));
        content.addView(message,new FrameLayout.LayoutParams(-1,-1));
        search.setVisibility(VISIBLE);albums.setVisibility(VISIBLE);filter.setVisibility(VISIBLE);
        rebuild();
    }

    private void view(int index){
        if(index<0||index>=visible.size())return;
        stopVideo();
        int request=++viewerGeneration;
        selection=index;showViewer=true;
        GalleryLibrary.Media item=visible.get(index);
        title.setText(item.name);back.setEnabled(true);
        search.setVisibility(GONE);albums.setVisibility(GONE);filter.setVisibility(GONE);
        content.removeAllViews();
        LinearLayout viewer=desk.row(true);
        FrameLayout surface=new FrameLayout(desk.c);viewer.addView(surface,desk.fill());
        LinearLayout command=desk.row(false);
        command.addView(desk.center("‹",()->step(-1)),desk.dp(42),-1);
        command.addView(desk.label((index+1)+" / "+visible.size(),13),desk.flex());
        if(!item.video)command.addView(desk.button("Edit",()->GalleryPane.edit(desk,entry(item))),desk.dp(63),-1);
        command.addView(desk.button("Options…",()->mediaActions(item)),desk.dp(85),-1);
        command.addView(desk.center("›",()->step(1)),desk.dp(42),-1);
        viewer.addView(command,-1,desk.dp(43));
        content.addView(viewer,new FrameLayout.LayoutParams(-1,-1));
        if(item.video){
            video=new GalleryVideo(desk,item.uri);
            surface.addView(video,new FrameLayout.LayoutParams(-1,-1));
            return;
        }
        TextView loading=desk.label("Opening image…",14);surface.addView(loading);
        thumbnails.execute(()->{
            Drawable picture=null;
            try{
                if(item.gif())picture=StillImages.animated(desk.h.getContentResolver(),item.uri,1600);
                if(picture==null)picture=new BitmapDrawable(desk.c.getResources(),StillImages.read(desk.h.getContentResolver(),item.uri,2400));
            }catch(Exception ignored){}
            Drawable frame=picture;
            desk.h.runOnUiThread(()->{
                if(!showViewer||closed||request!=viewerGeneration)return;
                if(frame==null){loading.setText("This image could not be decoded.");return;}
                surface.removeAllViews();
                ZoomImage zoom=new ZoomImage(desk.c,()->step(-1),()->step(1));
                surface.addView(zoom,new FrameLayout.LayoutParams(-1,-1));zoom.show(frame,null);
            });
        });
    }

    private void step(int by){view(selection+by);}
    private void stopVideo(){if(video!=null){video.release();video=null;}}

    private static Explorer.Entry entry(GalleryLibrary.Media item){
        return "file".equals(item.uri.getScheme())?new Explorer.Entry(new File(item.uri.getPath()))
                :new Explorer.Entry(item.uri,item.name,item.mime==null?Explorer.type(item.name):item.mime,0,item.date*1000L);
    }

    private void mediaActions(GalleryLibrary.Media item){
        LinearLayout list=desk.row(true);
        if(!item.video)list.addView(desk.button("Edit image",()->{desk.hideSheet();GalleryPane.edit(desk,entry(item));}));
        list.addView(desk.button("Details",()->{
            desk.hideSheet();
            String folder=groupName.isEmpty()?GalleryLibrary.displayPath(trail):groupName;
            thumbnails.execute(()->{
                String details=MediaActions.details(desk.h,item,folder);
                desk.h.runOnUiThread(()->{if(!closed)desk.info(item.name,details);});
            });
        }));
        list.addView(desk.button("Share…",()->{
            desk.hideSheet();
            Uri uri="file".equals(item.uri.getScheme())?ShareFile.uri(desk.h,new File(item.uri.getPath())):item.uri;
            Intent send=new Intent(Intent.ACTION_SEND).setType(item.mime==null?"*/*":item.mime)
                    .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(android.content.ClipData.newRawUri(item.name,uri));
            desk.open(Intent.createChooser(send,"Share media"));
        }));
        desk.sheet(item.name,list,"Close",null);
    }

    @Override protected void onDetachedFromWindow(){
        closed=true;stopVideo();thumbnails.shutdownNow();
        super.onDetachedFromWindow();
    }
}
