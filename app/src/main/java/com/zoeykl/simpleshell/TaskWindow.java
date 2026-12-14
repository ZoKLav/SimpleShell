package com.zoeykl.simpleshell;

import android.content.pm.ApplicationInfo;
import android.graphics.*;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.*;

final class TaskWindow extends LinearLayout {
    static final String[] TABS = {"Processes", "Performance", "Details"};
    static final String[] METRICS = {"CPU", "Memory", "Storage", "Network"};
    final Desk desk;
    final TaskMonitor monitor;
    final LinearLayout tabs, body;
    final TextView ending, status, rootAccess;
    final ArrayList<Row> rows = new ArrayList<>();
    private static final int HISTORY_LIMIT=30;
    private final Map<String,Series> series=new LinkedHashMap<>();
    private final Map<String,GraphCard> cards=new LinkedHashMap<>();
    final HashMap<String, String> labels = new HashMap<>();
    TaskMonitor.Snapshot latest, prior;
    int tab, metric;
    String selected;
    ListView table;
    LinearLayout metricBar,graphs;
    ScrollView graphScroll;

    private static final class Series {
        String title,detail="";
        final boolean traffic,split;
        final ArrayDeque<float[]> samples=new ArrayDeque<>();
        Series(String title,boolean traffic,boolean split){
            this.title=title;this.traffic=traffic;this.split=split;
        }
        void add(float first,float second){
            samples.addLast(new float[]{first,second});
            if(samples.size()>HISTORY_LIMIT)samples.removeFirst();
        }
    }
    final BaseAdapter adapter = new BaseAdapter() {
        public int getCount() { return rows.size(); }
        public Row getItem(int position) { return rows.get(position); }
        public long getItemId(int position) { return position; }
        public View getView(int position, View unused, ViewGroup parent) {
            Row entry = getItem(position);
            LinearLayout line = desk.row(false);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setLayoutParams(new AbsListView.LayoutParams(-1, desk.dp(36)));
            line.setBackground(entry.key.equals(selected) ? new Glass(Glass.SELECT, desk.dp(3))
                    : new android.graphics.drawable.ColorDrawable(position % 2 == 0 ? 0x0affbbc7 : 0));
            TextView name = cell(entry.label);
            if (entry.app != null) desk.decorate(name, entry.app.loadIcon(desk.h.getPackageManager()), false);
            line.addView(name, desk.flex());
            for (int i = 0; i < entry.columns.length; i++)
                line.addView(cell(entry.columns[i]), desk.dp(width(i)), -1);
            line.setOnClickListener(v -> { selected = entry.key; adapter.notifyDataSetChanged(); constraints(); });
            line.setOnLongClickListener(v->{chooseProcess(entry);return true;});
            return line;
        }
    };

    static final class Row {
        final String key, label;
        final String[] columns;
        final ApplicationInfo app;
        Row(String key, String label, ApplicationInfo app, String... columns) {
            this.key=key; this.label=label; this.app=app; this.columns=columns;
        }
    }

    static final class Group {
        final ApplicationInfo app;
        long rss;
        float cpu;
        int count;
        Group(ApplicationInfo app) { this.app=app; }
    }

    static void open(Desk desk) {
        for (Desk.Pane pane : desk.panes) {
            if (pane.body instanceof TaskWindow) {
                desk.dismissMenu();
                pane.focusPane();
                desk.h.monitor.update(false);
                return;
            }
        }
        TaskWindow view = new TaskWindow(desk);
        desk.pane("Task Manager", view, 850, 522, -1);
        desk.h.monitor.update(true);
    }

    private TaskWindow(Desk desk) {
        super(desk.c);
        this.desk = desk;
        monitor = desk.h.monitor;
        setOrientation(VERTICAL);
        tabs = desk.row(false);
        tabs.setBackground(new Glass(Glass.BAR, desk.dp(5)));
        for (int i=0;i<TABS.length;i++) {
            int next=i;
            tabs.addView(desk.center(TABS[i], () -> switchTab(next)), desk.dp(114), -1);
        }
        addView(tabs, -1, desk.dp(42));
        body=desk.row(true);
        addView(body, desk.fill());
        LinearLayout footer = desk.row(false);
        footer.setBackground(new Glass(Glass.BAR, desk.dp(5)));
        status=desk.label("",13);
        footer.addView(status,desk.flex());
        rootAccess=desk.button("Enable root stats",()->desk.confirm(
                "Read per-core CPU and interface counters, plus the process list, via root?",()->{
            desk.h.p.edit().putBoolean("taskRoot",true).apply();
            monitor.update(true);
            constraints();
        }));
        footer.addView(rootAccess,desk.dp(130),-1);
        footer.addView(desk.button("Refresh", () -> monitor.update(true)),desk.dp(72),-1);
        ending=desk.center("End app…", this::end);
        footer.addView(ending,desk.dp(103),-1);
        addView(footer,-1,desk.dp(42));
        switchTab(0);
        if(monitor.snapshot!=null)update(monitor.snapshot);
    }

