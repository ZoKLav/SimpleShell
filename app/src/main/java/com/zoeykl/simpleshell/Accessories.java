package com.zoeykl.simpleshell;

import android.app.ActivityManager;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.view.Display;
import android.view.Gravity;
import android.widget.*;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Locale;

final class Accessories {
    static void run(Desk desk){
        desk.edit("Run","",raw->{
            String name=raw.trim();
            switch(name.toLowerCase(Locale.ROOT)){
                case "":return;
                case "explorer":case "simplefiles":desk.files();return;
                case "control":case "control panel":desk.settings();return;
                case "ncpa.cpl":NetworkSettings.connections(desk.control());return;
                case "desk.cpl":desk.control().showPage(0);return;
                case "sysdm.cpl":desk.control().catalog.open("System");return;
                case "mmsys.cpl":desk.control().catalog.open("Sound");return;
                case "calc":case "calculator":calculator(desk);return;
                case "simpleeditor":GalleryPane.pick(desk);return;
                case "notepad":Notepad.open(desk);return;
                case "taskmgr":case "task manager":TaskWindow.open(desk);return;
                case "browser":BrowserPane.open(desk);return;
                case "msinfo":case "system information":system(desk);return;
                default:
                    for(Program app:desk.h.apps){
                        if(app.title.equalsIgnoreCase(name)||app.packageName().equalsIgnoreCase(name)){
                            desk.launch(app);return;
                        }
                    }
                    desk.info("Run","No app named “"+name+"” is listed in Start.");
            }
        });
    }

    static void system(Desk desk){
        ActivityManager.MemoryInfo memory=new ActivityManager.MemoryInfo();
        desk.h.getSystemService(ActivityManager.class).getMemoryInfo(memory);
        StatFs data=new StatFs(Environment.getDataDirectory().getPath());
        StringBuilder displays=new StringBuilder();
        for(Display screen:desk.h.getSystemService(DisplayManager.class).getDisplays()){
            Display.Mode mode=screen.getMode();
            displays.append("\nDisplay ").append(screen.getDisplayId()).append("   ")
                    .append(mode.getPhysicalWidth()).append(" × ").append(mode.getPhysicalHeight()).append("   ")
                    .append(String.format(Locale.ROOT,"%.1f Hz",mode.getRefreshRate()));
        }
        String report=Build.MANUFACTURER+" "+Build.MODEL+"\nAndroid "+Build.VERSION.RELEASE
                +"   •   API "+Build.VERSION.SDK_INT+"\nBuild "+Build.VERSION.INCREMENTAL
                +"\n\nMemory "+gib(memory.totalMem)+" total  ·  "+gib(memory.availMem)+" available"
                +"\nInternal storage "+gib(data.getTotalBytes())+" total  ·  "+gib(data.getAvailableBytes())+" free"
                +"\nProcessor "+String.join(", ",Build.SUPPORTED_ABIS)+displays;
        TextView text=desk.label(report,16);text.setTextIsSelectable(true);
        LinearLayout page=desk.row(true);
        TextView refresh=ControlChrome.button(desk,"Refresh hardware",()->readHardware(desk,text,report));
        page.addView(refresh,-1,desk.dp(48));
        page.addView(desk.scroll(text),desk.fill());
        desk.pane("System Information",page,650,440,-1);
        readHardware(desk,text,report);
    }

    private static void readHardware(Desk desk,TextView text,String report){
        if(desk.h.worker.isShutdown())return;
        text.setText(report+"\n\nReading hardware…");
        desk.h.worker.execute(()->{
            String details;
            try{details=HardwareReport.read(desk.h);}
            catch(RuntimeException error){details="Some hardware details are unavailable.";}
            String result=details;
            desk.h.runOnUiThread(()->{if(text.isAttachedToWindow())text.setText(report+"\n\n"+result);});
        });
    }

    private static String gib(long bytes){return String.format(Locale.ROOT,"%.1f GiB",bytes/1073741824d);}

    static void calculator(Desk desk){
        Calculator calc=new Calculator(desk);
        desk.pane("Calculator",calc,352,368,-1);
    }

    private static final class Calculator extends LinearLayout {
        private final TextView total, history;
        private String value="0",operation="";
        private BigDecimal stored;
        private boolean replace;
        Calculator(Desk desk){
            super(desk.c);setOrientation(VERTICAL);
            history=desk.label("",13);history.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);addView(history,-1,desk.dp(29));
            total=desk.label("0",28);total.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
            total.setSingleLine();total.setEllipsize(android.text.TextUtils.TruncateAt.START);
            addView(total,-1,desk.dp(48));
            for(String[] keys:new String[][]{{"C","⌫","±","÷"},{"7","8","9","×"},{"4","5","6","−"},{"1","2","3","+"},{"%","0",".","="}}){
                LinearLayout line=desk.row(false);
                for(String key:keys){
                    TextView button=desk.center(key,()->press(key));
                    button.setBackground(new Glass("=".equals(key)?Glass.SELECT:Glass.BAR,desk.dp(4)));
                    LinearLayout.LayoutParams tile=new LinearLayout.LayoutParams(0,-1,1);
                    tile.setMargins(desk.dp(2),desk.dp(2),desk.dp(2),desk.dp(2));
                    line.addView(button,tile);
                }
                addView(line,desk.fill());
            }
        }

        private void press(String key){
            try{
                switch(key){
                    case "C":value="0";stored=null;operation="";replace=false;break;
                    case "⌫":if(!replace&&value.length()>1)value=value.substring(0,value.length()-1);else value="0";
                        if("-".equals(value))value="0";break;
                    case "±":value=number().negate().toPlainString();break;
                    case "%":value=number().movePointLeft(2).stripTrailingZeros().toPlainString();break;
                    case "+":case "−":case "×":case "÷":
                        if(!replace&&!operation.isEmpty())value=calculate().stripTrailingZeros().toPlainString();
                        stored=number();operation=key;replace=true;break;
                    case "=":
                        if(!operation.isEmpty()){
                            value=calculate().stripTrailingZeros().toPlainString();
                            operation="";stored=null;replace=true;
                        }
                        break;
                    default:
                        if(replace||"Error".equals(value)){value="0";replace=false;}
                        if(".".equals(key)){if(!value.contains("."))value+=".";}
                        else if(value.length()<30)value="0".equals(value)?key:value+key;
                }
            }catch(ArithmeticException|NumberFormatException error){
                operation="";stored=null;replace=true;value="Error";
            }
            total.setText(value);
            history.setText(stored==null?"":stored.toPlainString()+" "+operation);
        }
        private BigDecimal number(){return new BigDecimal(value,MathContext.DECIMAL64);}
        private BigDecimal calculate(){
            BigDecimal right=number();
            switch(operation){
                case "+":return stored.add(right,MathContext.DECIMAL64);
                case "−":return stored.subtract(right,MathContext.DECIMAL64);
                case "×":return stored.multiply(right,MathContext.DECIMAL64);
                default:return stored.divide(right,MathContext.DECIMAL64);
            }
        }
    }
}
