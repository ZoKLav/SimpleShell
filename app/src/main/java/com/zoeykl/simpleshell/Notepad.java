package com.zoeykl.simpleshell;

import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.*;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

final class Notepad extends LinearLayout {
    private static final int LIMIT=512*1024;
    final Desk desk;
    final EditText editor;
    final TextView status;
    File target;
    boolean modified,working;

    static void open(Desk desk){
        Notepad note=new Notepad(desk);
        desk.pane("Notepad",note,653,455,-1);
    }

    private Notepad(Desk desk){
        super(desk.c);this.desk=desk;setOrientation(VERTICAL);
        LinearLayout tools=desk.row(false);
        tools.setBackground(new Glass(Glass.BAR,desk.dp(4)));
        tools.addView(desk.button("New",()->replace("Start a new note?",()->setText("",null))));
        tools.addView(desk.button("Open…",()->replace("Open a different note?",this::chooseOpen)));
        tools.addView(desk.button("Save",()->{if(target==null)saveAs();else save(target,true);}));
        tools.addView(desk.button("Save as…",this::saveAs));
        addView(tools,-1,desk.dp(42));
        editor=new EditText(desk.c);
        editor.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setGravity(Gravity.TOP|Gravity.START);
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setTextColor(desk.ink);
        editor.setTextSize(15);
        editor.setBackgroundColor(0xff211d21);
        editor.setPadding(desk.dp(12),desk.dp(9),desk.dp(12),desk.dp(9));
        editor.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(LIMIT)});
        addView(editor,desk.fill());
        status=desk.label("",13);
        addView(status,-1,desk.dp(32));
        editor.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){modified=true;update();}
            public void afterTextChanged(Editable value){}
        });
        update();
    }

    private File workspace(){
        File folder=new File(desk.h.getFilesDir(),"SimpleFiles");
        folder.mkdirs();
        return folder;
    }

    private void replace(String title,Runnable action){
        if(working)return;
        if(modified)desk.ask(title,"Unsaved changes in this note will be lost.","Discard changes",action);
        else action.run();
    }

    boolean closeAllowed(Runnable close){
        if(working){desk.toast("Notepad is still working.");return false;}
        if(!modified)return true;
        desk.ask("Close this note?","Unsaved changes will be lost.","Discard changes",()->{modified=false;close.run();});
        return false;
    }

    private void chooseOpen(){
        LinearLayout candidates=desk.row(true);
        File[] files=workspace().listFiles(file->file.isFile() && file.length()<=LIMIT && file.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".txt"));
        if(files!=null)for(File file:files)candidates.addView(desk.menuOption(file.getName(),android.R.drawable.ic_menu_edit,()->{
            desk.hideSheet();open(file);
        }));
        if(candidates.getChildCount()==0)candidates.addView(desk.label("Workspace has no text notes.",14));
        desk.sheet("Open a Workspace note",candidates,"Close",null);
    }

    private void open(File file){
        if(working)return;
        working=true;
        editor.setEnabled(false);
        desk.h.worker.execute(()->{
            try{
                if(file.length()>LIMIT||!file.getCanonicalFile().getParentFile().equals(workspace().getCanonicalFile()))
                    throw new IOException("This note cannot be opened.");
                String text=new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8);
                desk.h.runOnUiThread(()->{
                    working=false;editor.setEnabled(true);
                    if(isAttachedToWindow())setText(text,file);
                });
            }catch(Exception e){report("Open failed",e);}
        });
    }

    private void setText(String text,File file){
        editor.setText(text);target=file;modified=false;update();
    }

    private void saveAs(){
        if(working)return;
        desk.edit("Save in Workspace",target==null?"Untitled.txt":target.getName(),name->{
            String value=name.trim();
            if(value.isEmpty()||value.equals(".")||value.equals("..")||value.contains("/")||value.contains("\\")||value.indexOf(0)>=0){
                desk.info("Save failed","Enter a single file name.");return;
            }
            if(!value.toLowerCase(java.util.Locale.ROOT).endsWith(".txt"))value+=".txt";
            File file=new File(workspace(),value);
            if(file.exists())desk.ask("Replace "+value+"?","The existing file will be overwritten.","Replace",()->save(file,true));
            else save(file,false);
        });
    }

    private void save(File file,boolean replace){
        if(working)return;
        String text=editor.getText().toString();
        byte[] bytes=text.getBytes(StandardCharsets.UTF_8);
        if(bytes.length>LIMIT){desk.info("Save failed","This note exceeds the 512 KiB text limit.");return;}
        working=true;
        desk.h.worker.execute(()->{
            File temporary=null;
            try{
                if(!file.getCanonicalFile().getParentFile().equals(workspace().getCanonicalFile()))
                    throw new IOException("File must stay within Workspace.");
                temporary=File.createTempFile(".note-",".tmp",workspace());
                Files.write(temporary.toPath(),bytes);
                if(replace)Files.move(temporary.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING);
                else Files.move(temporary.toPath(),file.toPath());
                desk.h.runOnUiThread(()->{
                    working=false;target=file;
                    modified=!text.contentEquals(editor.getText());
                    update();desk.toast("Saved "+file.getName()+" in Workspace.");
                });
            }catch(Exception e){report("Save failed",e);}
            finally{if(temporary!=null)temporary.delete();}
        });
    }

    private void report(String title,Exception error){
        desk.h.runOnUiThread(()->{
            working=false;editor.setEnabled(true);
            if(isAttachedToWindow())desk.info(title,error.getMessage());
        });
    }

    private void update(){
        status.setText((target==null?"Untitled":target.getName())+(modified?"  •  Unsaved":"")+"   ·   "+editor.length()+" characters");
    }
}
