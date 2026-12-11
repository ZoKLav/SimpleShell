package com.zoeykl.simpleshell;

import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import java.util.function.IntConsumer;

final class TabStrip extends LinearLayout {
    private final Desk desk;
    private final HorizontalScrollView scroll;
    private final LinearLayout tabs;
    private final TextView create;

    TabStrip(Desk desk, String description, Runnable onNew) {
        super(desk.c);
        this.desk=desk;
        setGravity(Gravity.CENTER_VERTICAL);
        setBackgroundColor(0xff2c252a);
        tabs=desk.row(false);
        scroll=new HorizontalScrollView(desk.c);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(tabs,-2,-1);
        addView(scroll,desk.flex());
        create=desk.center("+",onNew);
        create.setContentDescription(description);
        create.setTooltipText(description);
        addView(create,desk.dp(39),-1);
    }

    void show(List<String> titles,int active,IntConsumer select,IntConsumer close) {
        tabs.removeAllViews();
        View visible=null;
        for(int i=0;i<titles.size();i++){
            int index=i;
            boolean current=i==active;
            LinearLayout front=desk.row(false);
            front.setGravity(Gravity.CENTER_VERTICAL);
            front.setBackground(new Glass(current?Glass.SELECT:Glass.BAR,desk.dp(5)));
            LayoutParams size=new LayoutParams(desk.dp(157),-1);
            size.setMargins(desk.dp(3),desk.dp(3),0,0);
            tabs.addView(front,size);
            TextView name=desk.button(titles.get(i),()->select.accept(index));
            name.setTooltipText(titles.get(i));
            name.setSelected(current);
            front.addView(name,desk.flex());
            if(titles.size()>1){
                TextView x=desk.center("×",()->close.accept(index));
                x.setContentDescription("Close "+titles.get(i)+" tab");
                front.addView(x,desk.dp(31),-1);
            }
            if(current)visible=front;
        }
        if(visible!=null){
            View activeView=visible;
            scroll.post(()->{
                if(activeView.getParent()!=tabs)return;
                int x=scroll.getScrollX();
                if(activeView.getLeft()<x)scroll.smoothScrollTo(activeView.getLeft(),0);
                else if(activeView.getRight()>x+scroll.getWidth())
                    scroll.smoothScrollTo(activeView.getRight()-scroll.getWidth(),0);
            });
        }
    }
}