    private int width(int column) {
        if (tab==0) return new int[]{65,90,106}[column];
        return new int[]{59,72,56,90,102}[column];
    }

    private TextView cell(String text) {
        TextView cell=desk.label(text,13);
        cell.setSingleLine();
        cell.setEllipsize(TextUtils.TruncateAt.END);
        return cell;
    }

    private void switchTab(int value) {
        tab=value;
        selected=null;
        body.removeAllViews();
        for (int i=0;i<TABS.length;i++)
            tabs.getChildAt(i).setBackground(i==tab?new Glass(Glass.SELECT,desk.dp(4)):null);
        if (tab==1) {
            performance();
        } else {
            LinearLayout headers=desk.row(false);
            headers.setBackgroundColor(0xff49363e);
            headers.addView(cell(tab==0?"Application":"Process"),desk.flex());
            String[] columns=tab==0?new String[]{"Count","CPU avg.","RSS total"}
                    :new String[]{"PID","UID","State","CPU time","RSS"};
            for (int i=0;i<columns.length;i++) headers.addView(cell(columns[i]),desk.dp(width(i)),-1);
            body.addView(headers,-1,desk.dp(36));
            table=new ListView(desk.c);
            table.setDivider(null);
            table.setAdapter(adapter);
            body.addView(table,desk.fill());
            rebuild();
        }
        constraints();
    }

    private void rebuild() {
        rows.clear();
        if (latest!=null && tab==0) {
            Map<String,Group> apps = new TreeMap<>();
            for (TaskMonitor.ProcessRow process:latest.processes) {
                if (process.app==null) continue;
                Group group=apps.computeIfAbsent(process.app.packageName,key->new Group(process.app));
                group.count++;
                group.rss+=process.rssKiB;
                group.cpu+=process.cpu;
            }
            for (Group group:apps.values()) {
                rows.add(new Row(group.app.packageName,label(group.app),group.app,
                        Integer.toString(group.count), percent(group.cpu), memory(group.rss*1024)));
            }
            rows.sort(Comparator.comparing(row->row.label,String.CASE_INSENSITIVE_ORDER));
        } else if (latest!=null && tab==2) {
            for (TaskMonitor.ProcessRow process:latest.processes) {
                rows.add(new Row("pid:"+process.pid,process.name,process.app,Integer.toString(process.pid),
                        Integer.toString(process.uid),process.state,process.time,memory(process.rssKiB*1024)));
            }
        }
        adapter.notifyDataSetChanged();
    }

    private String label(ApplicationInfo app) {
        return labels.computeIfAbsent(app.packageName,key->app.loadLabel(desk.h.getPackageManager()).toString());
    }

    private ApplicationInfo selectedApp() {
        for (Row row:rows) if (row.key.equals(selected)) return row.app;
        return null;
    }

    private void constraints() {
        boolean root=desk.h.p.getBoolean("taskRoot",false);
        boolean canStop=tab!=1 && TaskMonitor.stoppable(desk.h,selectedApp());
        ending.setEnabled(canStop);
        ending.setAlpha(canStop?1f:.45f);
        rootAccess.setVisibility(root?GONE:VISIBLE);
        status.setText(latest==null?"Reading device stats…":tab==1?"Live device stats":
                !root?"Process stats require root.":latest.error!=null?latest.error:
                rows.size()+(tab==0?" apps  •  RSS includes shared memory":" processes  •  CPU time is cumulative"));
    }

    private void chooseProcess(Row entry){
        if(latest==null||entry.app==null){desk.toast("Choose a row for an Android app.");return;}
        ArrayList<TaskMonitor.ProcessRow> matches=new ArrayList<>();
        for(TaskMonitor.ProcessRow row:latest.processes){
            if(!monitor.killable(row)||!entry.app.packageName.equals(row.app.packageName))continue;
            if(entry.key.startsWith("pid:")&&!entry.key.equals("pid:"+row.pid))continue;
            matches.add(row);
        }
        if(matches.isEmpty()){desk.toast("No killable app process was found.");return;}
        if(matches.size()==1){monitor.prepareKill(matches.get(0),desk);return;}
        LinearLayout choices=desk.row(true);
        for(TaskMonitor.ProcessRow row:matches){
            choices.addView(desk.menuOption("PID "+row.pid+"   "+row.name,android.R.drawable.ic_menu_manage,()->{
                desk.hideSheet();monitor.prepareKill(row,desk);
            }));
        }
        desk.sheet("Choose a process",choices,"Cancel",null);
    }

