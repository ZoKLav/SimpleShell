package com.zoeykl.simpleshell;

import android.content.Intent;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.*;

final class PlayerPane extends LinearLayout {
    static final int PICK_LIBRARY=44;
    final Desk desk;
    final ArrayList<Song> library=new ArrayList<>(),queue=new ArrayList<>();
    final FrameLayout content;
    final PlayerSkin skin;
    final LinearLayout workspace,queueSidebar;
    final ListView sidebarTracks;
    final TextView sidebarTitle;
    final ImageView transportArt;
    final TextView trackArtist, elapsed;
    final android.util.LruCache<String,android.graphics.Bitmap> covers=new android.util.LruCache<String,android.graphics.Bitmap>(10*1024*1024){
        @Override protected int sizeOf(String key,android.graphics.Bitmap bitmap){return bitmap.getAllocationByteCount();}
    };
    final java.util.concurrent.ExecutorService artWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    final Map<String,ArrayList<java.lang.ref.WeakReference<ImageView>>> artRequests=new HashMap<>();
    String shownTrack="";
    boolean wide;
    AlbumFallbackVisualizerView visualizer;
    final LinearLayout tabs;
    final TextView now,play,time;
    final SeekBar scrub;
    final Handler timer=new Handler(Looper.getMainLooper());
    final AudioManager audio;
    final AudioFocusRequest focus;
    final AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    MediaPlayer player;
    Song current;
    int position=-1,tab,scanToken,browseMode;
    String browseGroup="";
    boolean prepared,shuffle,repeat,seeking,closed;
    String query="",libraryState="Choose a music folder.",message="";
    final Runnable tick=new Runnable(){
        @Override public void run(){
            if(!closed){updateTransport();timer.postDelayed(this,500);}
        }
    };

    static PlayerPane open(Desk desk){
        for(Desk.Pane pane:desk.panes){
            if(pane.body instanceof PlayerPane){desk.dismissMenu();pane.focusPane();return (PlayerPane)pane.body;}
        }
        PlayerPane result=new PlayerPane(desk);
        desk.pane("SimplePlayer",result,800,526,-1);
        return result;
    }

    static void openFile(Desk desk,Explorer.Entry entry){
        PlayerPane view=open(desk);
        desk.h.worker.execute(()->{
            Uri uri=entry.file==null?entry.uri:Uri.fromFile(entry.file);
            String path=entry.file==null?"":entry.file.getAbsolutePath();
            TrackMetadata metadata=TrackMetadata.read(desk.h,uri,path,entry.name);
            Song song=new Song(uri.toString().hashCode(),metadata.title.isEmpty()?entry.name:metadata.title,
                    metadata.artist,metadata.album,metadata.durationMs,uri.toString(),metadata.albumArtUri,
                    entry.name,entry.name,path,entry.name);
            desk.h.runOnUiThread(()->{if(!view.closed){view.startQueue(song,Collections.singletonList(song));view.selectTab(1);}});
        });
    }

    static void granted(Desk desk,Intent result){
        Uri uri=result.getData();
        if(uri==null)return;
        try{
            desk.h.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            desk.h.p.edit().putString("simplePlayerTree",uri.toString()).apply();
            open(desk).scan();
        }catch(RuntimeException e){desk.info("SimplePlayer","Android did not grant ongoing access to that folder.");}
    }

