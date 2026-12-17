package com.lottie.gallery;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.OpenableColumns;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Implements the AndroidApp.call(method, callbackId, JSON args) API used by index.html. */
public final class AndroidBridge {
    static final int REQ_PICK_FOLDER=4101, REQ_COPY_FOLDER=4102, REQ_PICK_SAVE=4103, REQ_WRITE_PICKER=4104;
    private final Activity activity;
    private final WebView webView;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private int pendingId=-1;
    private String pendingAction, pendingName, pendingContent;
    private JSONArray pendingUris;

    public AndroidBridge(Activity a, WebView w){ activity=a; webView=w; }

    @JavascriptInterface
    public void call(final String method, final int callbackId, String json){
        final JSONObject args;
        try{ args=new JSONObject(json==null?"{}":json); }
        catch(Exception e){ deliver(callbackId,false,JSONObject.quote("Invalid arguments")); return; }

        if("pickFolder".equals(method)){ pick(callbackId,"pickFolder",null,null,null,REQ_PICK_FOLDER); return; }
        if("pickSaveFolder".equals(method)){ pick(callbackId,"pickSaveFolder",null,null,null,REQ_PICK_SAVE); return; }
        if("copyToFolder".equals(method)){ pick(callbackId,"copyToFolder",args.optJSONArray("uris"),null,null,REQ_COPY_FOLDER); return; }
        if("writeToFolderPicker".equals(method)){ pick(callbackId,"writeToFolderPicker",null,args.optString("name","edited.json"),args.optString("content",""),REQ_WRITE_PICKER); return; }

        io.execute(new Runnable(){ public void run(){ try{
            if("listTree".equals(method)){
                deliver(callbackId,true,JSONObject.quote(listTree(Uri.parse(args.getString("uri"))).toString()));
            }else if("readText".equals(method)){
                deliver(callbackId,true,JSONObject.quote(readText(Uri.parse(args.getString("uri")))));
            }else if("writeText".equals(method)){
                writeText(Uri.parse(args.getString("uri")),args.optString("content",""));
                deliver(callbackId,true,JSONObject.quote("ok"));
            }else if("deleteFiles".equals(method)){
                JSONArray arr=args.optJSONArray("uris"); int count=0;
                if(arr!=null) for(int i=0;i<arr.length();i++) try{
                    if(DocumentsContract.deleteDocument(activity.getContentResolver(),Uri.parse(arr.getString(i)))) count++;
                }catch(Exception ignored){}
                JSONObject o=new JSONObject(); o.put("count",count);
                deliver(callbackId,true,JSONObject.quote(o.toString()));
            }else if("writeToFolder".equals(method)){
                String n=writeNewFile(Uri.parse(args.getString("folderUri")),args.optString("name","edited.json"),args.optString("content",""));
                JSONObject o=new JSONObject(); o.put("name",n);
                deliver(callbackId,true,JSONObject.quote(o.toString()));
            }else if("shareFiles".equals(method)){
                JSONArray arr=args.optJSONArray("uris"); List<Uri> list=new ArrayList<>();
                if(arr!=null) for(int i=0;i<arr.length();i++) list.add(Uri.parse(arr.getString(i)));
                share(list); deliver(callbackId,true,"null");
            }else if("shareTextFile".equals(method)){
                List<Uri> list=new ArrayList<>(); list.add(cacheFile(args.optString("name","edited.json"),args.optString("content","")));
                share(list); deliver(callbackId,true,"null");
            }else deliver(callbackId,false,JSONObject.quote("Unsupported method: "+method));
        }catch(Exception e){ deliver(callbackId,false,JSONObject.quote(e.getMessage()==null?"Operation failed":e.getMessage())); } }});
    }

    private synchronized void pick(final int id,final String action,final JSONArray uris,final String name,final String content,final int request){
        pendingId=id; pendingAction=action; pendingUris=uris; pendingName=name; pendingContent=content;
        activity.runOnUiThread(new Runnable(){ public void run(){ try{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            activity.startActivityForResult(i,request);
        }catch(Exception e){ clearPending(); deliver(id,false,JSONObject.quote("Cannot open folder picker")); } }});
    }