    private void end() {
        ApplicationInfo app=selectedApp();
        if (!TaskMonitor.stoppable(desk.h,app)) return;
        desk.ask("End "+label(app)+"?","This force-stops all processes of "+app.packageName+" for this Android user. Unsaved work may be lost.",
                "End app",()->monitor.stop(app,this));
    }

    void update(TaskMonitor.Snapshot sample) {
        float missing=Float.NaN;
        PerformanceStats next=sample.performance;
        PerformanceStats previous=prior==null?null:prior.performance;
        long elapsed=prior==null?0:sample.time-prior.time;
        float cpu=next.total==null?missing:next.total.usageSince(previous==null?null:previous.total);
        record("cpu","Total CPU",false,false,cpu,missing,
                Float.isFinite(cpu)?percent(cpu):next.total==null?"CPU counters unavailable":"Waiting for samples");
        record("memory","Memory",false,false,usage(sample.memory,sample.available),missing,
                memory(sample.memory-sample.available)+" / "+memory(sample.memory));
        record("storage","Storage",false,false,usage(sample.storage,sample.free),missing,
                memory(sample.free)+" free / "+memory(sample.storage));

        float totalRx=prior==null?missing:rate(sample.rx,prior.rx,elapsed);
        float totalTx=prior==null?missing:rate(sample.tx,prior.tx,elapsed);
        record("network","Total network",true,true,totalRx,totalTx,traffic(totalRx,totalTx,"Waiting for samples"));

        for(int id:next.coreIds){
            PerformanceStats.Cpu core=next.cores.get(id);
            float load=core==null?missing:core.usageSince(previous==null?null:previous.cores.get(id));
            String status=core!=null?"Waiting for samples":next.total==null?"CPU counters unavailable":"Offline";
            record("cpu:"+id,"CPU "+id,false,false,load,missing,Float.isFinite(load)?percent(load):status);
        }

        // Keep history for disconnected interfaces. A missing sample separates the old and new counter runs.
        for(Map.Entry<String,Series> item:series.entrySet()){
            String key=item.getKey();
            if(key.startsWith("link:")&&!next.links.containsKey(key.substring(5))){
                item.getValue().add(missing,missing);
                item.getValue().detail="Not present";
            }
        }
        for(PerformanceStats.Link link:next.links.values()){
            PerformanceStats.Link old=previous==null?null:previous.links.get(link.name);
            float rx=old==null?missing:rate(link.rx,old.rx,elapsed);
            float tx=old==null?missing:rate(link.tx,old.tx,elapsed);
            String status=link.knownState&&!link.connected?link.state():traffic(rx,tx,link.state());
            record("link:"+link.name,link.title(),true,true,rx,tx,status);
        }
        prior=latest=sample;
        if (tab==1) refreshChart(); else rebuild();
        constraints();
    }

    private static float rate(long current,long previous,long elapsed){
        return current<0||previous<0||current<previous||elapsed<=0?Float.NaN:1000f*(current-previous)/elapsed;
    }

    private static String traffic(float rx,float tx,String fallback){
        if(!Float.isFinite(rx)&&!Float.isFinite(tx))return fallback;
        return "↓ "+rateLabel(rx)+"   ↑ "+rateLabel(tx);
    }

    private static String rateLabel(float rate){
        return Float.isFinite(rate)?memory((long)rate)+"/s":"—";
    }

    private void record(String key,String title,boolean traffic,boolean split,float first,float second,String detail){
        Series item=series.computeIfAbsent(key,k->new Series(title,traffic,split));
        item.title=title;
        item.detail=detail;
        item.add(first,second);
    }

    private void performance() {
        metricBar=desk.row(false);
        metricBar.setPadding(desk.dp(4),desk.dp(4),desk.dp(4),0);
        for (int i=0;i<METRICS.length;i++) {
            int index=i;
            TextView option=ControlChrome.button(desk,METRICS[i],()->{
                if(metric==index)return;
                metric=index;
                graphScroll.scrollTo(0,0);
                refreshChart();
            });
            LinearLayout.LayoutParams placement=new LinearLayout.LayoutParams(0,-1,1);
            placement.setMargins(desk.dp(2),0,desk.dp(2),0);
            metricBar.addView(option,placement);
        }
        body.addView(metricBar,-1,desk.dp(53));
        graphs=desk.row(true);
        graphs.setPadding(desk.dp(8),desk.dp(7),desk.dp(8),desk.dp(8));
        graphScroll=desk.scroll(graphs);
        body.addView(graphScroll,desk.fill());
        cards.clear();
        refreshChart();
    }

