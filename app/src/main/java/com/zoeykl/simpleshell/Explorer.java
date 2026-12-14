package com.zoeykl.simpleshell;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import android.provider.DocumentsContract.Document;
import android.text.TextUtils;
import android.view.*;
import android.webkit.MimeTypeMap;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.*;
import java.util.*;

final class Explorer extends LinearLayout {
    final Desk d;
    final Home h;
    final LinearLayout places,crumb;
    final ListView list;
    final TextView status;
    final TextView sizeHeader, dateHeader, typeHeader;
    final EditText search;
    final HorizontalScrollView address;
    final TextView backButton, forwardButton, upButton, placesButton;
    final ScrollView placesScroll;
    final ArrayList<Entry> contents=new ArrayList<>();
    ArrayDeque<List<Entry>> back,forward;
    final ArrayList<FileTab> tabs=new ArrayList<>();
    final TabStrip strip;
    final ExplorerFiles files;
    final GridView icons;
    final LinearLayout headers;
    final TextView viewButton;
    final LinkedHashSet<Entry> selectedItems=new LinkedHashSet<>();
    boolean grid;
    int active;
    int restorePosition;
    static final class FileTab {
        final ArrayList<Entry> path=new ArrayList<>();
        final ArrayDeque<List<Entry>> back=new ArrayDeque<>(),forward=new ArrayDeque<>();
        String query="";
        boolean icons;
        int sort,position;
        boolean descending;
    }

