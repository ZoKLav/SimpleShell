package com.zoeykl.simpleshell;

import android.content.pm.ApplicationInfo;
import android.graphics.*;
import android.os.SystemClock;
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
    final ArrayDeque<float[]> history = new ArrayDeque<>();
    final HashMap<String, String> labels = new HashMap<>();
    TaskMonitor.Snapshot latest, prior;
    long priorTime;
    int tab, metric;
    String selected;
    ListView table;
    Chart chart;
    TextView metricText;
    float cpu = Float.NaN, network = Float.NaN;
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
                "Read this device’s process list and CPU counters via root?",()->{
            desk.h.p.edit().putBoolean("taskRoot",true).apply();
            monitor.update(true);
            constraints();
        }));
        footer.addView(rootAccess,desk.dp(130),-1);
        footer.addView(desk.button("Refresh", () -> monitor.update(true)),desk.dp(72),-1);
        ending=desk.center("End app…", this::end);
        footer.addView(ending,desk.dp(103),-1);
        addView(footer,-1,desk.dp(42));
        latest=monitor.snapshot;
        switchTab(0);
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
        status.setText(!root&&tab!=1?"Process stats require root.":latest==null?"Reading device stats…":latest.error!=null?latest.error:
                tab==1?"Live device stats":rows.size()+(tab==0?" apps  •  RSS includes shared memory":" processes  •  CPU time is cumulative"));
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
            choices.addView(desk.button("PID "+row.pid+"   "+row.name,()->{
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
        long now=SystemClock.elapsedRealtime();
        if (prior!=null) {
            long all=sample.ticks-prior.ticks;
            if (sample.cpuAvailable && prior.cpuAvailable && all>0)
                cpu=100f*(all-(sample.idle-prior.idle))/all;
            if (sample.rx>=prior.rx && prior.rx>=0 && sample.tx>=prior.tx && prior.tx>=0 && now>priorTime)
                network=1000f*((sample.rx-prior.rx)+(sample.tx-prior.tx))/(now-priorTime);
        }
        if (!sample.cpuAvailable) cpu=Float.NaN;
        if (sample.rx<0 || sample.tx<0) network=Float.NaN;
        prior=sample;
        priorTime=now;
        latest=sample;
        history.addLast(new float[]{cpu,usage(sample.memory,sample.available),usage(sample.storage,sample.free),network});
        if (history.size()>30) history.removeFirst();
        if (tab==1) refreshChart(); else rebuild();
        constraints();
    }

    private void performance() {
        LinearLayout layout=desk.row(false);
        LinearLayout metrics=desk.row(true);
        metrics.setBackgroundColor(0xff2a2428);
        for (int i=0;i<METRICS.length;i++) {
            int index=i;
            metrics.addView(desk.button(METRICS[i],()->{metric=index;refreshChart();}),-1,desk.dp(46));
        }
        layout.addView(metrics,desk.dp(128),-1);
        LinearLayout graph=desk.row(true);
        graph.setPadding(desk.dp(14),desk.dp(10),desk.dp(14),desk.dp(10));
        metricText=desk.label("",17);
        graph.addView(metricText,-1,desk.dp(47));
        chart=new Chart();
        graph.addView(chart,desk.fill());
        layout.addView(graph,desk.flex());
        body.addView(layout,desk.fill());
        refreshChart();
    }

    private void refreshChart() {
        String line=METRICS[metric];
        if (latest!=null) {
            switch(metric) {
                case 0: line+="   "+(Float.isNaN(cpu)?"Waiting for root CPU samples":percent(cpu));break;
                case 1: line+="   "+memory(latest.memory-latest.available)+" / "+memory(latest.memory);break;
                case 2: line+="   "+memory(latest.free)+" free / "+memory(latest.storage);break;
                default: line+="   "+(Float.isNaN(network)?"Waiting for network samples":memory((long)network)+"/s total");
            }
        }
        metricText.setText(line);
        chart.invalidate();
    }

    private static float usage(long total,long free) {return total>0?100f*(total-free)/total:Float.NaN;}
    private static String percent(float amount) {return String.format(Locale.ROOT,"%.1f%%",amount);}
    private static String memory(long bytes) {
        if(bytes<0)return "—";
        if(bytes>=1073741824L)return String.format(Locale.ROOT,"%.1f GiB",bytes/1073741824d);
        if(bytes>=1048576L)return String.format(Locale.ROOT,"%.1f MiB",bytes/1048576d);
        return String.format(Locale.ROOT,"%.0f KiB",bytes/1024d);
    }

    private final class Chart extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Chart(){super(desk.c);}
        @Override protected void onDraw(Canvas canvas) {
            float w=getWidth(),h=getHeight();
            canvas.drawColor(0xff241f23);
            paint.setColor(0xff483941);
            paint.setStrokeWidth(1);
            for(int i=0;i<=10;i++) canvas.drawLine(w*i/10,0,w*i/10,h,paint);
            for(int i=0;i<=5;i++) canvas.drawLine(0,h*i/5,w,h*i/5,paint);
            float max=metric==3?1024:100;
            if(metric==3)for(float[] point:history)if(Float.isFinite(point[metric]))max=Math.max(max,point[metric]);
            paint.setColor(0xffef647f);
            paint.setStrokeWidth(desk.dp(2));
            int index=30-history.size();
            float x0=0,y0=0;
            boolean previous=false;
            for(float[] point:history){
                float x=w*index++/29;
                float value=point[metric];
                if(!Float.isFinite(value)){previous=false;continue;}
                float y=h*(1-Math.min(max,Math.max(0,value))/max);
                if(previous)canvas.drawLine(x0,y0,x,y,paint);
                else canvas.drawCircle(x,y,desk.dp(2),paint);
                x0=x;y0=y;previous=true;
            }
        }
    }
}
