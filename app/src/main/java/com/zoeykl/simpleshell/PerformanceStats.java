package com.zoeykl.simpleshell;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.*;

final class PerformanceStats {
    static final int WIFI=1, CELLULAR=2, ETHERNET=3;

    static final class Cpu {
        final long total,idle;
        Cpu(long total,long idle){this.total=total;this.idle=idle;}
        float usageSince(Cpu previous){
            if(previous==null||total<=previous.total||idle<previous.idle)return Float.NaN;
            long elapsed=total-previous.total;
            return Math.max(0,Math.min(100,100f*(elapsed-(idle-previous.idle))/elapsed));
        }
    }

    static final class Link {
        final String name;
        int type;
        boolean present,connected,knownState;
        long rx=-1,tx=-1;
        Link(String name){
            this.name=name;type=typeForName(name);
        }
        String title(){
            switch(type){
                case WIFI:return name.equals("@wifi")?"Wi-Fi":"Wi-Fi  ·  "+name;
                case CELLULAR:return name.equals("@cellular")?"Cellular":"Cellular  ·  "+name;
                case ETHERNET:return "Ethernet  ·  "+name;
                default:return name;
            }
        }
        String state(){
            if(!present)return "Not present";
            if(knownState&&!connected)return "Disconnected";
            if(rx<0||tx<0)return "Counters unavailable";
            return "Waiting for samples";
        }
    }

    final SortedSet<Integer> coreIds=new TreeSet<>();
    final Map<Integer,Cpu> cores=new TreeMap<>();
    final Map<String,Link> links=new TreeMap<>();
    Cpu total;

    void readDevice(Context context){
        readPossible(readOne("/sys/devices/system/cpu/possible"));
        if(coreIds.isEmpty())for(int i=0;i<Runtime.getRuntime().availableProcessors();i++)coreIds.add(i);
        readFile("/proc/stat");
        readFile("/proc/net/dev");
        try{
            Enumeration<NetworkInterface> found=NetworkInterface.getNetworkInterfaces();
            if(found!=null)while(found.hasMoreElements()){
                NetworkInterface iface=found.nextElement();
                String name=iface.getName();
                if(!valid(name))continue;
                Link link=link(name);
                link.present=true;
                try{link.connected=iface.isUp();link.knownState=true;}
                catch(SocketException ignored){}
            }
        }catch(SocketException|SecurityException ignored){}
        for(Link link:links.values()){
            String path="/sys/class/net/"+link.name;
            applyState(link,readOne(path+"/operstate"));
            String carrier=readOne(path+"/carrier");
            if(carrier.equals("0")||carrier.equals("1")){
                link.knownState=true;link.connected=carrier.equals("1");
            }
            if(link.rx<0)link.rx=readCounter(path+"/statistics/rx_bytes");
            if(link.tx<0)link.tx=readCounter(path+"/statistics/tx_bytes");
        }
        try{
            ConnectivityManager manager=context.getSystemService(ConnectivityManager.class);
            if(manager==null)return;
            for(Network network:manager.getAllNetworks()){
                LinkProperties properties=manager.getLinkProperties(network);
                NetworkCapabilities caps=manager.getNetworkCapabilities(network);
                if(properties==null||caps==null||!valid(properties.getInterfaceName()))continue;
                int type=caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?WIFI:
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?CELLULAR:
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?ETHERNET:0;
                if(type==0)continue;
                Link link=link(properties.getInterfaceName());
                link.type=type;link.present=true;link.connected=true;link.knownState=true;
            }
        }catch(SecurityException ignored){}
    }

    private static void applyState(Link link,String state){
        if(state.equals("up")){
            link.knownState=true;link.connected=true;
        }else if(state.equals("down")||state.equals("lowerlayerdown")||state.equals("dormant")||state.equals("notpresent")){
            link.knownState=true;link.connected=false;
        }
    }

