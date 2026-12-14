package com.zoeykl.simpleshell;

import android.content.*;
import android.graphics.*;
import android.hardware.display.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.regex.*;

/** A texture and a private, content-only display live as long as the owning pane. */
final class AppPanel extends FrameLayout implements TextureView.SurfaceTextureListener {
    final Desk desk;
    final ComponentName component;
    final Program target;
    final TextureView screen;
    final TextView message;
    final LinearLayout overlay;
    private static final Pattern LAUNCHED_ACTIVITY=Pattern.compile("(?m)^Activity: (\\S+)");
    private static final ComponentName MOTO_LOCKER=ComponentName.unflattenFromString(
            "com.motorola.motosecurecore/.applocker.activity.AppBlockerActivity");
    private static final long FOLLOW_UP_WINDOW_MS=5000;
    volatile int displayId=-1;
    volatile boolean fallback, started;
    volatile long downTime, launchTime;
    int downX,downY;
    String launchResult="";
    String taskPlacement="";
    boolean checkingTimeout;
    long lastInteraction;
    boolean checkingFollowUp, externalizing;
    String pendingPlacement;
    final java.util.Set<String> hostedTasks=new java.util.LinkedHashSet<>();
    final Runnable initialPlacement=()->inspectPlacement("after launch");
    final Runnable followUp=()->checkFollowUp();
    final Runnable timeout=()->finishWaiting();

