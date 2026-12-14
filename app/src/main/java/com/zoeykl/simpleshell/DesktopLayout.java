package com.zoeykl.simpleshell;

import android.content.ClipData;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.File;
import java.util.*;

final class DesktopLayout extends FrameLayout {
    private static final String CONFIG="desktopLayout";
    final Desk desk;
    private final LinkedHashMap<String,Item> saved=new LinkedHashMap<>();
    private final LinkedHashMap<String,View> shown=new LinkedHashMap<>();
    private final HashMap<String,int[]> cells=new HashMap<>();

    static final class Item {
        String id,kind,title,target,parent="";
        int col=-1,row=-1;
        Item(String id,String kind,String title,String target){
            this.id=id;this.kind=kind;this.title=title;this.target=target;
        }
    }

    DesktopLayout(Desk desk){
        super(desk.c);this.desk=desk;
        setOnLongClickListener(v->{backgroundMenu();return true;});
        setOnContextClickListener(v->{backgroundMenu();return true;});
        setOnDragListener((v,event)->{
            Object data=event.getLocalState();
            if(!(data instanceof String)&&!(data instanceof Explorer.Entry))return false;
            if(event.getAction()==DragEvent.ACTION_DROP){
                reloadModel();
                Item item=data instanceof String?resolved((String)data):fileItem((Explorer.Entry)data);
                if(item==null)return false;
                drop(item,(int)event.getX(),(int)event.getY());
            }
            return true;
        });
    }

    private void reloadModel(){
        saved.clear();
        try{
            JSONArray json=new JSONArray(desk.h.p.getString(CONFIG,"[]"));
            for(int i=0;i<json.length();i++){
                JSONObject object=json.getJSONObject(i);
                Item item=new Item(object.getString("id"),object.getString("kind"),object.getString("title"),object.optString("target"));
                item.parent=object.optString("parent");
                item.col=object.optInt("col",-1);item.row=object.optInt("row",-1);
                saved.put(item.id,item);
            }
        }catch(JSONException ignored){}
    }

    private void save(){
        JSONArray array=new JSONArray();
        for(Item item:saved.values()){
            JSONObject object=new JSONObject();
            try{
                object.put("id",item.id).put("kind",item.kind).put("title",item.title).put("target",item.target)
                        .put("parent",item.parent).put("col",item.col).put("row",item.row);
                array.put(object);
            }catch(JSONException ignored){}
        }
        desk.h.p.edit().putString(CONFIG,array.toString()).apply();
        for(Desk screen:desk.h.desks)screen.desktop.refresh();
    }

    void refresh(){
        reloadModel();removeAllViews();shown.clear();
        if(desk.h.p.getBoolean("desktopShortcuts",true)){
            show(resolved("files"));show(resolved("control"));
        }
        for(Program program:desk.h.apps)if(desk.has("desktop",program))show(resolved("app:"+program.key));
        for(Item item:saved.values())if(!entitlementItem(item))show(item);
        requestLayout();
    }

    private boolean entitlementItem(Item item){return "app".equals(item.kind)||"builtin".equals(item.kind);}
    private Item resolved(String id){
        Item stored=saved.get(id);
        if(stored!=null)return stored;
        if(id.equals("files"))return new Item(id,"builtin","SimpleFiles","files");
        if(id.equals("control"))return new Item(id,"builtin","Control Panel","control");
        if(id.startsWith("app:"))for(Program program:desk.h.apps)
            if(program.key.equals(id.substring(4)))return new Item(id,"app",program.title,program.key);
        return null;
    }

    private void show(Item item){
        if(item==null||!item.parent.isEmpty()||shown.containsKey(item.id))return;
        LinearLayout tile=desk.row(true);
        tile.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        tile.setFocusable(true);tile.setClickable(true);tile.setContentDescription(item.title);
        tile.setTooltipText(item.title);
        int icon=desk.dp(Math.round(desk.iconWidth()*.53f));
        tile.addView(new LauncherIcon(desk,icon(item),3),icon,icon);
        TextView label=desk.label(item.title,13);
        label.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        label.setMaxLines(2);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setTextColor(Color.WHITE);label.setPadding(desk.dp(2),0,desk.dp(2),0);
        tile.addView(label,-1,-2);
        tile.setOnClickListener(v->open(item));
        tile.setOnLongClickListener(v->{itemMenu(item,v);return true;});
        tile.setOnContextClickListener(v->{itemMenu(item,v);return true;});
        tile.setOnTouchListener(new OnTouchListener(){
            float x,y;
            public boolean onTouch(View view,MotionEvent event){
                if(event.getActionMasked()==MotionEvent.ACTION_DOWN){x=event.getX();y=event.getY();}
                else if(event.getActionMasked()==MotionEvent.ACTION_MOVE){
                    int slop=ViewConfiguration.get(desk.c).getScaledTouchSlop();
                    if(Math.abs(event.getX()-x)>slop||Math.abs(event.getY()-y)>slop){
                        view.cancelLongPress();
                        return startDrag(view,item.id,item.title);
                    }
                }
                return false;
            }
        });
        addView(tile,new LayoutParams(desk.dp(desk.iconWidth()),desk.dp(desk.iconWidth()+2)));
        shown.put(item.id,tile);
    }