    private void refreshChart() {
        for(int i=0;i<METRICS.length;i++){
            View option=metricBar.getChildAt(i);
            if(option.isSelected()==(i==metric))continue;
            option.setSelected(i==metric);
            ControlChrome.background(desk,option,Glass.ROW,i==metric);
        }

        LinkedHashMap<String,Series> shown=new LinkedHashMap<>();
        String key=METRICS[metric].toLowerCase(Locale.ROOT);
        Series total=series.get(key);
        if(total!=null)shown.put(key,total);
        if(metric==0&&latest!=null){
            for(int id:latest.performance.coreIds)addSeries(shown,"cpu:"+id);
        }
        if(metric==3){
            // Keep real interfaces first and show placeholders only when there is no interface of that kind.
            if(latest!=null){
                for(PerformanceStats.Link link:latest.performance.links.values())addSeries(shown,"link:"+link.name);
            }
            for(String name:series.keySet()){
                if(name.startsWith("link:")&&!name.startsWith("link:@"))addSeries(shown,name);
            }
        }
        if(shown.isEmpty()){
            if(graphs.getChildCount()==0)graphs.addView(desk.label("Reading device stats…",14));
            return;
        }
        if(!new ArrayList<>(cards.keySet()).equals(new ArrayList<>(shown.keySet()))){
            graphs.removeAllViews();
            cards.clear();
            for(Map.Entry<String,Series> item:shown.entrySet()){
                GraphCard card=new GraphCard(item.getValue(),item.getKey().equals(key));
                cards.put(item.getKey(),card);
                LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(-1,-2);
                layout.bottomMargin=desk.dp(7);
                graphs.addView(card,layout);
            }
        }
        for(GraphCard card:cards.values())card.refresh();
    }

    private void addSeries(Map<String,Series> shown,String key){
        Series datum=series.get(key);
        if(datum!=null)shown.put(key,datum);
    }

    private final class GraphCard extends LinearLayout {
        final Series series;
        final TextView title,detail;
        final Chart chart;

        GraphCard(Series series,boolean overview){
            super(desk.c);
            this.series=series;
            setOrientation(VERTICAL);
            setPadding(desk.dp(8),desk.dp(5),desk.dp(8),desk.dp(8));
            setBackground(new Glass(Glass.ROW,desk.dp(6)));
            LinearLayout heading=desk.row(false);
            heading.setGravity(Gravity.CENTER_VERTICAL);
            title=desk.label(series.title,overview?16:14);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            detail=desk.label(series.detail,12);
            detail.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
            heading.addView(detail,new LinearLayout.LayoutParams(0,-2,1));
            addView(heading,-1,-2);
            chart=new Chart(series);
            addView(chart,-1,desk.dp(overview?140:76));
        }

        void refresh(){
            title.setText(series.title);
            detail.setText(series.detail);
            chart.invalidate();
        }
    }

    private static float usage(long total,long free) {return total>0?100f*(total-free)/total:Float.NaN;}
    private static String percent(float amount) {return String.format(Locale.ROOT,"%.1f%%",amount);}
    private static String memory(long bytes) {
        if(bytes<0)return "—";
        if(bytes>=1073741824L)return String.format(Locale.ROOT,"%.1f GiB",bytes/1073741824d);
        if(bytes>=1048576L)return String.format(Locale.ROOT,"%.1f MiB",bytes/1048576d);
        if(bytes>=1024)return String.format(Locale.ROOT,"%.0f KiB",bytes/1024d);
        return bytes+" B";
    }

    private final class Chart extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Series series;
        Chart(Series series){
            super(desk.c);this.series=series;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(Canvas canvas) {
            float w=getWidth(),h=getHeight();
            canvas.drawColor(0xff241f23);
            paint.setColor(Glass.tint(0xff493945));
            paint.setStrokeWidth(1);
            for(int i=0;i<=10;i++)canvas.drawLine(w*i/10,0,w*i/10,h,paint);
            for(int i=0;i<=4;i++)canvas.drawLine(0,h*i/4,w,h*i/4,paint);
            float max=series.traffic?1024:100;
            if(series.traffic)for(float[] point:series.samples)
                for(float value:point)if(Float.isFinite(value))max=Math.max(max,value);
            trace(canvas,w,h,max,0,Glass.tint(0xfff486ab));
            if(series.split)trace(canvas,w,h,max,1,Glass.tint(0xffd5a3bd));
        }
        private void trace(Canvas canvas,float width,float height,float max,int valueIndex,int color){
            paint.setColor(color);
            paint.setStrokeWidth(desk.dp(2));
            int index=HISTORY_LIMIT-series.samples.size();
            float lastX=0,lastY=0;
            boolean joined=false;
            for(float[] point:series.samples){
                float x=width*index++/(HISTORY_LIMIT-1);
                float value=point[valueIndex];
                if(!Float.isFinite(value)){joined=false;continue;}
                float y=height-1-(height-2)*Math.min(1,Math.max(0,value)/max);
                if(joined)canvas.drawLine(lastX,lastY,x,y,paint);
                else canvas.drawCircle(x,y,desk.dp(1),paint);
                lastX=x;lastY=y;joined=true;
            }
        }
    }
}
