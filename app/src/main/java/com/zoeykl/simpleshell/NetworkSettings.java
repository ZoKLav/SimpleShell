package com.zoeykl.simpleshell;

import android.content.Intent;
import android.net.*;
import android.provider.Settings;

final class NetworkSettings {
    private static final String GROUP=ControlCatalog.GROUPS[1];

    static void center(Control panel){
        panel.route("Network and Sharing Center",GROUP,()->{
            ConnectivityManager manager=panel.h.getSystemService(ConnectivityManager.class);
            Network active=manager.getActiveNetwork();
            NetworkCapabilities caps=active==null?null:manager.getNetworkCapabilities(active);
            panel.sub(active==null?"Not connected":transport(caps)
                    +(caps!=null&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)?"  •  Internet access":"  •  No validated internet"));
            panel.action("Network Connections","Inspect the active network and its addresses.",()->connections(panel));
            panel.action("Wireless Network Connection","Scan, connect, or join a hidden Wi-Fi network.",()->wireless(panel));
            panel.action("Saved Wireless Networks","Manage stored wireless profiles.",()->saved(panel));
            panel.action("Wireless properties","Inspect the Wi-Fi interface, link addresses and DNS.",()->properties(panel));
            panel.systemLink("Hotspot and tethering","android.settings.TETHER_SETTINGS");
            panel.systemLink("VPN",Settings.ACTION_VPN_SETTINGS);
        });
    }

    static void connections(Control panel){
        panel.route("Network Connections",GROUP,()->{
            ConnectivityManager manager=panel.h.getSystemService(ConnectivityManager.class);
            Network active=manager.getActiveNetwork();
            LinkProperties link=active==null?null:manager.getLinkProperties(active);
            NetworkCapabilities caps=active==null?null:manager.getNetworkCapabilities(active);
            if(link==null)panel.sub("No active network.");
            else{
                panel.sub(transport(caps)+"   •   "+link.getInterfaceName());
                for(LinkAddress address:link.getLinkAddresses())panel.sub("Address  "+address);
                if(!link.getDnsServers().isEmpty())panel.sub("DNS  "+link.getDnsServers());
            }
            panel.action("Wireless Network Connection","Open wireless network settings.",()->wireless(panel));
            panel.body.addView(panel.d.button("Refresh",panel::redraw));
            panel.systemLink("Android network settings",Settings.ACTION_WIRELESS_SETTINGS);
        });
    }

    static void wireless(Control panel){wifiPage(panel,false);}
    static void saved(Control panel){wifiPage(panel,true);}

    private static void wifiPage(Control panel,boolean saved){
        panel.route(saved?"Saved Wireless Networks":"Wireless Network Connection",GROUP,()->{
            WifiPane wifi=new WifiPane(panel.d,false,saved);
            panel.body.addView(wifi,-1,panel.dp(380));
            wifi.load(false);
            panel.action("Wireless properties","Connection details and Android-managed IP and proxy settings.",()->properties(panel));
            panel.systemLink("Android Wi-Fi settings",Settings.ACTION_WIFI_SETTINGS);
        });
    }

    static void properties(Control panel){
        panel.route("Wireless Properties",GROUP,()->{
            ConnectivityManager manager=panel.h.getSystemService(ConnectivityManager.class);
            Network active=manager.getActiveNetwork();
            Network wifi=null;
            for(Network network:manager.getAllNetworks()){
                NetworkCapabilities caps=manager.getNetworkCapabilities(network);
                if(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){
                    wifi=network;
                    if(network.equals(active))break;
                }
            }
            if(wifi==null)panel.sub("Wi-Fi is disconnected.");
            else{
                NetworkCapabilities caps=manager.getNetworkCapabilities(wifi);
                LinkProperties link=manager.getLinkProperties(wifi);
                panel.sub(caps!=null&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                        ?"Connected  •  Internet access":"Connected");
                if(link!=null){
                    panel.sub("Interface  "+link.getInterfaceName());
                    for(LinkAddress address:link.getLinkAddresses())panel.sub("IP address  "+address);
                    for(RouteInfo route:link.getRoutes())
                        if(route.isDefaultRoute()&&route.getGateway()!=null)panel.sub("Default gateway  "+route.getGateway().getHostAddress());
                    for(java.net.InetAddress server:link.getDnsServers())panel.sub("DNS server  "+server.getHostAddress());
                    panel.sub("Proxy  "+(link.getHttpProxy()==null?"None":link.getHttpProxy().toString()));
                }
            }
            panel.body.addView(panel.d.button("Refresh",panel::redraw));
            panel.systemLink("Edit Wi-Fi profile, IP or proxy settings",Settings.ACTION_WIFI_SETTINGS);
        });
    }

    private static String transport(NetworkCapabilities caps){
        if(caps==null)return "Network";
        if(caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))return "VPN";
        if(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))return "Wi-Fi";
        if(caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))return "Ethernet";
        if(caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))return "Mobile network";
        return "Network";
    }
}