    final ExecutorService pipe=Executors.newSingleThreadExecutor();
    volatile Process bridge,launch;
    volatile DataOutputStream events;
    VirtualDisplay display;
    Surface surface;
    int width,height,dpi,automaticDpi;
    volatile boolean released,ready;
    boolean frame;
    final Runnable resize=()->resizeDisplay();
    AppPanel(Desk d,Program target){
        super(d.c);desk=d;this.target=target;component=target.component;
        screen=new TextureView(d.c);
        screen.setSurfaceTextureListener(this);
        addView(screen,new LayoutParams(-1,-1));
        overlay=d.row(true);
        overlay.setGravity(Gravity.CENTER);
        overlay.setBackground(new Glass(Glass.WELL,d.dp(6)));
        overlay.setPadding(d.dp(12),d.dp(5),d.dp(12),d.dp(5));
        message=d.label("Creating an in-desktop display for "+component.getPackageName()+"…",15);
        message.setGravity(Gravity.CENTER);
        message.setTextColor(Color.WHITE);
        message.setTextIsSelectable(true);
        ScrollView details=d.scroll(message);
        overlay.addView(details,new LinearLayout.LayoutParams(-1,0,1));
        // Keep the virtual display dimensions stable when the status strip disappears.
        addView(overlay,new LayoutParams(-1,d.dp(76),Gravity.BOTTOM));
        screen.setFocusableInTouchMode(true);
        screen.setOnTouchListener((v,e)->{
            screen.requestFocus();
            if(started)lastInteraction=android.os.SystemClock.uptimeMillis();
            int action=e.getActionMasked();
            if(action<=3 && e.getPointerCount()==1){
                int x=Math.max(0,Math.min(width-1,(int)(e.getX()*width/Math.max(1,v.getWidth()))));
                int y=Math.max(0,Math.min(height-1,(int)(e.getY()*height/Math.max(1,v.getHeight()))));
                if(fallback){
                    if(action==0){downX=x;downY=y;downTime=android.os.SystemClock.uptimeMillis();}
                    if(action==1){
                        long duration=android.os.SystemClock.uptimeMillis()-downTime;
                        if(Math.abs(x-downX)+Math.abs(y-downY)<11 && duration<450)input("tap "+x+" "+y);
                        else input("swipe "+downX+" "+downY+" "+x+" "+y+" "+Math.max(75,Math.min(1300,duration)));
                    }
                }else record(0,action,x,y);
            }
            return true;
        });
        screen.setOnGenericMotionListener((v,e)->{
            if(e.getActionMasked()!=MotionEvent.ACTION_SCROLL)return false;
            float delta=e.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if(delta==0)return false;
            int x=Math.max(0,Math.min(width-1,(int)(e.getX()*width/Math.max(1,v.getWidth()))));
            int y=Math.max(0,Math.min(height-1,(int)(e.getY()*height/Math.max(1,v.getHeight()))));
            record(2,Math.round(1000*delta),x,y);return true;
        });
        screen.setOnKeyListener((v,code,e)->{
            if(!ready || code==KeyEvent.KEYCODE_HOME || code==KeyEvent.KEYCODE_POWER || e.isMetaPressed())return false;
            if(e.getAction()>1)return false;
            lastInteraction=android.os.SystemClock.uptimeMillis();
            record(1,e.getAction(),code,e.getMetaState());return true;
        });
    }
    void type(){
        if(!ready){desk.h.say("The app is still connecting.");return;}
        EditText text=new EditText(desk.h);
        text.setSingleLine();text.setHint("Type into the focused app field");
        text.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        desk.sheet("Send keystrokes",text,"Send",()->{
            KeyEvent[] keys=KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(text.getText().toString().toCharArray());
            if(keys==null){desk.toast("Some characters have no Android key equivalent.");return;}
            for(KeyEvent k:keys)record(1,k.getAction(),k.getKeyCode(),k.getMetaState());
        });
        text.requestFocus();
    }
    void press(int code){record(1,0,code,0);record(1,1,code,0);}
    void back(){record(1,0,KeyEvent.KEYCODE_BACK,0);record(1,1,KeyEvent.KEYCODE_BACK,0);}
    void record(int type,int action,int x,int y){
        if(!ready||released||!started)return;
        if(fallback){
            if(type==1&&action==0)input("keyevent "+x);
            return;
        }
        pipe.execute(()->{
            if(released || !ready)return;
            try{
                events.writeByte(type);events.writeInt(action);events.writeInt(x);events.writeInt(y);events.flush();
            }catch(IOException e){useFallback("Input connection closed. "+e.getMessage());}
        });
    }
    void input(String order){
        if(released || !started || displayId<1)return;
        final int id=displayId;
        pipe.execute(()->{
            if(released)return;
            try{
                Process p=new ProcessBuilder("su","-c","input -d "+id+" "+order).redirectErrorStream(true).start();
                try{if(!p.waitFor(6,TimeUnit.SECONDS)||p.exitValue()!=0)post(()->desk.toast("Android declined input on this display."));}
                finally{p.destroy();}
            }catch(Exception e){post(()->desk.toast("Root input unavailable."));}
        });
    }
    void useFallback(String reason){
        if(released||fallback)return;
        fallback=true;ready=true;
        post(()->{
            desk.h.log("Input",reason);
            desk.h.lastLaunch+="\nInput helper: "+reason+"\nTrying Android input on display "+displayId+".";
            if(frame&&started){overlay.setVisibility(GONE);desk.toast("Using basic Android input for this window.");}
        });
    }
    void finishWaiting(){
        if(released||checkingTimeout||(started&&frame))return;
        checkingTimeout=true;
        int requested=displayId;
        int user=android.os.Process.myUid()/100000;
        message.setText("Checking where Android placed the app…");
        new Thread(()->{
            String placement=TaskPlacement.inspect(component,user,requested);
            String crash=launchTime==0?"":TaskPlacement.recentCrash(component,user,launchTime);
            post(()->{
                if(released||(started&&frame))return;
                taskPlacement=placement+(crash.isEmpty()?"":"\n"+crash);
                String explanation=started?"Activity Manager returned successfully. Display "+requested+" produced no frames."
                        :"The Activity Manager start request did not finish in time.";
                failure("Embedded window unavailable",explanation);
            });
        },"SimpleShell-placement-"+requested).start();
    }
    void failure(String where,String reason){
        post(()->{
            if(released)return;
            String detail=component.getPackageName()+"\n\n"+where+"\n"+reason
                    +(taskPlacement.isEmpty()?"":"\n\n"+taskPlacement)
                    +(launchResult.isEmpty()?"":"\n\nActivity Manager output\n"+launchResult);
            // Expand the diagnostics after stopping the display.
            release();
            screen.setVisibility(GONE);
            overlay.setLayoutParams(new LayoutParams(-1,-1));
            desk.h.lastLaunch=detail;
            desk.h.log("Host",detail);
            message.setText(detail+"\n\nUse ↗ in the title bar to open externally.");overlay.setVisibility(VISIBLE);
        });
    }
    void state(String title){
        post(()->{if(!released){desk.h.log("Host",component.getPackageName()+" • "+title);message.setText(title+"…");desk.h.lastLaunch=component.getPackageName()+"\n"+title;}});
    }
    void dimensions(){
        float ratio=Math.min(desk.h.p.getInt("hostScale",160)/100f,2048f/Math.max(1,Math.max(screen.getWidth(),screen.getHeight())));
        width=Math.max(160,Math.round(screen.getWidth()*ratio));
        height=Math.max(120,Math.round(screen.getHeight()*ratio));

    }
    private int density(){
        int override=desk.h.p.getInt("hostDpi",0);
        return override>0?override:automaticDpi;
    }
    public void onSurfaceTextureAvailable(SurfaceTexture texture,int w,int h){
        if(released||display!=null)return;
        try{
            dimensions();
            automaticDpi=Math.max(120,Math.min(420,Math.round(width*160f/Math.max(420,desk.units(screen.getWidth())))));
            dpi=density();
            texture.setDefaultBufferSize(width,height);
            surface=new Surface(texture);
            // Private displays discard their content when released.
            int flags=DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY;
            display=desk.h.manager.createVirtualDisplay("SimpleShell • "+component.getPackageName(),width,height,dpi,surface,flags);
            if(display==null||display.getDisplay().getDisplayId()<=0)throw new IllegalStateException("No private display available");
            int id=display.getDisplay().getDisplayId();displayId=id;
            postDelayed(timeout,36000);
            new Thread(()->connect(id),"Panel-"+id).start();
        }catch(Exception e){failure("Display creation failed",e.toString());}
    }
    void connect(int id){
        try{
            String name=component.flattenToString();
            if(!name.matches("[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+"))throw new IOException("Invalid component");
            int user=android.os.Process.myUid()/100000;
            state("Requesting app launch on display "+id);
            launchTime=System.currentTimeMillis();
            launch=new ProcessBuilder("su","-c","id -u; exec am start -W --user "+user+" --display "+id+" --windowingMode 1 -f "+target.launchIntent().getFlags()+target.shellOptions()).redirectErrorStream(true).start();
            if(released){launch.destroy();return;}
            BufferedReader reader=new BufferedReader(new InputStreamReader(launch.getInputStream()));
            String line;StringBuilder answer=new StringBuilder();
            while((line=reader.readLine())!=null)if(answer.length()<1700)answer.append(line).append('\n');
            String output=answer.toString().trim();
            if(launch.waitFor()!=0||output.contains("Error")||output.contains("Exception")||output.contains("Status: timeout"))
                throw new IOException(output.isEmpty()?"su or Activity Manager exited without details.":output);
            post(()->finishLaunch(id,output));
        }catch(Exception e){String reason=e.getMessage();
            if(reason!=null&&reason.contains("Cannot run program \"su\""))
                reason="SimpleShell could not start su. "+reason;
            failure("Activity Manager launch failed",reason==null?e.toString():reason);return;}
    }
    private void finishLaunch(int id,String output){
        if(released)return;
        launchResult=output;
        desk.h.lastLaunch=component.flattenToString()+"\nDisplay "+id+"\n"+output;
        desk.h.log("Host",desk.h.lastLaunch);
        Matcher activity=LAUNCHED_ACTIVITY.matcher(output);
        if(activity.find()){
            ComponentName actual=ComponentName.unflattenFromString(activity.group(1));
            if(MOTO_LOCKER.equals(actual)){
                failure("Moto Secure App Locker intercepted the launch",
                        "Open externally to unlock "+target.title+" through Android.");
                return;
            }
        }
        started=true;
        new Thread(()->inputBridge(id),"SimpleShell-input-"+id).start();
        postDelayed(initialPlacement,1400);
        if(frame)showDisplay();
        else message.setText("Waiting for a frame on display "+id+"…");
    }