    private PlayerPane(Desk desk){
        super(desk.c);this.desk=desk;
        skin=new PlayerSkin(desk);
        setOrientation(VERTICAL);
        setBackground(skin.makeAppBackground());
        audio=desk.h.getSystemService(AudioManager.class);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener(value->{
                    if(value==AudioManager.AUDIOFOCUS_LOSS||value==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                            ||value==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)pause(false);
                }).build();
        LinearLayout header=desk.row(true);
        header.setPadding(desk.dp(8),desk.dp(5),desk.dp(8),0);
        header.setBackground(skin.makeHeaderBackground());
        tabs=desk.row(false);
        String[] titles={"Library","Now Playing","Play Queue"};
        for(int i=0;i<titles.length;i++){
            int page=i;
            TextView entry=skin.pill(titles[i],i==0);
            entry.setOnClickListener(v->selectTab(page));
            LinearLayout.LayoutParams size=desk.flex();
            size.setMargins(0,0,desk.dp(3),0);
            tabs.addView(entry,size);
        }
        Button folder=skin.button("Folder…");
        folder.setContentDescription("Choose music folder");
        folder.setOnClickListener(v->choose());
        tabs.addView(folder,desk.dp(69),-1);
        header.addView(tabs,-1,desk.dp(38));
        View accentLine=new View(desk.c);
        accentLine.setBackground(skin.makeHorizontalAccentGradient());
        LinearLayout.LayoutParams stripe=new LinearLayout.LayoutParams(-1,desk.dp(2));
        stripe.topMargin=desk.dp(5);
        header.addView(accentLine,stripe);
        addView(header,-1,-2);

        workspace=desk.row(false);
        content=new FrameLayout(desk.c);
        workspace.addView(content,desk.flex());
        queueSidebar=desk.row(true);
        queueSidebar.setBackground(skin.makeGradientRect(PlayerSkin.SURFACE,PlayerSkin.SURFACE_DARK,0,PlayerSkin.STROKE,1));
        sidebarTitle=skin.sectionTitle("Play queue");
        sidebarTitle.setPadding(desk.dp(8),desk.dp(8),desk.dp(8),desk.dp(5));
        queueSidebar.addView(sidebarTitle,-1,desk.dp(36));
        sidebarTracks=new ListView(desk.c);
        sidebarTracks.setDivider(null);
        sidebarTracks.setOnItemClickListener((parent,view,index,id)->begin(index));
        queueSidebar.addView(sidebarTracks,desk.fill());
        workspace.addView(queueSidebar,desk.dp(211),-1);
        addView(workspace,desk.fill());

        LinearLayout footer=desk.row(true);
        footer.setPadding(desk.dp(7),desk.dp(4),desk.dp(7),desk.dp(4));
        footer.setBackground(skin.makeGradientRect(PlayerSkin.SURFACE_RAISED,PlayerSkin.BG_BOTTOM,0,PlayerSkin.STROKE,1));
        LinearLayout nowBar=desk.row(false);
        nowBar.setGravity(Gravity.CENTER_VERTICAL);
        nowBar.setBackground(skin.makeGradientRect(PlayerSkin.SURFACE_RAISED,PlayerSkin.SURFACE_DARK,0,skin.accent,1));
        nowBar.setOnClickListener(v->selectTab(1));
        transportArt=new ImageView(desk.c);
        transportArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        transportArt.setBackground(skin.makeAlbumPlaceholder());
        nowBar.addView(transportArt,desk.dp(39),desk.dp(39));
        LinearLayout details=desk.row(true);
        details.setGravity(Gravity.CENTER_VERTICAL);
        details.setPadding(desk.dp(8),0,desk.dp(6),0);
        now=skin.text("Nothing playing",15,android.graphics.Color.WHITE,true);
        now.setSingleLine();now.setEllipsize(TextUtils.TruncateAt.END);
        trackArtist=skin.text("",12,PlayerSkin.TEXT_MUTED,false);
        trackArtist.setSingleLine();trackArtist.setEllipsize(TextUtils.TruncateAt.END);
        details.addView(now,-1,-2);
        details.addView(trackArtist,-1,-2);
        nowBar.addView(details,desk.flex());
        footer.addView(nowBar,-1,desk.dp(42));

        LinearLayout timeline=desk.row(false);
        timeline.setGravity(Gravity.CENTER_VERTICAL);
        scrub=new SeekBar(desk.c);
        scrub.setMax(1000);
        android.content.res.ColorStateList red=android.content.res.ColorStateList.valueOf(skin.accent);
        scrub.setProgressTintList(red);scrub.setThumbTintList(red);
        scrub.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(PlayerSkin.STROKE));
        elapsed=skin.text("0:00",12,PlayerSkin.TEXT_MUTED,false);
        time=skin.text("0:00",12,PlayerSkin.TEXT_MUTED,false);
        elapsed.setGravity(Gravity.CENTER);time.setGravity(Gravity.CENTER);
        timeline.addView(elapsed,desk.dp(47),-2);
        timeline.addView(scrub,desk.flex());
        timeline.addView(time,desk.dp(47),-2);
        footer.addView(timeline,-1,desk.dp(32));
        scrub.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar bar){seeking=true;}
            public void onStopTrackingTouch(SeekBar bar){
                if(prepared&&player!=null)player.seekTo((int)(player.getDuration()*(bar.getProgress()/1000f)));
                seeking=false;
            }
            public void onProgressChanged(SeekBar bar,int value,boolean user){}
        });

        LinearLayout transport=desk.row(false);
        transport.setGravity(Gravity.CENTER_VERTICAL);
        Button shuffleButton=skin.button("Shuffle");
        shuffleButton.setOnClickListener(v->{
            shuffle=!shuffle;
            updateToggle(shuffleButton,shuffle);
            if(current!=null&&queue.size()>1){
                ArrayList<Song> scope=new ArrayList<>(queue);
                ArrayList<Song> ordered=shuffle?ShuffleBag.makeQueue(scope,current,System.nanoTime(),Collections.emptyMap(),false):orderedQueue(scope);
                queue.clear();queue.addAll(ordered);position=find(current,queue);
                updateSidebar();
                if(tab==2)drawQueue();
            }
        });
        addTransport(transport,shuffleButton,"Shuffle",1f);
        addTransport(transport,button("Previous",()->skip(-1)),"Previous",1f);
        play=skin.filledButton("Play");
        play.setOnClickListener(v->toggle());
        addTransport(transport,play,"Play or pause",1.2f);
        addTransport(transport,button("Stop",()->{
            pause(true);if(prepared&&player!=null)player.seekTo(0);
        }),"Stop",.8f);
        addTransport(transport,button("Next",()->skip(1)),"Next",.8f);
        Button repeatButton=skin.button("Repeat");
        repeatButton.setOnClickListener(v->{repeat=!repeat;updateToggle(repeatButton,repeat);});
        addTransport(transport,repeatButton,"Repeat",1f);
        footer.addView(transport,-1,desk.dp(43));
        addView(footer,-1,-2);
        selectTab(0);
        timer.post(tick);
        scan();
    }

    private Button button(String title,Runnable action){
        Button view=skin.button(title);view.setOnClickListener(v->action.run());return view;
    }

    private void addTransport(LinearLayout parent,TextView view,String label,float weight){
        view.setContentDescription(label);view.setTooltipText(label);
        view.setSingleLine();view.setEllipsize(TextUtils.TruncateAt.END);
        view.setPadding(desk.dp(3),0,desk.dp(3),0);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,desk.dp(38),weight);
        params.setMargins(desk.dp(2),0,desk.dp(2),0);
        parent.addView(view,params);
    }
    private void updateToggle(TextView button,boolean on){
        button.setBackground(skin.pill("",on).getBackground());
        button.setSelected(on);
    }
    private ArrayList<Song> orderedQueue(List<Song> scope){
        ArrayList<Song> sorted=new ArrayList<>();
        HashSet<String> keys=new HashSet<>();
        for(Song song:scope)keys.add(song.stableKey());
        for(Song song:library)if(keys.remove(song.stableKey()))sorted.add(song);
        for(Song song:scope)if(keys.remove(song.stableKey()))sorted.add(song);
        return sorted;
    }
    @Override protected void onSizeChanged(int width,int height,int oldWidth,int oldHeight){
        super.onSizeChanged(width,height,oldWidth,oldHeight);
        boolean next=width>=desk.dp(695);
        if(next!=wide){
            wide=next;
            post(()->{if(!closed)selectTab(tab);});
        }
    }
    private void updateSidebar(){
        queueSidebar.setVisibility(wide&&tab!=2?VISIBLE:GONE);
        sidebarTitle.setText("PLAY QUEUE   "+queue.size());
        sidebarTracks.setAdapter(new TrackRows(new ArrayList<>(queue)));
    }
    private void applyArtwork(ImageView target,Song song,int limit){
        String key=song==null?"":song.albumArtUri;
        String cacheKey=limit+" "+key;
        target.setTag(cacheKey);
        target.setImageDrawable(null);
        if(key.isEmpty()||closed)return;
        android.graphics.Bitmap cached=covers.get(cacheKey);
        if(cached!=null){target.setImageBitmap(cached);return;}
        if(artWorker.isShutdown())return;
        ArrayList<java.lang.ref.WeakReference<ImageView>> pending=artRequests.get(cacheKey);
        if(pending!=null){pending.add(new java.lang.ref.WeakReference<>(target));return;}
        pending=new ArrayList<>();
        pending.add(new java.lang.ref.WeakReference<>(target));
        artRequests.put(cacheKey,pending);
        artWorker.execute(()->{
            android.graphics.Bitmap loaded=null;
            android.net.Uri uri=android.net.Uri.parse(key);
            BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
            try{
                try(java.io.InputStream input=desk.h.getContentResolver().openInputStream(uri)){
                    BitmapFactory.decodeStream(input,null,options);
                }
                options.inSampleSize=1;
                while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>limit)options.inSampleSize*=2;
                options.inJustDecodeBounds=false;
                try(java.io.InputStream input=desk.h.getContentResolver().openInputStream(uri)){
                    loaded=BitmapFactory.decodeStream(input,null,options);
                }
            }catch(Exception ignored){}
            android.graphics.Bitmap result=loaded;
            desk.h.runOnUiThread(()->{
                ArrayList<java.lang.ref.WeakReference<ImageView>> waiting=artRequests.remove(cacheKey);
                if(result==null)return;
                if(closed){result.recycle();return;}
                covers.put(cacheKey,result);
                if(waiting==null)return;
                for(java.lang.ref.WeakReference<ImageView> reference:waiting){
                    ImageView view=reference.get();
                    if(view!=null&&cacheKey.equals(view.getTag()))view.setImageBitmap(result);
                }
            });
        });
    }

    private void choose(){
        try{
            desk.h.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),PICK_LIBRARY);
        }catch(RuntimeException e){desk.info("SimplePlayer","Android did not provide a folder picker. Individual audio files can still open from SimpleFiles.");}
    }

    private void scan(){
        String tree=desk.h.p.getString("simplePlayerTree","");
        if(tree.isEmpty()&&Build.VERSION.SDK_INT>=30&&!Environment.isExternalStorageManager())return;
        int token=++scanToken;
        libraryState="Reading music library…";
        if(tab==0)drawLibrary();
        desk.h.worker.execute(()->{
            List<Song> found;
            try{found=tree.isEmpty()?MusicLibrary.scan(desk.h,MusicLibrary.defaultMusicDirectory().getPath()):MusicLibrary.scanTree(desk.h,tree);}
            catch(RuntimeException e){found=Collections.emptyList();}
            List<Song> songs=found;
            desk.h.runOnUiThread(()->{
                if(closed||scanToken!=token)return;
                library.clear();library.addAll(songs);
                libraryState=songs.isEmpty()?"No supported audio found. Choose a music folder.":songs.size()+" tracks";
                if(tab==0)drawLibrary();
            });
        });
    }

    private void selectTab(int selected){
        tab=selected;
        for(int i=0;i<3;i++)updateToggle((TextView)tabs.getChildAt(i),i==tab);
        visualizer=null;
        updateSidebar();
        if(tab==0)drawLibrary();else if(tab==1)drawPlaying();else drawQueue();
    }

    private void drawLibrary(){
        content.removeAllViews();
        LinearLayout layout=desk.row(true);
        LinearLayout header=desk.row(false);
        header.addView(skin.text(libraryState,13,PlayerSkin.TEXT_MUTED,false),desk.flex());
        header.addView(button("Refresh",this::scan),desk.dp(77),-1);
        layout.addView(header,-1,desk.dp(40));
        EditText search=skin.input(query,"Search songs, albums or artists");
        layout.addView(search,-1,desk.dp(39));
        LinearLayout librarySplit=desk.row(false);
        LinearLayout navigation=desk.row(true);
        navigation.setBackgroundColor(PlayerSkin.SURFACE_DARK);
        String[] modes={"Songs","Albums","Artists"};
        for(int i=0;i<modes.length;i++){
            int mode=i;
            TextView option=skin.pill(modes[i],browseMode==mode);
            option.setOnClickListener(v->{browseMode=mode;browseGroup="";drawLibrary();});
            navigation.addView(option,-1,desk.dp(43));
        }
        if(!browseGroup.isEmpty())navigation.addView(desk.button("‹ Back",()->{browseGroup="";drawLibrary();}));
        librarySplit.addView(navigation,desk.dp(102),-1);
        ListView songs=new ListView(desk.c);songs.setDivider(null);
        ArrayList<Song> matches=new ArrayList<>();
        Runnable filter=()->{
            query=search.getText().toString();
            String needle=query.trim().toLowerCase(Locale.ROOT);
            matches.clear();
            for(Song song:library){
                String group=browseMode==1?song.album:song.artist;
                if(!browseGroup.isEmpty()&&!browseGroup.equals(group))continue;
                if((song.title+" "+song.artist+" "+song.album).toLowerCase(Locale.ROOT).contains(needle))matches.add(song);
            }
            if(browseMode!=0&&browseGroup.isEmpty()){
                TreeMap<String,Integer> groups=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                for(Song song:matches)groups.merge(browseMode==1?song.album:song.artist,1,Integer::sum);
                ArrayList<String> names=new ArrayList<>(groups.keySet());
                ArrayList<String> labels=new ArrayList<>();
                for(String name:names)labels.add(name+"   ·   "+groups.get(name));
                songs.setAdapter(new ArrayAdapter<String>(desk.c,android.R.layout.simple_list_item_1,labels){
                    @Override public View getView(int index,View old,ViewGroup parent){
                        TextView label=skin.text(labels.get(index),15,android.graphics.Color.WHITE,true);
                        label.setPadding(desk.dp(12),desk.dp(11),desk.dp(8),desk.dp(11));
                        label.setBackground(skin.makeGradientRect(PlayerSkin.SURFACE_RAISED,PlayerSkin.SURFACE,0,PlayerSkin.STROKE_SOFT,1));
                        return label;
                    }
                });
                songs.setOnItemClickListener((parent,view,index,id)->{browseGroup=names.get(index);drawLibrary();});
            }else{
                songs.setAdapter(new TrackRows(new ArrayList<>(matches)));
                songs.setOnItemClickListener((parent,view,index,id)->startQueue(matches.get(index),matches));
            }
        };
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable text){filter.run();}
        });
        librarySplit.addView(songs,desk.flex());
        layout.addView(librarySplit,desk.fill());
        content.addView(layout,new FrameLayout.LayoutParams(-1,-1));
        filter.run();
    }

    private void drawQueue(){
        content.removeAllViews();
        if(queue.isEmpty()){content.addView(desk.label("The play queue is empty.",14));return;}
        ListView list=new ListView(desk.c);
        list.setAdapter(new TrackRows(new ArrayList<>(queue)));
        list.setOnItemClickListener((parent,view,index,id)->begin(index));
        content.addView(list,new FrameLayout.LayoutParams(-1,-1));
    }

    private void drawPlaying(){
        content.removeAllViews();
        LinearLayout outer=desk.row(!wide);
        outer.setGravity(Gravity.CENTER);
        outer.setPadding(desk.dp(9),desk.dp(9),desk.dp(9),desk.dp(9));
        outer.setBackground(skin.makeAppBackground());
        LinearLayout card=desk.row(true);
        card.setPadding(desk.dp(8),desk.dp(8),desk.dp(8),desk.dp(8));
        card.setBackground(skin.makeGradientRect(PlayerSkin.SURFACE_GLOW,PlayerSkin.SURFACE_DARK,0,skin.accent,1));
        LinearLayout.LayoutParams artSize=wide?desk.flex():desk.fill();
        if(wide)artSize.rightMargin=desk.dp(10);else artSize.bottomMargin=desk.dp(8);
        outer.addView(card,artSize);
        if(current!=null&&current.albumArtUri.isEmpty()){
            visualizer=new AlbumFallbackVisualizerView(desk.c);
            visualizer.setAccent(skin.accent);
            card.addView(visualizer,desk.fill());
        }else{
            ImageView art=new ImageView(desk.c);
            art.setScaleType(ImageView.ScaleType.FIT_CENTER);
            art.setBackground(skin.makeAlbumPlaceholder());
            applyArtwork(art,current,640);
            card.addView(art,desk.fill());
        }
        LinearLayout info=desk.row(true);
        info.setGravity(Gravity.CENTER);
        info.setPadding(desk.dp(9),desk.dp(8),desk.dp(9),desk.dp(8));
        info.setBackground(skin.makeGradientRect(PlayerSkin.SURFACE_RAISED,PlayerSkin.SURFACE_DARK,0,PlayerSkin.STROKE,1));
        TextView kicker=skin.text("NOW PLAYING",11,skin.accent,true);
        kicker.setLetterSpacing(.12f);kicker.setGravity(Gravity.CENTER);
        info.addView(kicker,-1,-2);
        TextView song=skin.text(current==null?"Nothing playing":current.title,24,android.graphics.Color.WHITE,true);
        song.setGravity(Gravity.CENTER);song.setMaxLines(2);song.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(song,-1,-2);
        TextView byline=skin.text(current==null?"Choose a track from the library.":current.artist+"  •  "+current.album,
                14,PlayerSkin.TEXT_MUTED,false);
        byline.setGravity(Gravity.CENTER);byline.setMaxLines(2);info.addView(byline,-1,-2);
        outer.addView(info,wide?desk.flex():new LinearLayout.LayoutParams(-1,-2));
        content.addView(outer,new FrameLayout.LayoutParams(-1,-1));
    }

    private final class TrackRows extends BaseAdapter {
        final List<Song> songs;
        TrackRows(List<Song> songs){this.songs=songs;}
        public int getCount(){return songs.size();}
        public Song getItem(int index){return songs.get(index);}
        public long getItemId(int index){return index;}
        public View getView(int index,View old,ViewGroup parent){
            Song song=getItem(index);
            boolean narrow=parent==sidebarTracks;
            LinearLayout box=desk.row(false);
            box.setGravity(Gravity.CENTER_VERTICAL);
            box.setPadding(desk.dp(7),desk.dp(5),desk.dp(7),desk.dp(5));
            box.setBackground(skin.makeGradientRect(PlayerSkin.SURFACE_RAISED,PlayerSkin.SURFACE,0,
                    current!=null&&current.sameFileAs(song)?skin.accent:PlayerSkin.STROKE_SOFT,1));
            box.setLayoutParams(new AbsListView.LayoutParams(-1,desk.dp(narrow?48:58)));
            ImageView thumb=new ImageView(desk.c);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setBackground(skin.makeAlbumPlaceholder());
            int side=desk.dp(narrow?32:44);
            LinearLayout.LayoutParams icon=new LinearLayout.LayoutParams(side,side);
            icon.setMargins(0,0,desk.dp(8),0);
            box.addView(thumb,icon);applyArtwork(thumb,song,90);
            LinearLayout info=desk.row(true);
            TextView title=skin.text(song.title,narrow?13:16,android.graphics.Color.WHITE,true);
            title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);
            TextView subtitle=skin.text(narrow?song.artist:song.artist+"  •  "+song.album,12,PlayerSkin.TEXT_MUTED,false);
            subtitle.setSingleLine();subtitle.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(title,-1,-2);info.addView(subtitle,-1,-2);
            box.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            if(!narrow){
                TextView duration=skin.text(clock(song.durationMs),12,PlayerSkin.TEXT_MUTED,false);
                duration.setGravity(Gravity.END);box.addView(duration,desk.dp(46),-2);
            }
            return box;
        }
    }

    private void startQueue(Song track,List<Song> scope){
        ArrayList<Song> next=shuffle?ShuffleBag.makeQueue(scope,track,System.nanoTime(),Collections.emptyMap(),false):new ArrayList<>(scope);
        queue.clear();queue.addAll(next);
        begin(find(track,queue));
    }

    private static int find(Song track,List<Song> list){
        for(int i=0;i<list.size();i++)if(track.sameFileAs(list.get(i)))return i;
        return -1;
    }

    private void begin(int index){
        if(index<0||index>=queue.size()||closed)return;
        release();
        position=index;current=queue.get(index);message="Opening track…";
        MediaPlayer next=new MediaPlayer();
        player=next;
        try{
            next.setAudioAttributes(attributes);
            if(!current.absolutePath.isEmpty()&&new File(current.absolutePath).canRead())next.setDataSource(current.absolutePath);
            else next.setDataSource(desk.h,Uri.parse(current.contentUri));
            next.setOnPreparedListener(instance->{
                if(player!=instance)return;
                prepared=true;message="";
                startAudio();
            });
            next.setOnCompletionListener(instance->{if(player==instance)skip(1);});
            next.setOnErrorListener((instance,what,extra)->{
                if(player==instance){release();message="Android could not play this audio.";updateTransport();}
                return true;
            });
            next.prepareAsync();
        }catch(Exception e){release();message="Audio file unavailable or unsupported.";}
        selectTab(tab);
        updateTransport();
    }

    private void skip(int direction){
        if(queue.isEmpty())return;
        int target=position+direction;
        if(direction<0&&prepared&&player!=null&&player.getCurrentPosition()>3000){player.seekTo(0);return;}
        if(target>=0&&target<queue.size())begin(target);
        else if(repeat)begin(Math.floorMod(target,queue.size()));
        else if(direction>0){pause(true);updateTransport();}
    }

    private void toggle(){
        if(player!=null&&prepared&&player.isPlaying()){pause(true);return;}
        if(prepared&&player!=null){startAudio();return;}
        if(player==null&&current!=null&&position>=0)begin(position);
        else if(player==null&&!library.isEmpty())startQueue(library.get(0),library);
    }

    private void startAudio(){
        if(prepared&&player!=null){
            if(audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED)player.start();
            else message="Android did not grant audio focus.";
        }
        updateTransport();
    }

    private void pause(boolean abandon){
        if(prepared&&player!=null&&player.isPlaying())player.pause();
        if(abandon)audio.abandonAudioFocusRequest(focus);
        updateTransport();
    }

    void pauseForBackground(){pause(true);}

    private void release(){
        if(player!=null){player.release();player=null;}
        prepared=false;
        audio.abandonAudioFocusRequest(focus);
    }

    private void updateTransport(){
        int elapsed=prepared&&player!=null?player.getCurrentPosition():0;
        long duration=prepared&&player!=null?player.getDuration():current==null?0:current.durationMs;
        if(!seeking)scrub.setProgress(duration>0?(int)Math.min(1000,1000L*elapsed/duration):0);
        scrub.setEnabled(prepared&&duration>0);
        this.elapsed.setText(clock(elapsed));time.setText(clock(duration));
        boolean playing=prepared&&player!=null&&player.isPlaying();
        play.setText(playing?"Pause":"Play");
        now.setText(current==null?"Nothing playing":current.title);
        trackArtist.setText(!message.isEmpty()?message:current==null?"Choose a music folder.":current.artist+"  •  "+current.album);
        String key=current==null?"":current.stableKey();
        if(!key.equals(shownTrack)){
            shownTrack=key;applyArtwork(transportArt,current,96);
        }
        if(visualizer!=null&&current!=null)visualizer.setPlaybackState(playing,elapsed,key);
    }

    private static String clock(long milliseconds){
        long seconds=Math.max(0,milliseconds/1000);
        return String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
    }

    @Override protected void onDetachedFromWindow(){
        closed=true;timer.removeCallbacks(tick);artWorker.shutdownNow();release();
        super.onDetachedFromWindow();
    }
}
