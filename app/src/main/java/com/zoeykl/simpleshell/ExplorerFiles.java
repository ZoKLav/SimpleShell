package com.zoeykl.simpleshell;

import android.content.ClipData;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

final class ExplorerFiles {
    final Explorer owner;

    ExplorerFiles(Explorer owner) { this.owner=owner; }

    List<Explorer.Entry> children(Explorer.Entry folder)throws IOException {
        List<Explorer.Entry> result=new ArrayList<>();
        if(folder.file!=null){
            File[] files=folder.file.listFiles();
            if(files==null)throw new IOException("This folder is unavailable or access was denied.");
            for(File item:files)result.add(new Explorer.Entry(item));
        }else{
            Uri uri=DocumentsContract.buildChildDocumentsUriUsingTree(folder.uri,DocumentsContract.getDocumentId(folder.uri));
            String[] fields={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,
                    Document.COLUMN_SIZE,Document.COLUMN_LAST_MODIFIED};
            try(Cursor rows=owner.h.getContentResolver().query(uri,fields,null,null,null)){
                if(rows==null)throw new IOException("The document provider is unavailable.");
                while(rows.moveToNext())result.add(new Explorer.Entry(
                        DocumentsContract.buildDocumentUriUsingTree(folder.uri,rows.getString(0)),
                        rows.getString(1),rows.getString(2),rows.getLong(3),rows.getLong(4)));
            }
        }
        return result;
    }

    void copy(Explorer.Entry source, Explorer.Entry destination, boolean cut)throws IOException {
        if(source.file!=null&&Files.isSymbolicLink(source.file.toPath()))
            throw new IOException("Symbolic links cannot be copied.");
        if(source.file!=null&&destination.file!=null){
            File target=new File(destination.file,owner.filename(source.name));
            String sourcePath=source.file.getCanonicalPath(), targetPath=target.getCanonicalPath();
            if(targetPath.equals(sourcePath)||targetPath.startsWith(sourcePath+File.separator))
                throw new IOException("Choose a destination outside "+source.name+".");
            if(cut&&!target.exists()){
                try{
                    Files.move(source.file.toPath(),target.toPath());
                    return;
                }catch(IOException ignored){
                    if(!source.file.exists()||target.exists())throw new IOException("Move failed for "+source.name+".");
                }
            }
        }
        if(source.folder && source.uri!=null && destination.uri!=null
                && source.uri.getAuthority().equals(destination.uri.getAuthority())){
            ensureSeparateDirectories(source,destination);
        }
        copyTree(source,destination,0);
        if(cut)delete(source,0);
    }

    private void ensureSeparateDirectories(Explorer.Entry source,Explorer.Entry destination)throws IOException {
        String sourceId=DocumentsContract.getDocumentId(source.uri);
        String destinationId=DocumentsContract.getDocumentId(destination.uri);
        if(sourceId.equals(destinationId))throw new IOException("Choose a destination outside "+source.name+".");
        // Traverse before creating anything so an opaque provider ID cannot cause recursive self-copy.
        ArrayList<Explorer.Entry> pending=new ArrayList<>();
        java.util.HashSet<String> seen=new java.util.HashSet<>();
        pending.add(source);
        while(!pending.isEmpty()){
            Explorer.Entry folder=pending.remove(pending.size()-1);
            String id=DocumentsContract.getDocumentId(folder.uri);
            if(!seen.add(id))continue;
            if(seen.size()>10000)throw new IOException("Could not verify the destination for this large folder.");
            for(Explorer.Entry child:children(folder)){
                if(!child.folder)continue;
                if(destinationId.equals(DocumentsContract.getDocumentId(child.uri)))
                    throw new IOException("Choose a destination outside "+source.name+".");
                pending.add(child);
            }
        }
    }

    private void copyTree(Explorer.Entry source,Explorer.Entry destination,int level)throws IOException {
        if(level>64)throw new IOException("Folder nesting limit reached.");
        if(source.file!=null&&Files.isSymbolicLink(source.file.toPath()))
            throw new IOException("Symbolic links cannot be copied.");
        String name=owner.filename(source.name);
        Explorer.Entry target;
        if(destination.file!=null){
            File file=new File(destination.file,name);
            if(!(source.folder?file.mkdir():file.createNewFile()))throw new IOException(name+" already exists or cannot be created.");
            target=new Explorer.Entry(file);
        }else{
            Uri uri=DocumentsContract.createDocument(owner.h.getContentResolver(),destination.uri,
                    source.folder?Document.MIME_TYPE_DIR:source.mime,name);
            if(uri==null)throw new IOException("The provider refused to create "+name+".");
            target=new Explorer.Entry(uri,name,source.mime,0,0);
        }
        boolean complete=false;
        try{
            if(source.folder){
                for(Explorer.Entry child:children(source))copyTree(child,target,level+1);
            }else{
                try(InputStream in=owner.stream(source);OutputStream out=output(target)){
                    byte[] bytes=new byte[65536];
                    for(int count;(count=in.read(bytes))>=0;)out.write(bytes,0,count);
                }
            }
            complete=true;
        }finally{
            if(!complete)try{delete(target,0);}catch(Exception ignored){}
        }
    }

    private OutputStream output(Explorer.Entry entry)throws IOException {
        OutputStream out=entry.file!=null?new FileOutputStream(entry.file):
                owner.h.getContentResolver().openOutputStream(entry.uri,"w");
        if(out==null)throw new IOException("The destination is unavailable.");
        return out;
    }

    void delete(Explorer.Entry item,int level)throws IOException {
        if(level>64)throw new IOException("Folder nesting limit reached.");
        if(item.file!=null){
            if(item.folder&&!Files.isSymbolicLink(item.file.toPath()))
                for(Explorer.Entry child:children(item))delete(child,level+1);
            Files.delete(item.file.toPath());
        }else if(!DocumentsContract.deleteDocument(owner.h.getContentResolver(),item.uri)){
            throw new IOException("The provider refused to delete "+item.name+".");
        }
    }

    void share(List<Explorer.Entry> items){
        ArrayList<Uri> uris=new ArrayList<>();
        String mime=items.size()==1?items.get(0).mime:"*/*";
        for(Explorer.Entry entry:items){
            if(entry.folder){owner.d.toast("Select files to share.");return;}
            uris.add(entry.uri!=null?entry.uri:ShareFile.uri(owner.h,entry.file));
        }
        Intent send=new Intent(uris.size()==1?Intent.ACTION_SEND:Intent.ACTION_SEND_MULTIPLE).setType(mime);
        if(uris.size()==1)send.putExtra(Intent.EXTRA_STREAM,uris.get(0));
        else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris);
        ClipData data=ClipData.newRawUri("SimpleFiles",uris.get(0));
        for(int i=1;i<uris.size();i++)data.addItem(new ClipData.Item(uris.get(i)));
        send.setClipData(data);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        owner.d.open(Intent.createChooser(send,"Share files"));
    }
}