    public void onActivityResult(int request,int result,Intent data){
        if(request!=REQ_PICK_FOLDER&&request!=REQ_COPY_FOLDER&&request!=REQ_PICK_SAVE&&request!=REQ_WRITE_PICKER)return;
        final int id; final String action,name,content; final JSONArray uris;
        synchronized(this){ id=pendingId; action=pendingAction; name=pendingName; content=pendingContent; uris=pendingUris; clearPending(); }
        if(id<0)return;
        if(result!=Activity.RESULT_OK||data==null||data.getData()==null){ deliver(id,false,JSONObject.quote("cancelled")); return; }
        final Uri tree=data.getData();
        try{
            int flags=data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            activity.getContentResolver().takePersistableUriPermission(tree,flags);
        }catch(Exception ignored){}
        io.execute(new Runnable(){ public void run(){ try{
            if("pickFolder".equals(action)) deliver(id,true,JSONObject.quote(listTree(tree).toString()));
            else if("pickSaveFolder".equals(action)){
                JSONObject o=new JSONObject(); o.put("uri",tree.toString()); o.put("name",treeName(tree));
                deliver(id,true,JSONObject.quote(o.toString()));
            }else if("copyToFolder".equals(action)){
                JSONObject o=new JSONObject(); o.put("count",copyToTree(uris,tree));
                deliver(id,true,JSONObject.quote(o.toString()));
            }else if("writeToFolderPicker".equals(action)){
                JSONObject o=new JSONObject(); o.put("name",writeNewFile(tree,name,content));
                deliver(id,true,JSONObject.quote(o.toString()));
            }
        }catch(Exception e){ deliver(id,false,JSONObject.quote(e.getMessage()==null?"Folder operation failed":e.getMessage())); } }});
    }

    private synchronized void clearPending(){ pendingId=-1; pendingAction=null; pendingUris=null; pendingName=null; pendingContent=null; }
    private void deliver(final int id,final boolean ok,final String payload){
        webView.post(new Runnable(){ public void run(){
            webView.evaluateJavascript("window.__nativeResult("+id+","+(ok?"true":"false")+","+payload+")",null);
        }});
    }

