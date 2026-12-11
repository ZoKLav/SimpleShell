package com.zoeykl.simpleshell;

import android.os.*;
import android.view.*;
import java.io.*;
import java.lang.reflect.*;

/** One root app_process per display. Accepts only input records from its parent's pipe. */
public final class PanelInput {
    public static void main(String[] args) throws Exception {
        int display=Integer.parseInt(args[0]);
        if(display<=0 || android.os.Process.myUid()!=0)return;
        Looper.prepareMainLooper();
        Class<?> manager;
        try{manager=Class.forName("android.hardware.input.InputManagerGlobal");}
        catch(ClassNotFoundException e){manager=Class.forName("android.hardware.input.InputManager");}
        Object input=manager.getMethod("getInstance").invoke(null);
        Method route=InputEvent.class.getMethod("setDisplayId",int.class);
        Method send=manager.getMethod("injectInputEvent",InputEvent.class,int.class);
        DataInputStream stream=new DataInputStream(new BufferedInputStream(System.in));
        System.out.println("READY");
        System.out.flush();
        long down=0;
        for(;;){
            int type=stream.read();
            if(type==-1)return;
            int action=stream.readInt(),a=stream.readInt(),b=stream.readInt();
            long time=SystemClock.uptimeMillis();
            InputEvent event;
            if(type==0){
                if(action==0)down=time;
                MotionEvent motion=MotionEvent.obtain(down,time,action,a,b,0);
                motion.setSource(InputDevice.SOURCE_TOUCHSCREEN);event=motion;
            }else if(type==2){
                MotionEvent.PointerProperties props=new MotionEvent.PointerProperties();
                props.id=0;props.toolType=MotionEvent.TOOL_TYPE_MOUSE;
                MotionEvent.PointerCoords coords=new MotionEvent.PointerCoords();
                coords.x=a;coords.y=b;coords.setAxisValue(MotionEvent.AXIS_VSCROLL,action/1000f);
                event=MotionEvent.obtain(time,time,MotionEvent.ACTION_SCROLL,1,new MotionEvent.PointerProperties[]{props},new MotionEvent.PointerCoords[]{coords},0,0,1,1,0,0,InputDevice.SOURCE_MOUSE,0);
            }else if(type==1){
                event=new KeyEvent(time,time,action,a,0,b,KeyCharacterMap.VIRTUAL_KEYBOARD,0,0,InputDevice.SOURCE_KEYBOARD);
            }else return;
            route.invoke(event,display);
            boolean ok=(Boolean)send.invoke(input,event,0);
            if(event instanceof MotionEvent)((MotionEvent)event).recycle();
            if(!ok)throw new IOException("Display rejected input");
        }
    }
}