    final ArrayList<Entry> entries=new ArrayList<>();
    final ArrayList<Entry> directories=new ArrayList<>();
    int selection=-1, request, sort;
    boolean descending;
    long lastClick;
    int lastIndex=-1;
    final BaseAdapter adapter=new BaseAdapter(){
        public int getCount(){return entries.size();}
        public Entry getItem(int i){return entries.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View old,ViewGroup parent){
            Entry e=getItem(i);
            LinearLayout line=d.row(false);line.setGravity(Gravity.CENTER_VERTICAL);
            line.setLayoutParams(new AbsListView.LayoutParams(-1,d.dp(36)));
            line.setBackground(selectedItems.contains(e)?new Glass(Glass.SELECT,d.dp(4)):new android.graphics.drawable.ColorDrawable(i%2==0?0x0affffff:0));
            ImageView icon=new ImageView(d.c);icon.setImageDrawable(new FileIcon(e.folder,ext(e.name),h));
            icon.setPadding(d.dp(5),d.dp(3),d.dp(5),d.dp(3));line.addView(icon,d.dp(34),-1);
            TextView name=d.label(displayName(e),14);
            name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);line.addView(name,d.flex());
            if(getWidth()>=d.dp(735))line.addView(column(kind(e)),d.dp(92),-1);
            if(getWidth()>=d.dp(585)){
                line.addView(column(e.folder?"":size(e.bytes)),d.dp(89),-1);
                line.addView(column(e.time>0?new SimpleDateFormat("MMM d, yyyy",Locale.getDefault()).format(new Date(e.time)):""),d.dp(128),-1);
            }
            line.setOnContextClickListener(v->{selectForContext(i);return true;});
            enableShortcutDrag(line,e,i);
            return line;
        }
    };
    static final class Entry{
        final File file;
        final Uri uri;
        final String name,mime;
        final boolean folder;
        final long bytes,time;
        Entry(File f){
            file=f;uri=null;name=f.getName().isEmpty()?f.getPath():f.getName();folder=f.isDirectory();
            mime=folder?Document.MIME_TYPE_DIR:type(name);bytes=f.length();time=f.lastModified();
        }
        Entry(Uri uri,String name,String mime,long bytes,long time){
            this(null,uri,name,mime,bytes,time);
        }
        Entry(File file,Uri uri,String name,String mime,long bytes,long time){
            this.file=file;this.uri=uri;this.name=name==null?"Unnamed":name;this.mime=mime==null?"application/octet-stream":mime;
            this.bytes=bytes;this.time=time;folder=Document.MIME_TYPE_DIR.equals(mime);
        }
    }
    static String kind(Entry e){
        if(e.folder)return "Folder";
        String suffix=ext(e.name);
        return suffix.isEmpty()?"File":suffix.toUpperCase(Locale.ROOT)+" file";
    }
    TextView column(String value){
        TextView t=d.label(value,13);t.setSingleLine();t.setTextColor(0xffcdc9cd);t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }
    static String ext(String name){int dot=name.lastIndexOf('.');return dot<0?"":name.substring(dot+1).toLowerCase(Locale.ROOT);}
    static String type(String name){String m=MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext(name));return m==null?"application/octet-stream":m;}
    static String size(long n){return n<1024?n+" B":n<1048576?String.format(Locale.ROOT,"%.1f KB",n/1024d):String.format(Locale.ROOT,"%.1f MB",n/1048576d);}
    static void open(Desk d){window(d);}
    static void openPlace(Desk d,String folder){window(d).sharedFolder(folder);}
    static Explorer window(Desk d){
        for(Desk.Pane pane:d.panes){
            if(pane.body instanceof Explorer){
                d.dismissMenu();
                pane.focusPane();
                return (Explorer)pane.body;
            }
        }
        Explorer explorer=new Explorer(d);
        Desk.Pane pane=d.pane("SimpleFiles",explorer,880,530,-1);
        pane.place((d.layer.getWidth()-pane.w)/2,(d.layer.getHeight()-pane.ySize)/2,pane.w,pane.ySize);
        return explorer;
    }
    static void access(Desk d){
        LinearLayout box=d.row(true);
        box.addView(d.label("SimpleFiles can browse its own workspace immediately. Choose a specific folder or allow Android shared-storage access.",15));
        box.addView(d.menuOption("Choose a folder…",android.R.drawable.ic_menu_add,()->{d.hideSheet();choose(d.h);}));
        if(Build.VERSION.SDK_INT>=30) box.addView(d.menuOption("Android shared storage…",android.R.drawable.ic_menu_save,()->{
            d.hideSheet();d.open(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+d.h.getPackageName())));
        }));
        d.sheet("File access",box,"Close",null);
    }
    static void choose(Home h){
        try{h.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),30);}
        catch(Exception e){h.main.info("Folder picker unavailable","Android did not provide a folder picker. Shared storage can also be granted in Control Panel.");}
    }
    static void grant(Home h,Intent data){
        try{
            Uri tree=data.getData();int flags=data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            h.getContentResolver().takePersistableUriPermission(tree,flags);
            h.p.edit().putString("tree",tree.toString()).apply();
            open(h.main);for(Desk.Pane p:h.main.panes)if(p.body instanceof Explorer)((Explorer)p.body).tree();
        }catch(Exception e){h.main.info("Folder access",e.toString());}
    }
    Explorer(Desk desk){
        super(desk.c);d=desk;h=d.h;files=new ExplorerFiles(this);setOrientation(VERTICAL);
        strip=new TabStrip(d,"New file tab",this::newTab);
        addView(strip,-1,d.dp(35));
        LinearLayout toolbar=d.row(false);toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setBackground(new Glass(Glass.BAR,d.dp(4)));
        backButton=navigation("‹","Back",()->navigate(back,forward));
        forwardButton=navigation("›","Forward",()->navigate(forward,back));
        upButton=navigation("↑","Up one level",this::up);
        toolbar.addView(backButton,d.dp(36),-1);
        toolbar.addView(forwardButton,d.dp(36),-1);
        toolbar.addView(upButton,d.dp(36),-1);
        placesButton=navigation("☰","Places",this::placesMenu);
        placesButton.setVisibility(GONE);
        toolbar.addView(placesButton,d.dp(35),-1);
        toolbar.addView(navigation("⌂","Workspace",this::local),d.dp(36),-1);
        address=new HorizontalScrollView(d.c);
        address.setFillViewport(true);
        address.setBackground(new Glass(Glass.WELL,d.dp(4)));
        crumb=d.row(false);address.addView(crumb,-2,-1);toolbar.addView(address,d.flex());
        toolbar.addView(navigation("↻","Refresh folder",this::load),d.dp(40),-1);
        toolbar.addView(navigation("⚙","Folder settings",this::viewSettings),d.dp(40),-1);
        search=new EditText(d.c);
        search.setTextColor(d.ink);
        search.setHintTextColor(0xffbaaeb2);
        search.setHint("Search this folder");
        search.setSingleLine();
        search.setTextSize(13);
        search.setPadding(d.dp(9),0,d.dp(6),0);
        search.setBackground(new Glass(Glass.WELL,d.dp(4)));
        toolbar.addView(search,d.dp(146),-1);
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable s){filter();}
        });
        addView(toolbar,-1,d.dp(41));

        LinearLayout commands=d.row(false);
        commands.setBackground(new Glass(Glass.BAR,d.dp(4)));
        command(commands,"cut","Cut",()->clipboard(true));
        command(commands,"copy","Copy",()->clipboard(false));
        command(commands,"paste","Paste",this::paste);
        command(commands,"rename","Rename",this::rename);
        command(commands,"delete","Delete",this::delete);
        command(commands,"new","New folder",this::createFolder);
        command(commands,"select","Select all",this::selectAll);
        command(commands,"share","Share",this::share);
        command(commands,"info","Properties",this::properties);
        command(commands,"pin","Pin folder",this::pin);
        viewButton=d.button("Icons",this::toggleView);
        commands.addView(viewButton,-2,-1);
        commands.addView(d.button("Sort",this::chooseSort),-2,-1);
        HorizontalScrollView ribbon=new HorizontalScrollView(d.c);
        ribbon.setFillViewport(true);
        ribbon.addView(commands,-2,-1);
        addView(ribbon,-1,d.dp(40));
        LinearLayout columns=d.row(false);
        places=d.row(true);places.setPadding(d.dp(7),d.dp(8),d.dp(7),d.dp(8));
        places.setBackground(new Glass(Glass.WELL,d.dp(4)));
        placesScroll=d.scroll(places);
        columns.addView(placesScroll,d.dp(160),-1);
        LinearLayout right=d.row(true);columns.addView(right,d.flex());addView(columns,d.fill());
        headers=d.row(false);headers.setBackground(new Glass(Glass.BAR,d.dp(4)));
        headers.addView(d.button("Name",()->sortBy(0)),d.flex());
        sizeHeader=d.button("Size",()->sortBy(1));dateHeader=d.button("Date modified",()->sortBy(2));
        typeHeader=d.button("Type",()->sortBy(3));
        headers.addView(typeHeader,d.dp(92),-1);
        headers.addView(sizeHeader,d.dp(89),-1);headers.addView(dateHeader,d.dp(128),-1);
        right.addView(headers,-1,d.dp(37));
        list=new ListView(d.c);list.setBackgroundColor(0xff202023);list.setDivider(null);list.setAdapter(adapter);
        list.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,orr,ob)->{if(r-l!=orr-ol)list.post(()->{sizeHeader.setVisibility(getWidth()>=d.dp(585)?VISIBLE:GONE);dateHeader.setVisibility(sizeHeader.getVisibility());typeHeader.setVisibility(getWidth()>=d.dp(735)?VISIBLE:GONE);render();});});
        list.setOnItemClickListener((p,v,i,id)->activate(i));
        list.setOnItemLongClickListener((p,v,i,id)->{selectForContext(i);return true;});
        list.setOnKeyListener((v,key,event)->keys(list,key,event));
        right.addView(list,d.fill());
        icons=new GridView(d.c);
        icons.setNumColumns(GridView.AUTO_FIT);
        icons.setColumnWidth(d.dp(116));
        icons.setVerticalSpacing(d.dp(4));
        icons.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        icons.setBackgroundColor(0xff202023);
        icons.setAdapter(new BaseAdapter(){
            public int getCount(){return entries.size();}
            public Entry getItem(int position){return entries.get(position);}
            public long getItemId(int position){return position;}
            public View getView(int i,View old,ViewGroup parent){
                Entry entry=getItem(i);
                TextView tile=d.decorate(d.label(displayName(entry),13),new FileIcon(entry.folder,ext(entry.name),h),true);
                tile.setLayoutParams(new AbsListView.LayoutParams(-1,d.dp(88)));
                if(selectedItems.contains(entry))tile.setBackground(new Glass(Glass.SELECT,d.dp(5)));
                tile.setOnContextClickListener(v->{selectForContext(i);return true;});
                enableShortcutDrag(tile,entry,i);
                return tile;
            }
        });
        icons.setOnItemClickListener((p,v,i,id)->activate(i));
        icons.setOnItemLongClickListener((p,v,i,id)->{selectForContext(i);return true;});
        icons.setOnKeyListener((v,key,event)->keys(icons,key,event));
        right.addView(icons,d.fill());
        LinearLayout footer=d.row(false);footer.setBackground(new Glass(Glass.BAR,d.dp(4)));
        status=d.label("",13);footer.addView(status,d.flex());
        addView(footer,-1,d.dp(32));
        newTab();
        if(h.p.getString("tree",null)!=null)tree();
        else if(Build.VERSION.SDK_INT>=30&&Environment.isExternalStorageManager())shared();
    }
    @Override protected void onMeasure(int width,int height){
        int available=MeasureSpec.getSize(width);
        boolean narrow=available<d.dp(540);
        placesScroll.setVisibility(narrow?GONE:VISIBLE);
        placesButton.setVisibility(narrow?VISIBLE:GONE);
        search.getLayoutParams().width=d.dp(narrow?Math.max(64,Math.min(107,d.units(available)/3)):146);
        super.onMeasure(width,height);
    }
    private void placesMenu(){
        LinearLayout list=d.row(true);
        placeOption(list,"Workspace",this::local);
        placeOption(list,"Shared storage",this::shared);
        placeOption(list,"Selected folder",this::tree);
        placeOption(list,"Documents",()->sharedFolder("Documents"));
        placeOption(list,"Downloads",()->sharedFolder("Download"));
        placeOption(list,"Pictures",()->sharedFolder("Pictures"));
        placeOption(list,"Music",()->sharedFolder("Music"));
        for(String pin:h.p.getStringSet("filePins",Collections.emptySet())){
            Entry entry=pinnedEntry(pin);
            if(entry!=null)placeOption(list,entry.name,()->reset(entry));
        }
        placeOption(list,"Add a location…",()->access(d));
        list.addView(d.label("System",13));
        placeOption(list,"Control Panel",d::settings);
        placeOption(list,"Network",()->NetworkSettings.center(d.control()));
        placeOption(list,"System",()->d.control().catalog.open("System"));
        d.sheet("Locations",list,"Close",null);
    }
    private void placeOption(LinearLayout parent,String label,Runnable open){
        parent.addView(d.menuOption(label,android.R.drawable.ic_menu_directions,()->{d.hideSheet();open.run();}));
    }
    private void newTab(){
        if(tabs.size()>=20){d.toast("SimpleFiles is at its tab limit.");return;}
        saveTab();
        File workspace=new File(h.getFilesDir(),"SimpleFiles");
        workspace.mkdirs();
        FileTab tab=new FileTab();
        tab.path.add(new Entry(workspace));
        tabs.add(tab);
        switchTab(tabs.size()-1);
    }
    private void saveTab(){
        if(tabs.isEmpty())return;
        FileTab tab=tabs.get(active);
        tab.path.clear();
        tab.path.addAll(directories);
        tab.query=search.getText().toString();
        tab.icons=grid;
        tab.sort=sort;
        tab.descending=descending;
        tab.position=(grid?icons:list).getFirstVisiblePosition();
    }
    private void switchTab(int index){
        active=index;
        FileTab tab=tabs.get(index);
        back=tab.back;
        forward=tab.forward;
        grid=tab.icons;
        sort=tab.sort;
        descending=tab.descending;
        directories.clear();
        directories.addAll(tab.path);
        search.setText(tab.query);
        updateView();
        restorePosition=tab.position;
        load();
    }
    private void closeTab(int index){
        if(tabs.size()<=1)return;
        saveTab();
        tabs.remove(index);
        int next=index==active?Math.min(index,tabs.size()-1):index<active?active-1:active;
        switchTab(next);
    }
    private void showTabs(){
        ArrayList<String> names=new ArrayList<>();
        for(int i=0;i<tabs.size();i++){
            List<Entry> path=i==active?directories:tabs.get(i).path;
            names.add(path.isEmpty()?"Workspace":path.get(path.size()-1).name);
        }
        strip.show(names,active,index->{saveTab();switchTab(index);},this::closeTab);
    }
    boolean shortcut(KeyEvent event){
        if(!event.isCtrlPressed())return false;
        switch(event.getKeyCode()){
            case KeyEvent.KEYCODE_T:newTab();return true;
            case KeyEvent.KEYCODE_W:closeTab(active);return true;
            case KeyEvent.KEYCODE_TAB:
                saveTab();
                switchTab(Math.floorMod(active+(event.isShiftPressed()?-1:1),tabs.size()));
                return true;
            case KeyEvent.KEYCODE_A:selectAll();return true;
            case KeyEvent.KEYCODE_C:clipboard(false);return true;
            case KeyEvent.KEYCODE_X:clipboard(true);return true;
            case KeyEvent.KEYCODE_V:paste();return true;
            default:return false;
        }
    }
    private void enableShortcutDrag(View tile,Entry entry,int index){
        tile.setOnClickListener(v->activate(index));
        tile.setOnLongClickListener(v->{selectForContext(index);return true;});
        tile.setOnTouchListener(new OnTouchListener(){
            float x,y;
            boolean dragging;
            public boolean onTouch(View view,MotionEvent event){
                if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                    x=event.getX();y=event.getY();dragging=false;
                    return false;
                }
                if(event.getActionMasked()!=MotionEvent.ACTION_MOVE||dragging)return false;
                float horizontal=Math.abs(event.getX()-x),vertical=Math.abs(event.getY()-y);
                int slop=ViewConfiguration.get(d.c).getScaledTouchSlop();
                if(horizontal>2*slop&&horizontal>vertical*1.5f){
                    view.cancelLongPress();
                    dragging=DesktopLayout.startDrag(view,entry,entry.name);
                }
                return dragging;
            }
        });
    }

    private void activate(int index){
        if(index<0||index>=entries.size())return;
        long time=SystemClock.uptimeMillis();
        Entry entry=entries.get(index);
        boolean extend=rangeSelection;
        if(!extend&&h.p.getBoolean("filesSingleClick",false)){
            selectedItems.clear();
            selectedItems.add(entry);
            selection=index;
            openSelected();
            return;
        }
        if(!extend){
            selectedItems.clear();
            selectedItems.add(entry);
        }else if(!selectedItems.add(entry))selectedItems.remove(entry);
        selection=selectedItems.contains(entry)?index:
                selectedItems.isEmpty()?-1:entries.indexOf(selectedItems.iterator().next());
        render();
        if(!extend && lastIndex==index && time-lastClick<510){lastIndex=-1;openSelected();return;}
        lastIndex=index;
        lastClick=time;
    }
    private boolean rangeSelection;
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN)
            rangeSelection=(event.getMetaState()&(KeyEvent.META_CTRL_ON|KeyEvent.META_SHIFT_ON))!=0;
        return super.dispatchTouchEvent(event);
    }
    private void selectForContext(int index){
        if(index<0||index>=entries.size())return;
        Entry entry=entries.get(index);
        if(!selectedItems.contains(entry)){selectedItems.clear();selectedItems.add(entry);}
        selection=index;
        render();context();
    }
    private boolean keys(AbsListView view,int key,KeyEvent event){
        if(event.getAction()!=KeyEvent.ACTION_DOWN)return false;
        if(key==KeyEvent.KEYCODE_ENTER){
            int index=view.getSelectedItemPosition();
            if(index>=0){selection=index;selectedItems.clear();selectedItems.add(entries.get(index));}
            openSelected();return true;
        }
        if(key==KeyEvent.KEYCODE_FORWARD_DEL){delete();return true;}
        if(key==KeyEvent.KEYCODE_DEL){up();return true;}
        if(key==KeyEvent.KEYCODE_F2){rename();return true;}
        return false;
    }
    private void updateView(){
        icons.setVisibility(grid?VISIBLE:GONE);list.setVisibility(grid?GONE:VISIBLE);
        headers.setVisibility(grid?GONE:VISIBLE);viewButton.setText(grid?"Details":"Icons");
    }
    private void toggleView(){
        grid=!grid;updateView();render();
    }
    private void chooseSort(){
        LinearLayout choices=d.row(true);
        String[] names={"Name","Size","Date modified","Type"};
        for(int i=0;i<names.length;i++){
            int option=i;
            choices.addView(d.menuOption(names[i]+(i==sort?(descending?"  ↓":"  ↑"):""),android.R.drawable.ic_menu_sort_by_size,()->{
                d.hideSheet();sortBy(option);
            }));
        }
        d.sheet("Sort by",choices,"Close",null);
    }
    private void viewSettings(){
        LinearLayout options=d.row(true);
        options.addView(d.menuOption("Enter folder path…",android.R.drawable.ic_menu_edit,()->{d.hideSheet();enterPath();}));
        options.addView(d.menuOption("Choose folder or storage access…",android.R.drawable.ic_menu_save,()->{d.hideSheet();access(d);}));
        options.addView(d.menuOption(grid?"Switch to details":"Switch to icons",android.R.drawable.ic_menu_view,()->{d.hideSheet();toggleView();}));
        options.addView(d.menuOption("Sort…",android.R.drawable.ic_menu_sort_by_size,()->{d.hideSheet();chooseSort();}));
        options.addView(d.menuOption("Control Panel",android.R.drawable.ic_menu_preferences,()->{d.hideSheet();d.settings();}));
        options.addView(d.menuOption("File Explorer Options",android.R.drawable.ic_menu_manage,()->{d.hideSheet();d.control().showPage(2);}));
        d.sheet("SimpleFiles settings",options,"Close",null);
    }
    private void enterPath(){
        Entry here=directories.get(directories.size()-1);
        d.edit("Open folder path or Control Panel location",here.file==null?"":here.file.getAbsolutePath(),value->{
            String route=value.trim();
            if(route.equalsIgnoreCase("Control Panel")){d.settings();return;}
            if(route.regionMatches(true,0,"control:",0,8)
                    ||route.regionMatches(true,0,"Control Panel\\",0,14)){
                int separator=Math.max(route.lastIndexOf('\\'),route.indexOf(':'));
                String location=route.substring(separator+1).trim();
                Control panel=d.control();
                if(!panel.catalog.open(location))panel.catalog.search(location);
                return;
            }
            try{
                File folder=new File(route).getCanonicalFile();
                File workspace=new File(h.getFilesDir(),"SimpleFiles").getCanonicalFile(),storage=Environment.getExternalStorageDirectory().getCanonicalFile();
                File root=within(folder,workspace)?workspace:within(folder,storage)?storage:null;
                if(root==null||!folder.isDirectory())throw new IOException("Choose a folder in shared storage or Workspace.");
                if(root.equals(storage)&&Build.VERSION.SDK_INT>=30&&!Environment.isExternalStorageManager()){access(d);return;}
                ArrayList<Entry> path=new ArrayList<>();
                for(File item=folder;item!=null&&within(item,root);item=item.getParentFile())path.add(0,new Entry(item));
                visit(path);
            }catch(Exception e){d.info("Open folder path",e.getMessage());}
        });
    }
    private static boolean within(File file,File root){
        return file.equals(root)||file.getPath().startsWith(root.getPath()+File.separator);
    }
    void local(){File file=new File(h.getFilesDir(),"SimpleFiles");file.mkdirs();reset(new Entry(file));}
    TextView navigation(String symbol,String description,Runnable action){
        TextView button=d.center(symbol,action);
        button.setContentDescription(description);
        button.setTooltipText(description);
        return button;
    }
    void command(LinearLayout bar,String glyph,String name,Runnable action){
        TextView button=d.decorate(d.button(name,action),new ActionIcon(glyph,0xffffadbc),false);
        button.setTooltipText(name);
        bar.addView(button,-2,-1);
    }
    void shared(){sharedFolder(null);}
    void sharedFolder(String folder){
        if(Build.VERSION.SDK_INT>=30&&!Environment.isExternalStorageManager()){access(d);return;}
        if(Build.VERSION.SDK_INT<30&&h.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            h.requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE},33);
            return;
        }
        File root=Environment.getExternalStorageDirectory();
        Entry storage=new Entry(root,null,"Shared storage",Document.MIME_TYPE_DIR,0,root.lastModified());
        if(folder==null){reset(storage);return;}
        File target=new File(root,folder);
        if(!target.isDirectory()){d.toast("This location is unavailable.");return;}
        visit(Arrays.asList(storage,new Entry(target)));
    }
    void tree(){
        String raw=h.p.getString("tree",null);
        if(raw==null){choose(h);return;}
        Uri uri=Uri.parse(raw);String id=DocumentsContract.getTreeDocumentId(uri);
        String label=id.substring(Math.max(id.lastIndexOf('/'),id.lastIndexOf(':'))+1);
        if(label.isEmpty())label="Selected folder";
        reset(new Entry(DocumentsContract.buildDocumentUriUsingTree(uri,id),label,Document.MIME_TYPE_DIR,0,0));
    }
    void reset(Entry root){visit(Collections.singletonList(root));}
    void backLocation(){
        if(!back.isEmpty())navigate(back,forward);
        else up();
    }
    void up(){if(directories.size()>1)jump(directories.size()-2);}
    void jump(int index){
        if(index==directories.size()-1)return;
        visit(new ArrayList<>(directories.subList(0,index+1)));
    }
    void visit(List<Entry> location){
        if(!directories.isEmpty()){
            back.push(new ArrayList<>(directories));
            if(back.size()>40)back.removeLast();
        }
        forward.clear();
        showLocation(location);
    }
    void navigate(ArrayDeque<List<Entry>> from,ArrayDeque<List<Entry>> to){
        if(from.isEmpty())return;
        to.push(new ArrayList<>(directories));
        showLocation(from.pop());
    }
    void showLocation(List<Entry> location){
        directories.clear();
        directories.addAll(location);
        search.setText("");
        load();
    }
    void filter(){
        String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        entries.clear();
        boolean hidden=h.p.getBoolean("filesShowHidden",true);
        for(Entry entry:contents){
            if((hidden||!entry.name.startsWith("."))&&entry.name.toLowerCase(Locale.ROOT).contains(query))
                entries.add(entry);
        }
        order();
        render();
    }
    String displayName(Entry entry){
        if(entry.folder||h.p.getBoolean("filesExtensions",true))return entry.name;
        int dot=entry.name.lastIndexOf('.');
        return dot>0?entry.name.substring(0,dot):entry.name;
    }
    void applyFolderOptions(){filter();}
    void sortBy(int type){descending=type==sort&&!descending;sort=type;order();render();}
    void order(){
        Comparator<Entry> cmp=sort==1?Comparator.comparingLong(e->e.bytes):sort==2?Comparator.comparingLong(e->e.time):sort==3?Comparator.comparing(Explorer::kind,String.CASE_INSENSITIVE_ORDER):Comparator.comparing(e->e.name,String.CASE_INSENSITIVE_ORDER);
        if(descending)cmp=cmp.reversed();
        entries.sort(Comparator.<Entry,Boolean>comparing(e->!e.folder).thenComparing(cmp));
        selection=-1;selectedItems.retainAll(entries);lastIndex=-1;
    }
    void render(){
        adapter.notifyDataSetChanged();
        ((BaseAdapter)icons.getAdapter()).notifyDataSetChanged();
        if(selectedItems.size()>1){status.setText(selectedItems.size()+" selected");return;}
        if(selection>=0&&selection<entries.size()){
            Entry e=entries.get(selection);status.setText(e.name+(e.folder?"":"   •   "+size(e.bytes)));
        }else status.setText(entries.size()+" items");
    }
    void load(){
        final int seq=++request;Entry here=directories.get(directories.size()-1);
        int scrollPosition=restorePosition;
        restorePosition=0;
        showTabs();
        selectedItems.clear();
        crumb.removeAllViews();places.removeAllViews();entries.clear();contents.clear();selection=-1;lastIndex=-1;render();
        backButton.setEnabled(!back.isEmpty());forwardButton.setEnabled(!forward.isEmpty());
        upButton.setEnabled(directories.size()>1);
        backButton.setAlpha(back.isEmpty()?.45f:1f);forwardButton.setAlpha(forward.isEmpty()?.45f:1f);
        upButton.setAlpha(directories.size()>1?1f:.45f);
        places.addView(d.label("Quick access",13));
        place("Documents",()->sharedFolder("Documents"));
        place("Downloads",()->sharedFolder("Download"));
        place("Pictures",()->sharedFolder("Pictures"));
        place("Music",()->sharedFolder("Music"));
        Set<String> pins=h.p.getStringSet("filePins",Collections.emptySet());
        for(String pin:pins){
            Entry entry=pinnedEntry(pin);
            if(entry!=null)place(entry.name,()->reset(entry));
        }
        places.addView(d.label("Storage",13));
        place("Workspace",this::local);
        place("Shared storage",this::shared);
        place("Selected folder",this::tree);
        places.addView(d.button("Add location…",()->access(d)));
        places.addView(d.label("System",13));
        place("Control Panel",d::settings);
        place("Network",()->NetworkSettings.center(d.control()));
        place("System",()->d.control().catalog.open("System"));
        for(int i=0;i<directories.size();i++){
            int j=i;crumb.addView(d.button((i==0?"":"›  ")+directories.get(i).name,()->jump(j)),-2,-1);
        }
        address.post(()->address.fullScroll(View.FOCUS_RIGHT));
        status.setText("Reading folder…");
        h.worker.execute(()->{
            ArrayList<Entry> found=new ArrayList<>();String failure=null;
            try{
                found.addAll(files.children(here));
            }catch(Exception e){failure=e.getMessage();}
            String error=failure;
            h.runOnUiThread(()->{
                if(seq!=request)return;
                contents.addAll(found);filter();
                if(scrollPosition>0)(grid?icons:list).setSelection(Math.min(scrollPosition,Math.max(0,entries.size()-1)));
                if(error!=null)status.setText(error);
            });
        });
    }
    void place(String name,Runnable action){
        places.addView(d.decorate(d.button(name,action),new FileIcon(true,"",h),false),-1,d.dp(38));
    }
    private void clipboard(boolean move){
        if(selectedItems.isEmpty()){d.toast("Select files or folders first.");return;}
        h.clipboard.stage(new ArrayList<>(selectedItems),move);
        d.toast(selectedItems.size()+(move?" ready to move":" ready to copy"));
    }
    private void selectAll(){
        if(selectedItems.size()==entries.size()){selectedItems.clear();selection=-1;}
        else {selectedItems.addAll(entries);selection=entries.isEmpty()?-1:0;}
        render();
    }
    Entry selected(){return selection>=0&&selection<entries.size()?entries.get(selection):null;}
    private void context(){
        Entry item=selected();
        if(item==null)return;
        ShellMenu actions=new ShellMenu(d,this,item.name);
        actions.item(android.R.drawable.ic_menu_view,"Open",this::openSelected);
        actions.item(android.R.drawable.ic_menu_search,"Quick Look",this::quickLook);
        if(GalleryBrowser.isImage(item))
            actions.item(android.R.drawable.ic_menu_gallery,"Edit in SimpleEditor",()->GalleryPane.edit(d,item));
        actions.divider();
        actions.item(android.R.drawable.ic_menu_add,"Add shortcut to desktop",()->d.desktop.addShortcut(item));
        actions.item(android.R.drawable.ic_menu_share,"Copy path",()->{
            h.clipboard.copyText(item.file==null?item.uri.toString():item.file.getPath());
            d.toast("Path copied.");
        });
        actions.item(android.R.drawable.ic_menu_crop,"Cut",()->clipboard(true));
        actions.item(android.R.drawable.ic_menu_save,"Copy",()->clipboard(false));
        actions.divider();
        actions.item(android.R.drawable.ic_menu_edit,"Rename…",this::rename);
        actions.item(android.R.drawable.ic_menu_delete,"Delete…",this::delete);
        actions.item(android.R.drawable.ic_menu_info_details,"Properties",this::properties);
        actions.show();
    }
    void paste(){
        ShellClipboard.Files batch=h.clipboard.files;
        if(batch.items.isEmpty()){d.toast("Cut or copy items first.");return;}
        Entry here=directories.get(directories.size()-1);
        List<Entry> items=new ArrayList<>(batch.items);
        boolean moving=batch.move;
        for(Entry from:items){
            if(from.uri!=null&&from.folder){
                for(Entry ancestor:directories)if(from.uri.equals(ancestor.uri)){
                    d.toast("Choose a destination outside "+from.name+".");return;
                }
            }
        }
        mutate(()->{
            for(Entry from:items){
                files.copy(from,here,moving);
                if(moving)h.runOnUiThread(()->{h.clipboard.completed(batch,from);});
            }
        });
    }
    private void delete(){
        if(selectedItems.isEmpty()){d.toast("Select items to delete.");return;}
        List<Entry> items=new ArrayList<>(selectedItems);
        d.ask("Delete "+items.size()+" item(s)?","This removes the selected items and all contents of selected folders.","Delete",
                ()->mutate(()->{for(Entry item:items)files.delete(item,0);}));
    }
    private void share(){
        if(selectedItems.isEmpty()){d.toast("Select files to share.");return;}
        files.share(new ArrayList<>(selectedItems));
    }
    private void properties(){
        Entry entry=selected();
        if(entry==null||selectedItems.size()!=1){d.toast("Select one item for properties.");return;}
        String path=entry.file==null?entry.uri.toString():entry.file.getAbsolutePath();
        d.info(entry.name,kind(entry)+(entry.folder?"":"  •  "+size(entry.bytes))+"\n"
                +(entry.time>0?java.text.DateFormat.getDateTimeInstance().format(new Date(entry.time))+"\n":"")+path);
    }
    private void pin(){
        Entry entry=selected();
        if(entry==null)entry=directories.get(directories.size()-1);
        if(!entry.folder){d.toast("Select a folder to pin.");return;}
        Uri id=entry.file==null?entry.uri:Uri.fromFile(entry.file);
        String pin=id.toString();
        boolean pinned=h.p.getStringSet("filePins",Collections.emptySet()).contains(pin);
        h.toggle("filePins",pin,!pinned);
        d.toast(pinned?"Folder unpinned":"Folder pinned");
        load();
    }
    private Entry pinnedEntry(String value){
        Uri uri=Uri.parse(value);
        if("file".equals(uri.getScheme())&&uri.getPath()!=null)return new Entry(new File(uri.getPath()));
        if(!"content".equals(uri.getScheme()))return null;
        try{
            String path=DocumentsContract.getDocumentId(uri);
            String name=path.substring(Math.max(path.lastIndexOf('/'),path.lastIndexOf(':'))+1);
            return new Entry(uri,name.isEmpty()?"Pinned folder":name,Document.MIME_TYPE_DIR,0,0);
        }catch(IllegalArgumentException e){return null;}
    }
    void mutate(RunnableWithError job){
        h.worker.execute(()->{
            try{job.run();h.runOnUiThread(this::load);}catch(Exception e){h.runOnUiThread(()->{load();d.info("SimpleFiles",e.getMessage());});}
        });
    }
    interface RunnableWithError{void run() throws Exception;}
    String filename(String raw)throws IOException{
        String s=raw.trim();
        if(s.isEmpty()||s.equals(".")||s.equals("..")||s.contains("/")||s.contains("\\")||s.indexOf(0)>=0)throw new IOException("Enter a single valid name.");
        return s;
    }
    void createFolder(){
        Entry here=directories.get(directories.size()-1);
        d.edit("Create folder","New folder",raw->mutate(()->{
            String name=filename(raw);
            if(here.file!=null){if(!new File(here.file,name).mkdir())throw new IOException("Could not create "+name+".");}
            else if(DocumentsContract.createDocument(h.getContentResolver(),here.uri,Document.MIME_TYPE_DIR,name)==null)throw new IOException("The provider declined to create the folder.");
        }));
    }
    void rename(){
        Entry e=selected();if(e==null||selectedItems.size()!=1){d.toast("Select one file or folder to rename.");return;}
        d.edit("Rename",e.name,raw->mutate(()->{
            String name=filename(raw);if(name.equals(e.name))return;
            if(e.file!=null){
                File dest=new File(e.file.getParentFile(),name);
                if(dest.exists()||!e.file.renameTo(dest))throw new IOException("Could not rename to "+name+".");
            }else if(DocumentsContract.renameDocument(h.getContentResolver(),e.uri,name)==null)throw new IOException("The provider declined to rename the item.");
        }));
    }
    InputStream stream(Entry e)throws IOException{
        InputStream in=e.file!=null?new FileInputStream(e.file):h.getContentResolver().openInputStream(e.uri);
        if(in==null)throw new IOException("File is unavailable.");
        return in;
    }
    boolean quickLook(){
        Entry item=selected();
        if(item==null)return false;
        QuickLook.open(d,item,true);return true;
    }

    static void openShortcut(Desk desk,Uri uri,String title,boolean folder){
        try{
            Entry item;
            if("file".equals(uri.getScheme())&&uri.getPath()!=null){
                File target=new File(uri.getPath()).getCanonicalFile();
                File privateRoot=new File(desk.h.getFilesDir(),"SimpleFiles").getCanonicalFile();
                File publicRoot=Environment.getExternalStorageDirectory().getCanonicalFile();
                if(!target.exists()||(!within(target,privateRoot)&&!within(target,publicRoot)))
                    throw new IOException("The target no longer exists or is outside available storage.");
                item=new Entry(target);
            }else if("content".equals(uri.getScheme())){
                String mime=folder?Document.MIME_TYPE_DIR:desk.h.getContentResolver().getType(uri);
                item=new Entry(uri,title,mime,0,0);
            }else throw new IOException("Unsupported shortcut.");
            if(item.folder){
                Explorer explorer=window(desk);
                explorer.reset(item);
            }else if(GalleryBrowser.isImage(item))GalleryBrowser.openImage(desk,item,Collections.singletonList(item));
            else QuickLook.open(desk,item,false);
        }catch(Exception error){desk.info("Desktop shortcut",String.valueOf(error.getMessage()));}
    }

    void openSelected(){
        Entry e=selected();if(e==null){d.toast("Select a file or folder first.");return;}
        if(e.folder){ArrayList<Entry> next=new ArrayList<>(directories);next.add(e);visit(next);}
        else if(e.mime.startsWith("audio/"))PlayerPane.openFile(d,e);
        else if(GalleryBrowser.isImage(e))GalleryBrowser.openImage(d,e,entries);
        else QuickLook.open(d,e,false);
    }
}
