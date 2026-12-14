package com.zoeykl.simpleshell;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

final class RootWifi {
    private static final Pattern SCAN=Pattern.compile("^\\s*[0-9a-fA-F:]{17}\\s+(\\d+)\\s+(-?\\d+)(?:\\([^)]*\\))?\\s+([0-9.,>?_]+)\\s+(.*?)\\s+(\\[[^\\r\\n]+)\\s*$");
    private static final Pattern SAVED=Pattern.compile("^\\s*(\\d+)\\s+(.*?)\\s{2,}(\\S+)\\s*$");

    static final class AccessPoint {
        final String name,security;
        final int signal,frequency;
        AccessPoint(String name,String security,int signal,int frequency){
            this.name=name;this.security=security;this.signal=signal;this.frequency=frequency;
        }
    }
    static final class Saved {
        final int id;
        final String name,security;
        Saved(int id,String name,String security){this.id=id;this.name=name;this.security=security;}
    }
    static final class Status {
        boolean enabled;
        String ssid="";
        String scanIssue,savedIssue;
        final List<AccessPoint> nearby=new ArrayList<>();
        final List<Saved> saved=new ArrayList<>();
    }

    static Status read()throws IOException{
        String status=command("status");
        Status result=new Status();
        boolean recognized=false;
        for(String line:status.split("\n")){
            if(line.startsWith("Wifi is enabled")){result.enabled=true;recognized=true;}
            if(line.startsWith("Wifi is disabled")){result.enabled=false;recognized=true;}
            if(line.startsWith("Wifi is connected to ")&&result.ssid.isEmpty()){
                result.ssid=line.substring("Wifi is connected to ".length()).trim();
                if(result.ssid.length()>=2&&result.ssid.startsWith("\"")&&result.ssid.endsWith("\""))
                    result.ssid=result.ssid.substring(1,result.ssid.length()-1);
                if(result.ssid.equalsIgnoreCase("<unknown ssid>"))result.ssid="";
            }
        }
        if(!recognized)throw new IOException("Android did not return a compatible Wi-Fi status.");
        if(result.enabled)try{
            Map<String,AccessPoint> strongest=new LinkedHashMap<>();
            for(String row:command("list-scan-results").split("\n")){
                Matcher columns=SCAN.matcher(row);
                if(!columns.matches())continue;
                String name=columns.group(4).trim();
                if(name.isEmpty())continue;
                AccessPoint ap=new AccessPoint(name,security(columns.group(5)),
                        Integer.parseInt(columns.group(2)),Integer.parseInt(columns.group(1)));
                String key=name.length()+":"+name+ap.security;
                AccessPoint old=strongest.get(key);
                if(old==null||old.signal<ap.signal)strongest.put(key,ap);
            }
            result.nearby.addAll(strongest.values());
            result.nearby.sort(Comparator.comparingInt((AccessPoint ap)->ap.signal).reversed());
        }catch(IOException error){
            result.scanIssue=error.getMessage();
        }
        try{
            for(String row:command("list-networks").split("\n")){
                Matcher columns=SAVED.matcher(row);
                if(columns.matches())result.saved.add(new Saved(Integer.parseInt(columns.group(1)),columns.group(2).trim(),columns.group(3)));
            }
        }catch(IOException error){
            result.savedIssue=error.getMessage();
        }
        return result;
    }

    private static String security(String flags){
        if(flags.contains("EAP")||flags.contains("SUITE_B")||flags.contains("DPP")||flags.contains("WEP"))return "unsupported";
        if(flags.contains("PSK"))return "wpa2";
        if(flags.contains("SAE"))return "wpa3";
        if(flags.contains("OWE"))return "owe";
        return "open";
    }

    static void enable(boolean enabled)throws IOException{command("set-wifi-enabled "+(enabled?"enabled":"disabled"));}
    static void scan()throws IOException{command("start-scan");}
    static void forget(int id)throws IOException{
        if(id<0)throw new IOException("Invalid network.");
        String result=command("forget-network "+id);
        if(!result.toLowerCase(Locale.ROOT).contains("successful"))throw new IOException("Android did not confirm forgetting this network.");
    }