    void openExternally(Runnable closeWindow){
        if(externalizing||!desk.openExternally(target))return;
        if(released){
            closeWindow.run();
            return;
        }
        externalizing=true;
        int user=android.os.Process.myUid()/100000;
        int requested=displayId;
        postDelayed(()->{
            if(released)return;
            new Thread(()->{
                TaskPlacement.Snapshot result=TaskPlacement.snapshot(component,user,requested);
                post(()->{
                    if(released)return;
                    externalizing=false;
                    if(result.visibleOnMain){
                        closeWindow.run();
                    }else{
                        desk.h.log("Host","External placement unconfirmed for "+component.getPackageName()
                                +" • "+result.describe(hostedTasks));
                    }
                });
            },"SimpleShell-external-"+requested).start();
        },650);
    }

    private void showDisplay(){
        if(released||!started)return;
        removeCallbacks(timeout);
        overlay.setVisibility(GONE);
        screen.requestFocus();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus){
        super.onWindowFocusChanged(hasFocus);
        if(!hasFocus&&started&&lastInteraction!=0
                && android.os.SystemClock.uptimeMillis()-lastInteraction<FOLLOW_UP_WINDOW_MS){
            lastInteraction=0;
            removeCallbacks(followUp);
            postDelayed(followUp,650);
        }
    }