    static boolean startDrag(View view,Object object,String title){
        return view.startDragAndDrop(ClipData.newPlainText("SimpleShell shortcut",title),new View.DragShadowBuilder(view),object,0);
    }

    private Drawable icon(Item item){
        if("app".equals(item.kind))for(Program program:desk.h.apps)
            if(program.key.equals(item.target))return desk.icon(program);
        if("url".equals(item.kind))return desk.h.getDrawable(android.R.drawable.ic_menu_compass);
        if("builtin".equals(item.kind)&&"control".equals(item.target))return desk.h.getDrawable(android.R.drawable.ic_menu_preferences);
        boolean directory="group".equals(item.kind)||"folder".equals(item.kind)||"builtin".equals(item.kind);
        return new FileIcon(directory,Explorer.ext(item.title),desk.h);
    }

    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        int step=desk.dp(desk.iconWidth()+2), columns=Math.max(1,getWidth()/step);
        int rows=Math.max(1,getHeight()/step);
        HashSet<Integer> used=new HashSet<>();
        cells.clear();
        for(String id:shown.keySet()){
            Item item=saved.get(id);
            if(item==null||item.col<0||item.row<0)continue;
            int col=Math.min(columns-1,item.col),row=Math.min(rows-1,item.row);
            if(used.add(row*columns+col))cells.put(id,new int[]{col,row});
        }
        int cursor=0;
        for(Map.Entry<String,View> entry:shown.entrySet()){
            int[] cell=cells.get(entry.getKey());
            if(cell==null){
                while(used.contains(cursor))cursor++;
                cell=new int[]{cursor%columns,cursor/columns};used.add(cursor++);
                cells.put(entry.getKey(),cell);
            }
            int x=cell[0]*step,y=cell[1]*step;
            View tile=entry.getValue();
            tile.layout(x,y,x+tile.getMeasuredWidth(),y+tile.getMeasuredHeight());
        }
    }

    private void drop(Item item,int x,int y){
        int step=desk.dp(desk.iconWidth()+2),cols=Math.max(1,getWidth()/step),rows=Math.max(1,getHeight()/step);
        int col=Math.max(0,Math.min(cols-1,x/step)),row=Math.max(0,Math.min(rows-1,y/step));
        for(Map.Entry<String,int[]> entry:cells.entrySet()){
            if(entry.getValue()[0]!=col||entry.getValue()[1]!=row||entry.getKey().equals(item.id))continue;
            Item target=resolved(entry.getKey());
            if(target!=null&&"group".equals(target.kind)&&!"group".equals(item.kind)){
                item.parent=target.id;
                saved.put(item.id,item);save();return;
            }
            int[] old=cells.get(item.id);
            if(target!=null&&old!=null){
                target.col=old[0];target.row=old[1];saved.put(target.id,target);
            }
            break;
        }
        item.col=col;item.row=row;item.parent="";
        saved.put(item.id,item);save();
    }

    private Item fileItem(Explorer.Entry entry){
        return new Item(UUID.randomUUID().toString(),entry.folder?"folder":"file",entry.name,
                (entry.file==null?entry.uri:Uri.fromFile(entry.file)).toString());
    }

    void addShortcut(Explorer.Entry entry){
        reloadModel();Item item=fileItem(entry);saved.put(item.id,item);save();
        desk.toast("Desktop shortcut added.");
    }

    void paste(){
        if(desk.h.clipboard.files.items.isEmpty()){desk.toast("The file clipboard is empty.");return;}
        reloadModel();
        for(Explorer.Entry entry:desk.h.clipboard.files.items){
            Item shortcut=fileItem(entry);saved.put(shortcut.id,shortcut);
        }
        save();desk.toast("Desktop shortcuts added.");
    }

    private void open(Item item){
        switch(item.kind){
            case "builtin":
                if("files".equals(item.target))desk.files();else desk.settings();break;
            case "app":
                for(Program program:desk.h.apps)if(program.key.equals(item.target)){desk.launch(program);return;}
                desk.toast("This program is unavailable.");break;
            case "group":folder(item);break;
            case "url":BrowserPane.openAddress(desk,item.target);break;
            case "file":case "folder":
                Explorer.openShortcut(desk,Uri.parse(item.target),item.title,"folder".equals(item.kind));
                break;
        }
    }

    private void folder(Item group){
        LinearLayout list=desk.row(true);
        reloadModel();
        for(Item item:saved.values()){
            if(!group.id.equals(item.parent))continue;
            LinearLayout row=desk.row(false);
            row.addView(desk.decorate(desk.menuOption(item.title,()->{desk.hideSheet();open(item);}),icon(item),false),desk.flex());
            TextView back=ControlChrome.button(desk,"↑",()->{
                item.parent="";item.col=-1;item.row=-1;save();folder(group);
            });
            back.setContentDescription("Move "+item.title+" to desktop");
            row.addView(back,desk.dp(48),-1);
            list.addView(row,-1,desk.dp(54));
        }
        if(list.getChildCount()==0)list.addView(desk.label("Drag shortcuts onto this folder to group them.",14));
        desk.sheet(group.title,list,"Close",null);
    }

    void backgroundMenu(){
        ShellMenu actions=new ShellMenu(desk,this,"Desktop");
        actions.item(android.R.drawable.ic_menu_add,"New desktop folder…",
                ()->desk.edit("Desktop folder","New folder",name->create("group",name,"")));
        actions.item(android.R.drawable.ic_menu_compass,"New web shortcut…",()->desk.edit("Web address","https://",address->{
            Uri uri=Uri.parse(address.trim());
            if(!("https".equals(uri.getScheme())||"http".equals(uri.getScheme()))||uri.getHost()==null||uri.getUserInfo()!=null){
                desk.info("Web shortcut","Enter an HTTP or HTTPS address.");return;
            }
            desk.edit("Shortcut name",uri.getHost(),name->create("url",name,uri.toString()));
        }));
        actions.item(android.R.drawable.ic_menu_save,"Paste file shortcuts",this::paste);
        actions.item(android.R.drawable.ic_menu_edit,"Clipboard",()->desk.h.clipboard.show(desk));
        actions.item(android.R.drawable.ic_menu_agenda,"All desktop shortcuts",this::allShortcuts);
        actions.divider();
        actions.item(android.R.drawable.ic_menu_preferences,"Control Panel",desk::settings);
        actions.item(android.R.drawable.ic_menu_view,"Display settings",()->desk.control().showPage(0));
        actions.item(android.R.drawable.ic_menu_gallery,"Personalization",()->desk.control().showPage(6));
        actions.show();
    }

    private void allShortcuts(){
        reloadModel();
        LinearLayout rows=desk.row(true);
        for(String id:shown.keySet()){
            Item item=resolved(id);
            if(item!=null)rows.addView(desk.decorate(desk.menuOption(item.title,()->{desk.hideSheet();open(item);}),icon(item),false));
        }
        if(rows.getChildCount()==0)rows.addView(desk.label("There are no desktop shortcuts.",14));
        desk.sheet("Desktop shortcuts",rows,"Close",null);
    }

    private void create(String kind,String name,String target){
        if(name.trim().isEmpty())return;
        reloadModel();
        Item item=new Item(UUID.randomUUID().toString(),kind,name.trim(),target);
        saved.put(item.id,item);save();
    }

    private void itemMenu(Item item,View anchor){
        ShellMenu actions=new ShellMenu(desk,anchor,item.title);
        actions.item(android.R.drawable.ic_menu_view,"Open",()->open(item));
        actions.divider();
        actions.item(android.R.drawable.ic_menu_edit,"Rename shortcut…",()->desk.edit("Rename shortcut",item.title,name->{
            if(name.trim().isEmpty())return;
            reloadModel();Item current=resolved(item.id);
            if(current!=null){current.title=name.trim();saved.put(item.id,current);save();}
        }));
        if(!"builtin".equals(item.kind))actions.item(android.R.drawable.ic_menu_delete,"Remove from desktop",()->{
            reloadModel();saved.remove(item.id);
            if("app".equals(item.kind))desk.h.toggle("desktop",item.target,false);
            if("group".equals(item.kind))for(Item member:saved.values())if(item.id.equals(member.parent)){
                member.parent="";member.col=-1;member.row=-1;
            }
            save();
        });
        actions.show();
    }
}