    private JSONObject listTree(Uri tree)throws Exception{
        JSONObject o=new JSONObject(); o.put("uri",tree.toString()); o.put("name",treeName(tree));
        JSONArray files=new JSONArray(); walk(tree,DocumentsContract.getTreeDocumentId(tree),"",files); o.put("files",files); return o;
    }
    private void walk(Uri tree,String parent,String prefix,JSONArray out)throws Exception{
        Cursor c=activity.getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent),null,null,null,null);
        if(c==null)return;
        try{
            int id=c.getColumnIndexOrThrow(Document.COLUMN_DOCUMENT_ID),nm=c.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME);
            int mt=c.getColumnIndexOrThrow(Document.COLUMN_MIME_TYPE),sz=c.getColumnIndex(Document.COLUMN_SIZE),md=c.getColumnIndex(Document.COLUMN_LAST_MODIFIED);
            while(c.moveToNext()){
                String doc=c.getString(id),name=c.getString(nm),mime=c.getString(mt); if(doc==null||name==null)continue;
                String rel=prefix.isEmpty()?name:prefix+"/"+name;
                if(Document.MIME_TYPE_DIR.equals(mime))walk(tree,doc,rel,out);
                else if(name.toLowerCase(Locale.US).endsWith(".json")){
                    JSONObject f=new JSONObject(); f.put("name",name); f.put("relPath",rel);
                    f.put("uri",DocumentsContract.buildDocumentUriUsingTree(tree,doc).toString());
                    f.put("size",sz>=0?c.getLong(sz):0); f.put("modified",md>=0?c.getLong(md):0); out.put(f);
                }
            }
        }finally{c.close();}
    }
    private String treeName(Uri tree){
        String id=DocumentsContract.getTreeDocumentId(tree); int slash=id.lastIndexOf('/');
        String name=slash>=0?id.substring(slash+1):id;
        try{return URLDecoder.decode(name,"UTF-8");}catch(Exception e){return name;}
    }
    private String readText(Uri uri)throws Exception{
        InputStream in=activity.getContentResolver().openInputStream(uri); if(in==null)throw new Exception("Cannot read file");
        try{ByteArrayOutputStream b=new ByteArrayOutputStream(); byte[] buf=new byte[16384]; int n;
            while((n=in.read(buf))!=-1)b.write(buf,0,n); return new String(b.toByteArray(),"UTF-8");
        }finally{in.close();}
    }
    private void writeText(Uri uri,String value)throws Exception{
        OutputStream out=activity.getContentResolver().openOutputStream(uri,"wt"); if(out==null)throw new Exception("Cannot write file");
        try{out.write(value.getBytes("UTF-8"));out.flush();}finally{out.close();}
    }
    private Set<String> childNames(Uri tree,String parent)throws Exception{
        Set<String> names=new HashSet<>(); Cursor c=activity.getContentResolver().query(
            DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent),new String[]{Document.COLUMN_DISPLAY_NAME},null,null,null);
        if(c==null)return names;
        try{int col=c.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME);while(c.moveToNext()){String n=c.getString(col);if(n!=null)names.add(n);}}
        finally{c.close();} return names;
    }
    private String uniqueName(Set<String> existing,String input){
        String name=(input==null||input.trim().isEmpty())?"edited.json":new File(input).getName();
        if(!existing.contains(name))return name;
        int dot=name.lastIndexOf('.');String base=dot>0?name.substring(0,dot):name,ext=dot>0?name.substring(dot):"";
        int i=1;while(existing.contains(base+" ("+i+")"+ext))i++;return base+" ("+i+")"+ext;
    }
    private String writeNewFile(Uri tree,String name,String content)throws Exception{
        String parentId=DocumentsContract.getTreeDocumentId(tree);
        Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,parentId);
        String finalName=uniqueName(childNames(tree,parentId),name);
        Uri dst=DocumentsContract.createDocument(activity.getContentResolver(),parent,"application/json",finalName);
        if(dst==null)throw new Exception("Cannot create file");writeText(dst,content==null?"":content);return finalName;
    }
    private int copyToTree(JSONArray sources,Uri tree)throws Exception{
        if(sources==null)return 0;String parentId=DocumentsContract.getTreeDocumentId(tree);
        Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,parentId);Set<String> names=childNames(tree,parentId);int count=0;
        for(int i=0;i<sources.length();i++){
            Uri src=Uri.parse(sources.getString(i));String name=displayName(src);if(name==null)name="file.json";
            String finalName=uniqueName(names,name);names.add(finalName);
            Uri dst=DocumentsContract.createDocument(activity.getContentResolver(),parent,"application/json",finalName);if(dst==null)continue;
            InputStream in=activity.getContentResolver().openInputStream(src);OutputStream out=activity.getContentResolver().openOutputStream(dst,"wt");
            if(in==null||out==null){if(in!=null)in.close();if(out!=null)out.close();continue;}
            try{byte[] b=new byte[16384];int n;while((n=in.read(b))!=-1)out.write(b,0,n);out.flush();count++;}
            finally{in.close();out.close();}
        }return count;
    }
    private String displayName(Uri uri){
        Cursor c=null;try{c=activity.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null);
            if(c!=null&&c.moveToFirst()){int i=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(i>=0)return c.getString(i);}
        }catch(Exception ignored){}finally{if(c!=null)c.close();}return null;
    }
    private Uri cacheFile(String name,String content)throws Exception{
        String safe=new File(name==null?"edited.json":name).getName().replaceAll("[^A-Za-z0-9._-]","_");if(safe.isEmpty())safe="edited.json";
        File dir=new File(activity.getCacheDir(),"shared");if(!dir.exists()&&!dir.mkdirs())throw new Exception("Cannot create share cache");
        File f=new File(dir,safe);FileOutputStream out=new FileOutputStream(f);
        try{out.write((content==null?"":content).getBytes("UTF-8"));out.flush();}finally{out.close();}
        return Uri.parse("content://"+activity.getPackageName()+".fileprovider/shared/"+Uri.encode(safe));
    }
    private void share(final List<Uri> uris){
        activity.runOnUiThread(new Runnable(){public void run(){
            if(uris==null||uris.isEmpty())return;
            Intent i=uris.size()==1?new Intent(Intent.ACTION_SEND):new Intent(Intent.ACTION_SEND_MULTIPLE);
            i.setType("application/json");
            if(uris.size()==1)i.putExtra(Intent.EXTRA_STREAM,uris.get(0));
            else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM,new ArrayList<Uri>(uris));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(Intent.createChooser(i,"مشاركة"));
        }});
    }
}
