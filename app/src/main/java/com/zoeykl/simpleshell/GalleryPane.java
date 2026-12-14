package com.zoeykl.simpleshell;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.widget.*;
import java.io.*;

final class GalleryPane extends LinearLayout {
    static final int PICK_IMAGE=41;
    private final Desk desk;
    private final PaintBoard board;
    private final TextView tool;
    private final Explorer.Entry source;
    private boolean working,canClose,saved;

    static void pick(Desk desk){
        try{
            desk.h.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                    .addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),PICK_IMAGE);
        }catch(Exception e){desk.info("SimpleEditor","Android did not provide an image picker. Open an image in SimpleFiles to edit it.");}
    }

    static void picked(Desk desk,Uri uri){
        String mime=desk.h.getContentResolver().getType(uri);
        String name="Photo";
        try(android.database.Cursor cursor=desk.h.getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(cursor!=null&&cursor.moveToFirst()&&cursor.getString(0)!=null)name=cursor.getString(0);
        }catch(RuntimeException ignored){}
        edit(desk,new Explorer.Entry(uri,name,mime,0,0));
    }

    static void edit(Desk desk,Explorer.Entry entry){
        desk.h.worker.execute(()->{
            try{
                Bitmap image=StillImages.read(desk.h.getContentResolver(),entry.file==null?entry.uri:Uri.fromFile(entry.file),2560);
                desk.h.runOnUiThread(()->{
                    if(desk.isAttachedToWindow())desk.pane("SimpleEditor — "+entry.name,new GalleryPane(desk,entry,image),802,548,-1);
                    else image.recycle();
                });
            }catch(Exception ex){desk.h.runOnUiThread(()->desk.info("SimpleEditor",ex.getMessage()));}
        });
    }

    private GalleryPane(Desk desk,Explorer.Entry source,Bitmap image){
        super(desk.c);this.desk=desk;this.source=source;setOrientation(VERTICAL);
        board=new PaintBoard(desk.c,image);
        board.setAccent(desk.h.p.getInt("shellAccent",Personalization.RED));
        board.setBrush(desk.dp(7));
        LinearLayout commands=desk.row(false);
        commands.setBackground(new Glass(Glass.BAR,desk.dp(4)));
        tool=ControlChrome.button(desk,"Pencil ⌄",this::tools);
        commands.addView(tool,desk.dp(104),-1);
        commands.addView(ControlChrome.button(desk,"Color",this::colors),desk.dp(61),-1);
        commands.addView(ControlChrome.button(desk,"Brush",this::brush),desk.dp(62),-1);
        commands.addView(ControlChrome.button(desk,"Apply crop",()->change(()->{if(board.isCropping())board.applyCrop();})),desk.dp(99),-1);
        commands.addView(ControlChrome.button(desk,"Rotate",()->change(board::rotate)),desk.dp(66),-1);
        commands.addView(ControlChrome.button(desk,"Undo",()->change(board::undo)),desk.dp(60),-1);
        HorizontalScrollView ribbon=new HorizontalScrollView(desk.c);
        ribbon.addView(commands,-2,-1);
        LinearLayout header=desk.row(false);
        header.addView(ribbon,desk.flex());
        header.addView(ControlChrome.button(desk,"Save copy…",this::save),desk.dp(106),-1);
        addView(header,-1,desk.dp(48));
        addView(board,desk.fill());
        board.onTap((kind,x,y)->{
            if(kind==PaintBoard.Tool.TEXT)desk.edit("Add text","",text->change(()->board.addText(x,y,text,desk.dp(18))));
            else if(kind==PaintBoard.Tool.DROPPER){board.setInk(board.colorAt(x,y));choose(PaintBoard.Tool.PENCIL);}
            else if(kind==PaintBoard.Tool.FILL)fill(x,y);
        });
        board.setOnTouchListener((view,event)->{
            if(working)return true;
            if(event.getActionMasked()==android.view.MotionEvent.ACTION_DOWN)saved=false;
            return false;
        });
    }

    private void change(Runnable action){
        if(working)return;
        action.run();saved=false;
    }

    private void choose(PaintBoard.Tool selection){
        board.setTool(selection);
        String name=selection.name().toLowerCase(java.util.Locale.ROOT);
        tool.setText(Character.toUpperCase(name.charAt(0))+name.substring(1)+" ⌄");
    }

    private void tools(){
        LinearLayout options=desk.row(true);
        for(PaintBoard.Tool selection:PaintBoard.Tool.values())
            options.addView(desk.menuOption(selection.name().toLowerCase(java.util.Locale.ROOT),android.R.drawable.ic_menu_edit,()->{desk.hideSheet();choose(selection);}));
        desk.sheet("Image tools",options,"Close",null);
    }

    private void colors(){
        LinearLayout options=desk.row(true);
        String[] names={"White","Black","Red","Gold","Green","Blue"};
        int[] values={Color.WHITE,Color.BLACK,0xfff05069,0xffffc052,0xff70d3a1,0xff69aef4};
        for(int i=0;i<names.length;i++){
            int color=values[i];
            TextView swatch=desk.menuOption(names[i],android.R.drawable.ic_menu_edit,()->{board.setInk(color);desk.hideSheet();});
            swatch.setBackground(new Glass(Glass.ROW,desk.dp(6),Appearance.blend(color,Color.BLACK,.58f)));
            options.addView(swatch);
        }
        options.addView(desk.menuOption("Custom color…",android.R.drawable.ic_menu_edit,()->{
            desk.hideSheet();desk.edit("Hex color","#FFFFFF",text->{
                if(text.matches("#[0-9A-Fa-f]{6}"))board.setInk(Color.parseColor(text));
                else desk.toast("Enter a color such as #FFFFFF.");
            });
        }));
        desk.sheet("Brush color",options,"Close",null);
    }

    private void brush(){
        LinearLayout options=desk.row(true);
        for(int width:new int[]{2,5,9,16,28,48})options.addView(desk.menuOption(width+" dp",android.R.drawable.ic_menu_sort_by_size,()->{
            board.setBrush(desk.dp(width));desk.hideSheet();
        }));
        desk.sheet("Brush size",options,"Close",null);
    }

    private void fill(int x,int y){
        if(working)return;
        Bitmap bitmap=board.export();
        working=true;
        int color=board.ink();
        desk.h.worker.execute(()->{
            boolean applied=BucketFill.apply(bitmap,x,y,color);
            desk.h.runOnUiThread(()->{
                working=false;
                if(applied&&isAttachedToWindow()){board.replace(bitmap);saved=false;}
                else bitmap.recycle();
            });
        });
    }

    private void save(){
        if(working)return;
        int dot=source.name.lastIndexOf('.');
        String stem=dot>0?source.name.substring(0,dot):source.name;
        desk.edit("Save PNG copy to Workspace",stem+" edited.png",name->{
            String value=name.trim();
            if(value.isEmpty()||value.contains("/")||value.contains("\\")||value.indexOf(0)>=0){desk.toast("Enter one file name.");return;}
            if(!value.toLowerCase(java.util.Locale.ROOT).endsWith(".png"))value+=".png";
            File workspace=new File(desk.h.getFilesDir(),"SimpleFiles");
            workspace.mkdirs();
            File file=new File(workspace,value);
            if(file.exists()){desk.info("Save image","A file with that name already exists.");return;}
            Bitmap pixels=board.export();
            working=true;
            desk.h.worker.execute(()->{
                boolean created=false,success=false;
                try{
                    created=file.createNewFile();
                    if(!created)throw new IOException("A file with that name already exists.");
                    try(OutputStream out=new FileOutputStream(file)){
                        if(!pixels.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("PNG encoding failed.");
                    }
                    success=true;
                    desk.h.runOnUiThread(()->{working=false;saved=true;desk.toast("Saved "+file.getName()+" in Workspace.");});
                }catch(Exception e){
                    desk.h.runOnUiThread(()->{working=false;desk.info("Save image",e.getMessage());});
                }finally{
                    pixels.recycle();if(created&&!success)file.delete();
                }
            });
        });
    }

    boolean closeAllowed(Runnable close){
        if(working){desk.toast("SimpleEditor is still working.");return false;}
        if(canClose||saved||!board.edited())return true;
        desk.ask("Close image editor?","Unsaved image changes will be lost.","Discard changes",()->{canClose=true;close.run();});
        return false;
    }
}
