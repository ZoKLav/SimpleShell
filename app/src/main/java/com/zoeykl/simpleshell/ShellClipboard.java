package com.zoeykl.simpleshell;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class ShellClipboard {
    static final class Files {
        final ArrayList<Explorer.Entry> items;
        final boolean move;
        Files(List<Explorer.Entry> entries,boolean move){
            items=new ArrayList<>(entries);
            this.move=move;
        }
    }

    private final Home home;
    private final ArrayList<String> snippets=new ArrayList<>();
    Files files=new Files(Collections.emptyList(),false);

    ShellClipboard(Home home){this.home=home;}

    void stage(List<Explorer.Entry> entries,boolean move){files=new Files(entries,move);}
    void completed(Files batch,Explorer.Entry entry){
        if(files==batch&&batch.move)batch.items.remove(entry);
    }

    void copyText(String text){
        if(text==null||text.isEmpty())return;
        home.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("SimpleShell",text));
        remember(text);
    }

    private void remember(String text){
        String sample=text.substring(0,Math.min(text.length(),16384));
        snippets.remove(sample);
        snippets.add(0,sample);
        if(snippets.size()>12)snippets.remove(snippets.size()-1);
    }

    void show(Desk desk){
        LinearLayout body=desk.row(true);
        body.addView(desk.label("Files and folders",16));
        if(files.items.isEmpty())body.addView(desk.label("The file clipboard is empty.",14));
        else{
            body.addView(desk.label(files.items.size()+(files.move?" item(s) ready to move":" item(s) ready to copy"),14));
            for(Explorer.Entry entry:files.items)
                body.addView(desk.label(entry.name,14));
            body.addView(desk.menuOption("Paste as desktop shortcuts",()->{
                desk.hideSheet();desk.desktop.paste();
            }));
            body.addView(desk.menuOption("Copy paths as text",()->{
                ArrayList<String> paths=new ArrayList<>();
                for(Explorer.Entry entry:files.items)paths.add(entry.file==null?entry.uri.toString():entry.file.getPath());
                copyText(String.join("\n",paths));desk.toast("Paths copied.");
            }));
            body.addView(desk.menuOption("Clear file clipboard",()->{
                stage(Collections.emptyList(),false);show(desk);
            }));
        }
        body.addView(desk.label("Text snippets",16));
        body.addView(desk.menuOption("Keep current Android text",()->{
            ClipboardManager android=home.getSystemService(ClipboardManager.class);
            ClipData clip=android.getPrimaryClip();
            if(clip==null||clip.getItemCount()==0||clip.getItemAt(0).getText()==null){
                desk.toast("Android clipboard has no text.");return;
            }
            remember(clip.getItemAt(0).getText().toString());show(desk);
        }));
        for(String text:new ArrayList<>(snippets)){
            String label=text.replace('\n',' ').replace('\r',' ');
            TextView row=desk.menuOption(label,android.R.drawable.ic_menu_edit,()->{copyText(text);desk.toast("Text copied.");});
            body.addView(row);
        }
        if(!snippets.isEmpty())body.addView(desk.menuOption("Clear saved text snippets",()->{snippets.clear();show(desk);}));
        desk.sheet("Clipboard",body,"Close",null);
    }
}