    private void checkFollowUp(){
        inspectPlacement("after Android took focus");
    }

    private void inspectPlacement(String phase){
        if(released)return;
        if(checkingFollowUp){pendingPlacement=phase;return;}
        checkingFollowUp=true;
        int requested=displayId;
        int user=android.os.Process.myUid()/100000;
        new Thread(()->{
            TaskPlacement.Snapshot placement=TaskPlacement.snapshot(component,user,requested);
            post(()->{
                checkingFollowUp=false;
                if(released)return;
                hostedTasks.addAll(placement.hosted.keySet());
                desk.h.log("Host",component.getPackageName()+" "+phase+" • "+placement.describe(hostedTasks));
                if(pendingPlacement!=null){
                    String pending=pendingPlacement;
                    pendingPlacement=null;
                    inspectPlacement(pending);
                }
            });
        },"SimpleShell-follow-up-"+requested).start();
    }
    void inputBridge(int id){
        if(released)return;
        try{
            String apk=desk.h.getApplicationInfo().sourceDir;
            if(!apk.matches("[a-zA-Z0-9/._~+=-]+"))throw new IOException("Unexpected APK path");
            bridge=new ProcessBuilder("su","-c","CLASSPATH='"+apk+"' /system/bin/app_process /system/bin com.zoeykl.simpleshell.PanelInput "+id).redirectErrorStream(true).start();
            if(released){bridge.destroy();return;}
            postDelayed(()->{if(!ready&&!released)useFallback("Helper did not respond in time.");},8000);
            BufferedReader in=new BufferedReader(new InputStreamReader(bridge.getInputStream()));
            String line;StringBuilder log=new StringBuilder();
            while((line=in.readLine())!=null&&!line.equals("READY"))if(log.length()<650)log.append(line).append('\n');
            if(line==null)throw new IOException(log.toString());
            if(released||fallback){bridge.destroy();return;}
            events=new DataOutputStream(new BufferedOutputStream(bridge.getOutputStream()));
            ready=true;
            while((line=in.readLine())!=null)if(log.length()<650)log.append(line).append('\n');
            if(!released)useFallback(log.length()==0?"Helper closed.":log.toString());
        }catch(Exception e){useFallback(e.toString());}
    }
    public void onSurfaceTextureUpdated(SurfaceTexture t){
        if(frame||released)return;
        frame=true;
        desk.h.log("Host","First frame on display "+displayId+" requested for "+component.getPackageName());
        showDisplay();
    }
    public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){
        removeCallbacks(resize);postDelayed(resize,220);
    }
    void resizeDisplay(){
        if(released||display==null||!screen.isAvailable()||screen.getWidth()<2||screen.getHeight()<2)return;
        try{
            int previousWidth=width,previousHeight=height,previousDpi=dpi;
            dimensions();
            dpi=density();
            if(width==previousWidth&&height==previousHeight&&dpi==previousDpi)return;
            screen.getSurfaceTexture().setDefaultBufferSize(width,height);
            display.resize(width,height,dpi);
        }catch(Exception e){failure("Display resize failed",e.toString());}
    }
    public boolean onSurfaceTextureDestroyed(SurfaceTexture texture){release();return true;}
    protected void onDetachedFromWindow(){release();super.onDetachedFromWindow();}
    void release(){
        if(released)return;
        released=true;ready=false;removeCallbacks(timeout);removeCallbacks(resize);removeCallbacks(followUp);removeCallbacks(initialPlacement);pipe.shutdownNow();
        if(launch!=null)launch.destroy();
        if(bridge!=null){try{bridge.getOutputStream().close();}catch(IOException ignored){}bridge.destroy();}
        if(display!=null)display.release();
        if(surface!=null)surface.release();
    }
}
