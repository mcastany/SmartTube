package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.liskovsoft.smartyoutubetv2.common.R;
import java.util.ArrayList;
import java.util.List;

/** Edit a copy so Back and Cancel never mutate the original list. */
public final class OrderEditor<T> extends RecyclerView.Adapter<OrderEditor.Holder> {
    public interface Label<T> { String text(T item); }
    public interface Save<T> { void accept(List<T> items); }
    private final List<T> draft;
    private final Label<T> label;
    private final boolean removable;
    private final ItemTouchHelper drag;
    private final Button undo;
    private T removed;
    private int removedAt;

    public OrderEditor(Activity host, List<T> original, Label<T> label, boolean removable) {
        this.label = label;
        this.removable = removable;
        draft = new ArrayList<>(original);
        undo = new Button(host);
        undo.setVisibility(View.GONE);
        undo.setText(R.string.pad_undo);
        undo.setOnClickListener(v -> {
            int at = Math.min(removedAt, draft.size());
            draft.add(at, removed);
            notifyItemInserted(at);
            notifyItemRangeChanged(0, draft.size());
            undo.setVisibility(View.GONE);
        });
        drag = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP | ItemTouchHelper.DOWN, removable ? ItemTouchHelper.START : 0) {
            @Override public boolean onMove(RecyclerView list, RecyclerView.ViewHolder from, RecyclerView.ViewHolder to) {
                return move(from.getAdapterPosition(), to.getAdapterPosition());
            }
            @Override public void onSwiped(RecyclerView.ViewHolder item, int direction) { ((Holder) item).delete.performClick(); }
            @Override public void clearView(RecyclerView list, RecyclerView.ViewHolder holder) {
                super.clearView(list, holder);
                list.post(() -> notifyItemRangeChanged(0, draft.size()));
            }
        });
    }

    private boolean move(int a, int b) {
        if (a < 0 || b < 0 || b >= draft.size() || a >= draft.size()) return false;
        draft.add(b, draft.remove(a));
        notifyItemMoved(a, b);
        return true;
    }

    public void show(Activity host, int title, Save<T> save, Runnable reset) {
        LinearLayout panel = new LinearLayout(host);
        panel.setOrientation(LinearLayout.VERTICAL);
        RecyclerView list = new RecyclerView(host);
        list.setLayoutManager(new LinearLayoutManager(host));
        list.setAdapter(this);
        drag.attachToRecyclerView(list);
        panel.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        panel.addView(undo);
        AlertDialog.Builder builder = new AlertDialog.Builder(host).setTitle(title).setView(panel)
                .setPositiveButton(R.string.pad_save, (d,i) -> save.accept(draft))
                .setNegativeButton(android.R.string.cancel, null);
        if (reset != null) builder.setNeutralButton(R.string.tablet_reset, (d,i) -> reset.run());
        builder.show();
    }

    @Override public int getItemCount() { return draft.size(); }
    @Override public Holder onCreateViewHolder(ViewGroup parent, int type) {
        LinearLayout row = new LinearLayout(parent.getContext());
        row.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
        row.setGravity(Gravity.CENTER_VERTICAL);
        Holder h = new Holder(row);
        h.handle.setOnTouchListener((v,e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) drag.startDrag(h);
            return false;
        });
        h.up.setOnClickListener(v -> step(h, -1));
        h.down.setOnClickListener(v -> step(h, 1));
        h.delete.setVisibility(removable ? View.VISIBLE : View.GONE);
        h.delete.setOnClickListener(v -> {
            int at = h.getAdapterPosition();
            if (at < 0) return;
            removedAt = at;
            removed = draft.remove(at);
            notifyItemRemoved(at);
            notifyItemRangeChanged(0, draft.size());
            undo.setVisibility(View.VISIBLE);
        });
        return h;
    }

    private void step(Holder h, int delta) {
        int at = h.getAdapterPosition();
        if (move(at, at + delta)) notifyItemRangeChanged(Math.min(at, at + delta), 2);
    }

    @Override public void onBindViewHolder(Holder h, int pos) {
        String name = label.text(draft.get(pos));
        h.name.setText(name);
        h.up.setEnabled(pos > 0);
        h.down.setEnabled(pos + 1 < draft.size());
        for (TextView action : new TextView[]{h.handle,h.up,h.down,h.delete}) {
            action.setContentDescription(action.getContext().getString((Integer) action.getTag(), name));
            action.setAlpha(action.isEnabled() ? 1f : .3f);
        }
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView name, handle, up, down, delete;
        Holder(LinearLayout row) {
            super(row);
            handle = button(row, "☰", R.string.pad_drag);
            name = new TextView(row.getContext());
            name.setTextSize(15);
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setTextColor(Color.WHITE);
            row.addView(name, new LinearLayout.LayoutParams(0,-2,1));
            up = button(row, "↑", R.string.pad_up);
            down = button(row, "↓", R.string.pad_down);
            delete = button(row, "×", R.string.pad_remove);
        }
        private TextView button(LinearLayout row, String text, int label) {
            Button b = new Button(row.getContext(), null, android.R.attr.borderlessButtonStyle);
            b.setTag(label);
            b.setText(text);
            b.setTextSize(20);
            b.setPadding(0,0,0,0);
            b.setTextColor(0xffff968e);
            int size = Math.round(48 * row.getResources().getDisplayMetrics().density);
            row.addView(b, size, size);
            return b;
        }
    }
}
