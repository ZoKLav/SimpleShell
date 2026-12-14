package com.zoeykl.simpleshell;

import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;

final class Programs extends LinearLayout {
    final Desk desk;
    final EditText search;
    final LinearLayout rows;
    final ScrollView programScroll;
    final TextView toggle;
    final ArrayList<Program> visible = new ArrayList<>();
    final Map<Program, String> names = new IdentityHashMap<>();
    boolean allPrograms;

    Programs(Desk desk) {
        super(desk.c);
        this.desk = desk;
        allPrograms=desk.h.p.getBoolean("startAll",false);
        setOrientation(HORIZONTAL);
        LinearLayout programs = desk.row(true);
        programs.setBackground(new Glass(Glass.WELL, desk.dp(5)));
        programs.setPadding(desk.dp(5), desk.dp(5), desk.dp(5), desk.dp(5));
        addView(programs, desk.flex());

        rows = desk.row(true);
        programScroll = desk.scroll(rows);
        programScroll.setFillViewport(true);
        programs.addView(programScroll, desk.fill());

        toggle = desk.button("All programs  ›", () -> {
            allPrograms = !allPrograms;
            filter();
        });
        programs.addView(toggle, -1, desk.dp(40));

        search = new EditText(desk.c);
        search.setSingleLine();
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setTextSize(14);
        search.setTextColor(desk.ink);
        search.setHintTextColor(0xffbdb9bd);
        search.setHint("Search programs");
        search.setPadding(desk.dp(9), 0, desk.dp(6), 0);
        search.setBackground(new Glass(Glass.ROW, desk.dp(4)));
        programs.addView(search, -1, desk.dp(40));
        search.setOnEditorActionListener((v, id, event) -> {
            if (event != null && event.getAction() != KeyEvent.ACTION_UP) return true;
            if (!visible.isEmpty()) activate(visible.get(0), "search");
            return true;
        });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable value) { filter(); }
        });

        LinearLayout shortcuts = desk.row(true);
        shortcuts.setPadding(desk.dp(8), desk.dp(9), desk.dp(3), desk.dp(4));
        addView(shortcuts, Math.min(desk.dp(168), desk.getWidth() * 36 / 100), -1);
        ImageView emblem = new ImageView(desk.c);
        emblem.setImageDrawable(desk.h.getApplicationInfo().loadIcon(desk.h.getPackageManager()));
        emblem.setContentDescription("SimpleShell");
        LinearLayout.LayoutParams iconBox = new LinearLayout.LayoutParams(desk.dp(50), desk.dp(50));
        iconBox.gravity = Gravity.CENTER_HORIZONTAL;
        shortcuts.addView(emblem, iconBox);

        LinearLayout links = desk.row(true);
        shortcuts.addView(desk.scroll(links), desk.fill());
        link(links, "SimpleFiles", desk::files);
        link(links, "SimpleGallery", () -> GalleryBrowser.open(desk));
        link(links, "SimpleEditor", () -> GalleryPane.pick(desk));
        link(links, "SimplePlayer", () -> PlayerPane.open(desk));
        link(links, "Clipboard", () -> desk.h.clipboard.show(desk));
        link(links, "Browser", () -> BrowserPane.open(desk));
        link(links, "Documents", () -> Explorer.openPlace(desk, "Documents"));
        link(links, "Downloads", () -> Explorer.openPlace(desk, "Download"));
        link(links, "Pictures", () -> Explorer.openPlace(desk, "Pictures"));
        link(links, "Control Panel", desk::settings);
        link(links, "Task Manager", () -> TaskWindow.open(desk));
        link(links, "Notepad", () -> Notepad.open(desk));
        link(links, "Calculator", () -> Accessories.calculator(desk));
        link(links, "Run…", () -> Accessories.run(desk));
        link(links, "Widgets", () -> { desk.dismissMenu(); desk.h.pick(); });
        link(links, "Android settings", desk::launchAndroidSettings);
        TextView close = desk.center("Close shell", desk.h::finish);
        close.setBackground(new Glass(Glass.ROW, desk.dp(5)));
        shortcuts.addView(close, -1, desk.dp(40));

        setFocusableInTouchMode(true);
        filter();
    }

    private void link(LinearLayout parent, String title, Runnable action) {
        TextView item=ControlChrome.button(desk,title,action);
        item.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams placement=new LinearLayout.LayoutParams(-1,-2);
        placement.bottomMargin=desk.dp(4);
        parent.addView(item,placement);
    }

    private void activate(Program entry, String source) {
        desk.h.log("Start", source + " activated " + desk.name(entry).flattenToShortString());
        desk.launch(entry);
    }

    private void addProgram(Program entry) {
        String title = names.computeIfAbsent(entry, desk::title);
        LinearLayout row=desk.row(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setContentDescription(title);
        row.setTooltipText(title);
        row.setPadding(desk.dp(4),0,desk.dp(6),0);
        ControlChrome.background(desk,row,Glass.ROW,false);
        boolean compact=desk.h.p.getBoolean("compactStart",false);
        int rowHeight=compact?35:48;
        int cell=rowHeight-4;
        row.addView(new LauncherIcon(desk,desk.icon(entry),4),desk.dp(cell),desk.dp(cell));
        TextView label=desk.label(title,14);
        label.setSingleLine();
        label.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(label,desk.flex());
        row.setOnClickListener(view->activate(entry,"Program row"));
        row.setOnLongClickListener(view->{desk.options(entry,view);return true;});
        row.setOnContextClickListener(view->{desk.options(entry,view);return true;});
        LinearLayout.LayoutParams placement=new LinearLayout.LayoutParams(-1,desk.dp(rowHeight));
        placement.bottomMargin=desk.dp(3);
        rows.addView(row,placement);
        visible.add(entry);
    }

    void filter() {
        String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        visible.clear();
        rows.removeAllViews();
        boolean browsing = query.isEmpty() && !allPrograms;
        Set<String> hidden=desk.h.p.getStringSet("hiddenPrograms",Collections.emptySet());
        ArrayList<Program> available=new ArrayList<>();
        for(Program app:desk.h.apps)if(!hidden.contains(app.key))available.add(app);
        toggle.setVisibility(query.isEmpty() ? VISIBLE : GONE);
        toggle.setText(allPrograms ? "‹  Back" : "All programs  ›");

        if (browsing) {
            List<String> recents = Arrays.asList(desk.h.p.getString("recent", "").split(","));
            ArrayList<Program> pinned = new ArrayList<>();
            ArrayList<Program> recent = new ArrayList<>();
            for (Program entry : available) {
                if (desk.has("pins", entry)) pinned.add(entry);
                else if (desk.h.p.getBoolean("showRecents",true)&&recents.contains(entry.key)) recent.add(entry);
            }
            recent.sort(Comparator.comparingInt(e -> recents.indexOf(e.key)));
            if (!pinned.isEmpty()) {
                section("Pinned");
                for (Program entry : pinned) addProgram(entry);
            }
            if (!recent.isEmpty()) {
                section("Recent");
                for (Program entry : recent) addProgram(entry);
            }
            if (visible.isEmpty()) {
                for (int i = 0; i < Math.min(9, available.size()); i++) addProgram(available.get(i));
            }
        } else {
            if (!query.isEmpty()) section("Search results");
            for (Program entry : available) {
                String title = names.computeIfAbsent(entry, desk::title);
                if ((title + " " + entry.packageName()).toLowerCase(Locale.ROOT).contains(query)) addProgram(entry);
            }
        }
        if (visible.isEmpty()) rows.addView(desk.label(query.isEmpty() ? "No programs available" : "No matching programs", 14));
        programScroll.scrollTo(0, 0);
    }

    private void section(String title) {
        TextView label = desk.label(title, 12);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextColor(Glass.tint(0xffffa5b2));
        rows.addView(label, -1, desk.dp(26));
    }
}