    static void join(String ssid,String security,String password,boolean hidden)throws IOException{
        byte[] bytes=ssid.getBytes(StandardCharsets.UTF_8);
        if(bytes.length<1||bytes.length>32||ssid.indexOf(0)>=0)throw new IOException("SSID must be 1–32 UTF-8 bytes.");
        if(!Arrays.asList("open","owe","wpa2","wpa3").contains(security))throw new IOException("This security mode needs Android Wi-Fi Settings.");
        boolean secured=security.equals("wpa2")||security.equals("wpa3");
        if(secured&&(password.length()<8||password.length()>63||password.chars().anyMatch(c->c<32||c==127)))
            throw new IOException("Enter a password with 8–63 characters and no control characters.");
        StringBuilder hex=new StringBuilder();
        for(byte value:bytes)hex.append(Character.forDigit((value&255)>>4,16)).append(Character.forDigit(value&15,16));
        String result=command("connect-network "+hex+" "+security+(secured?" "+quote(password):"")+" -x"+(hidden?" -h":""));
        if(!result.contains("Connection initiated"))
            throw new IOException("Android declined the connection request. Check the network and password.");
    }

    private static String quote(String value){return "'"+value.replace("'","'\\''")+"'";}

    private static String command(String operation)throws IOException{
        boolean credential=operation.startsWith("connect-network ");
        String marker="SimpleShell Wi-Fi root ready";
        String preamble="[ \"$(/system/bin/id -u)\" = 0 ] || exit 1; printf '%s\\n' '"+marker+"'; ";
        String command="exec /system/bin/cmd wifi "+operation;
        Process process=null;
        FutureTask<String> output=null;
        try{
            // Use stdin so the root launcher itself does not retain Wi-Fi credentials in its arguments.
            try{
                process=new ProcessBuilder("su","-c",preamble+(credential?"exec /system/bin/sh":command))
                        .redirectErrorStream(true).start();
            }catch(IOException unavailable){
                throw new IOException("SimpleShell could not start su.");
            }
            Process running=process;
            output=new FutureTask<>(()->{
                StringBuilder result=new StringBuilder();
                try(BufferedReader reader=new BufferedReader(new InputStreamReader(running.getInputStream(),StandardCharsets.UTF_8))){
                    for(String line;(line=reader.readLine())!=null;){
                        if(result.length()<65536)result.append(line).append('\n');
                    }
                }
                running.waitFor();
                return result.toString();
            });
            new Thread(output,"SimpleShell Wi-Fi response").start();
            try(OutputStream writer=process.getOutputStream()){
                if(credential)writer.write((command+"\n").getBytes(StandardCharsets.UTF_8));
            }catch(IOException pipe){
                if(!credential)throw pipe;
            }
            String text=output.get(12,TimeUnit.SECONDS);
            int start=text.indexOf(marker+"\n");
            if(start<0)throw new IOException("SimpleShell did not receive root access from su.");
            String response=text.substring(start+marker.length()+1);
            String firstLine=response.trim().split("\n",2)[0].toLowerCase(Locale.ROOT);
            if(firstLine.startsWith("unknown command")||firstLine.startsWith("can't find service"))
                throw new IOException("This Android build does not provide that Wi-Fi command.");
            if(firstLine.startsWith("exception occurred")||firstLine.startsWith("java.lang.securityexception")
                    ||firstLine.startsWith("permission denial"))
                throw new IOException("Android rejected the Wi-Fi command after root was granted.");
            if(running.exitValue()!=0)throw new IOException("Android could not complete the Wi-Fi command.");
            return response;
        }catch(TimeoutException e){throw new IOException("The root Wi-Fi request timed out.");}
        catch(ExecutionException e){throw new IOException("Could not read the Android Wi-Fi response.");}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("Wi-Fi request was interrupted.");}
        finally{
            if(process!=null)process.destroy();
            if(output!=null)output.cancel(true);
        }
    }
}
