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
    private final LinearLayout toolbar,footer;
    private final TextView albums,back,title,filter;
    private final EditText search;
    private final ArrayList<GalleryLibrary.Media> visible=new ArrayList<>();
    private List<GalleryLibrary.Media> viewing=Collections.emptyList();
    private Desk.Pane pane;
    private boolean enteredFromFiles,expandedForViewer;
    private int previousZone;
    private Rect previousBounds;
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
    static void open(Desk desk){window(desk);}

    private static GalleryBrowser window(Desk desk){
        GalleryBrowser existing=find(desk);
        if(existing!=null){
            desk.dismissMenu();
            existing.pane.focusPane();
            return existing;
        }
        GalleryBrowser browser=new GalleryBrowser(desk);
        browser.pane=desk.pane("SimpleGallery",browser,866,540,-1);
        return browser;
    }

    static boolean isImage(Explorer.Entry entry){
        return !entry.folder&&GalleryLibrary.Media.isImage(entry.name,entry.mime);
    }

    static void openImage(Desk desk,Explorer.Entry image,List<Explorer.Entry> siblings){
        GalleryBrowser browser=window(desk);
        List<GalleryLibrary.Media> photos=new ArrayList<>();
        Uri selected=image.file==null?image.uri:Uri.fromFile(image.file);
        int index=-1;
        for(Explorer.Entry entry:siblings){
            if(!isImage(entry))continue;
            GalleryLibrary.Media photo=photo(entry);
            if(index<0&&selected.equals(photo.uri))index=photos.size();
            photos.add(photo);
        }
        if(index<0){index=photos.size();photos.add(photo(image));}
        browser.enteredFromFiles=true;
        browser.viewing=photos;
        browser.view(index);
    }

    private static GalleryLibrary.Media photo(Explorer.Entry entry){
        Uri uri=entry.file==null?entry.uri:Uri.fromFile(entry.file);
        return new GalleryLibrary.Media(uri,entry.name,entry.mime,false,entry.time/1000,false);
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
        grid.setOnItemClickListener((parent,child,index,id)->openThumbnail(index));
        grid.setOnItemLongClickListener((parent,child,index,id)->{
            GalleryLibrary.Media item=visible.get(index);mediaActions(item,child);return true;
        });
        message=desk.label("Reading your media library…",14);
        message.setGravity(Gravity.CENTER);
        content.addView(grid,new FrameLayout.LayoutParams(-1,-1));
        content.addView(message,new FrameLayout.LayoutParams(-1,-1));

        footer=desk.row(false);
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
            setFocusable(false);
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
            setPadding(desk.dp(4),desk.dp(4),desk.dp(4),0);
            setBackground(new Glass(Glass.WELL,desk.dp(5)));
            image=new ImageView(desk.c);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            addView(image,new LinearLayout.LayoutParams(-1,0,1));
            label=desk.label("",12);label.setSingleLine();label.setEllipsize(TextUtils.TruncateAt.END);
            addView(label,-1,desk.dp(27));
        }
        void bind(GalleryLibrary.Media item){
            setOnClickListener(v->{
                int index=visible.indexOf(item);
                if(index>=0)openThumbnail(index);
            });
            setOnLongClickListener(v->{mediaActions(item,v);return true;});
            setOnContextClickListener(v->{mediaActions(item,v);return true;});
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
        list.addView(desk.menuOption("All media",android.R.drawable.ic_menu_gallery,()->{desk.hideSheet();scope(Collections.emptyList());}));
        if(feed!=null)for(GalleryLibrary.Section folder:feed.sections){
            String name="workspace".equals(folder.key)?"Workspace":folder.path();
            list.addView(desk.menuOption(name+"   ·   "+folder.media.size(),android.R.drawable.ic_menu_agenda,()->{
                desk.hideSheet();
                if("workspace".equals(folder.key)){groupName="Workspace";rebuild();}
                else scope(folder.trail);
            }));
        }
        list.addView(desk.menuOption("Add a folder…",android.R.drawable.ic_menu_add,()->{desk.hideSheet();pick();}));
        desk.sheet("Gallery folders",list,"Close",null);
    }

    private void scope(List<GalleryLibrary.Folder> path){
        if(showViewer)showGrid();
        groupName="";trail.clear();trail.addAll(path);search.setText("");reload();
    }

    private void filters(){
        LinearLayout list=desk.row(true);
        String[] names={"All media","Images","Videos"};
        for(int i=0;i<names.length;i++){
            int index=i;
            list.addView(desk.menuOption(names[i]+(i==kind?"  ✓":""),android.R.drawable.ic_menu_view,()->{desk.hideSheet();kind=index;filter.setText(names[index]);reload();}));
        }
        list.addView(desk.menuOption(newest?"Sort by name":"Sort by newest",android.R.drawable.ic_menu_sort_by_size,()->{desk.hideSheet();newest=!newest;rebuild();}));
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
        if(showViewer){
            boolean returnToFiles=enteredFromFiles;
            showGrid();
            if(returnToFiles){
                // Return focus to the window that opened the photo, leaving the gallery available.
                pane.minimize();
            }
            return true;
        }
        if(!groupName.isEmpty()||!trail.isEmpty()){scope(Collections.emptyList());return true;}
        return false;
    }

    private void showGrid(){
        viewerGeneration++;showViewer=false;enteredFromFiles=false;
        viewing=Collections.emptyList();
        if(expandedForViewer){
            if(pane.snapZone==SnapGuide.TOP){
                pane.snapZone=previousZone;
                if(previousZone==SnapGuide.NONE)
                    pane.place(previousBounds.left,previousBounds.top,previousBounds.width(),previousBounds.height());
                else pane.fit();
            }
            expandedForViewer=false;
        }
        stopVideo();
        content.removeAllViews();
        content.addView(grid,new FrameLayout.LayoutParams(-1,-1));
        content.addView(message,new FrameLayout.LayoutParams(-1,-1));
        search.setVisibility(VISIBLE);albums.setVisibility(VISIBLE);filter.setVisibility(VISIBLE);
        footer.setVisibility(VISIBLE);
        rebuild();
    }

    private void openThumbnail(int index){
        enteredFromFiles=false;
        viewing=new ArrayList<>(visible);
        view(index);
    }

    private void expandForViewer(){
        if(expandedForViewer||pane.snapZone==SnapGuide.TOP)return;
        previousZone=pane.snapZone;
        previousBounds=new Rect(pane.x,pane.y,pane.x+pane.w,pane.y+pane.ySize);
        expandedForViewer=true;
        pane.snap(SnapGuide.TOP);
    }

    private void view(int index){
        if(index<0||index>=viewing.size())return;
        stopVideo();
        int request=++viewerGeneration;
        selection=index;showViewer=true;
        GalleryLibrary.Media item=viewing.get(index);
        if(!item.video)expandForViewer();
        title.setText(item.name);back.setEnabled(true);
        footer.setVisibility(GONE);
        search.setVisibility(GONE);albums.setVisibility(GONE);filter.setVisibility(GONE);
        content.removeAllViews();
        LinearLayout viewer=desk.row(true);
        FrameLayout surface=new FrameLayout(desk.c);viewer.addView(surface,desk.fill());
        LinearLayout command=desk.row(false);
        command.setBackground(new Glass(Glass.BAR,desk.dp(5)));
        TextView previous=ControlChrome.button(desk,"‹",()->step(-1));
        previous.setContentDescription("Previous image or video");
        previous.setEnabled(index>0);
        command.addView(previous,desk.dp(48),-1);
        TextView count=desk.label((index+1)+" / "+viewing.size(),12);
        count.setSingleLine();
        command.addView(count,desk.flex());
        if(!item.video){
            TextView edit=ControlChrome.button(desk,"Edit",()->GalleryPane.edit(desk,entry(item)));
            edit.setContentDescription("Edit in SimpleEditor");
            edit.setTooltipText("Edit in SimpleEditor");
            command.addView(edit,desk.dp(57),-1);
        }
        TextView options=ControlChrome.button(desk,"⋯",()->{});
        options.setContentDescription("Photo and video options");
        options.setOnClickListener(v->mediaActions(item,v));
        command.addView(options,desk.dp(48),-1);
        TextView next=ControlChrome.button(desk,"›",()->step(1));
        next.setContentDescription("Next image or video");
        next.setEnabled(index+1<viewing.size());
        command.addView(next,desk.dp(48),-1);
        viewer.addView(command,-1,desk.dp(48));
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

    private void mediaActions(GalleryLibrary.Media item,View anchor){
        ShellMenu actions=new ShellMenu(desk,anchor,item.name);
        if(!showViewer)actions.item(android.R.drawable.ic_menu_view,"Open",()->{
            int index=visible.indexOf(item);
            if(index>=0)openThumbnail(index);
        });
        if(!item.video)actions.item(android.R.drawable.ic_menu_edit,"Edit in SimpleEditor",()->GalleryPane.edit(desk,entry(item)));
        actions.item(android.R.drawable.ic_menu_info_details,"Details",()->{
            String folder=groupName.isEmpty()?GalleryLibrary.displayPath(trail):groupName;
            thumbnails.execute(()->{
                String details=MediaActions.details(desk.h,item,folder);
                desk.h.runOnUiThread(()->{if(!closed)desk.info(item.name,details);});
            });
        });
        actions.item(android.R.drawable.ic_menu_share,"Share…",()->{
            Uri uri="file".equals(item.uri.getScheme())?ShareFile.uri(desk.h,new File(item.uri.getPath())):item.uri;
            Intent send=new Intent(Intent.ACTION_SEND).setType(item.mime==null?"*/*":item.mime)
                    .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(android.content.ClipData.newRawUri(item.name,uri));
            desk.open(Intent.createChooser(send,"Share media"));
        });
        actions.show();
    }

    @Override protected void onDetachedFromWindow(){
        closed=true;stopVideo();thumbnails.shutdownNow();
        super.onDetachedFromWindow();
    }
}