    void addMissingLinks(){
        boolean wifi=false,cellular=false;
        for(Link value:links.values()){
            wifi|=value.type==WIFI;
            cellular|=value.type==CELLULAR;
        }
        if(!wifi)link("@wifi").type=WIFI;
        if(!cellular)link("@cellular").type=CELLULAR;
        link("eth0");
    }

    private void readFile(String path){
        try(BufferedReader reader=new BufferedReader(new FileReader(path))){
            for(String line;(line=reader.readLine())!=null;)readLine(line);
        }catch(IOException|SecurityException ignored){}
    }

    boolean readLine(String line){
        if(line.startsWith("POSSIBLE ")){readPossible(line.substring(9));return true;}
        if(line.startsWith("STATE ")){
            String[] fields=line.split(" ",3);
            if(fields.length==3&&valid(fields[1])){
                Link link=link(fields[1]);
                link.present=true;
                applyState(link,fields[2]);
            }
            return true;
        }
        if(line.startsWith("CARRIER ")){
            String[] fields=line.split(" ",3);
            if(fields.length==3&&valid(fields[1])&&(fields[2].equals("0")||fields[2].equals("1"))){
                Link link=link(fields[1]);
                link.present=true;link.connected=fields[2].equals("1");link.knownState=true;
            }
            return true;
        }
        if(line.startsWith("cpu")){
            String[] fields=line.trim().split("\\s+");
            if(fields.length<5||!(fields[0].equals("cpu")||fields[0].matches("cpu[0-9]+")))return false;
            try{
                long total=0;
                for(int i=1;i<Math.min(fields.length,9);i++)total+=Long.parseLong(fields[i]);
                long idle=Long.parseLong(fields[4])+(fields.length>5?Long.parseLong(fields[5]):0);
                Cpu sample=new Cpu(total,idle);
                if(fields[0].equals("cpu"))this.total=sample;
                else{
                    int id=Integer.parseInt(fields[0].substring(3));
                    coreIds.add(id);cores.put(id,sample);
                }
            }catch(NumberFormatException ignored){}
            return true;
        }
        int colon=line.indexOf(':');
        if(colon<1)return false;
        String name=line.substring(0,colon).trim();
        String tail=line.substring(colon+1).trim();
        if(!valid(name)||tail.isEmpty())return false;
        String[] fields=tail.split("\\s+");
        if(fields.length!=16)return false;
        try{
            long rx=Long.parseLong(fields[0]),tx=Long.parseLong(fields[8]);
            Link link=link(name);
            link.present=true;link.rx=rx;link.tx=tx;
            return true;
        }catch(NumberFormatException ignored){return false;}
    }

    private void readPossible(String ranges){
        for(String range:ranges.trim().split(",")){
            String[] ends=range.split("-",2);
            try{
                int first=Integer.parseInt(ends[0]),last=ends.length==1?first:Integer.parseInt(ends[1]);
                if(first>=0&&last<1024)for(int id=first;id<=last;id++)coreIds.add(id);
            }catch(NumberFormatException ignored){}
        }
    }

    private Link link(String name){return links.computeIfAbsent(name,Link::new);}
    private static boolean valid(String name){
        return name!=null&&!name.equals("lo")&&name.matches("[A-Za-z0-9_.-]{1,32}");
    }
    private static long readCounter(String path){
        try{return Long.parseLong(readOne(path));}
        catch(NumberFormatException ignored){return -1;}
    }
    private static String readOne(String path){
        try(BufferedReader in=new BufferedReader(new FileReader(path))){
            String line=in.readLine();
            return line==null?"":line.trim();
        }catch(IOException|SecurityException ignored){return "";}
    }

    private static int typeForName(String name){
        if(name.matches("(wlan|swlan|wifi|p2p|ap)[0-9].*"))return WIFI;
        if(name.matches("(rmnet|ccmni|pdp|wwan|v4-rmnet|clat|v4-ccmni).*"))return CELLULAR;
        if(name.matches("(eth[0-9]|en[opsx]|rndis|usb[0-9]).*"))return ETHERNET;
        return 0;
    }
}
