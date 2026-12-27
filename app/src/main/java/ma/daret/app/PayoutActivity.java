package ma.daret.app;

import android.os.Bundle;

public class PayoutActivity extends ScreenActivity {
    private long group;
    private int selected;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requireSession()) return;
        group = groupId();
        if (!db.isMember(group, userId)) { finish(); return; }
        if (state != null) selected = state.getInt("cycle");
        shell("Versements", true, -1);
    }
    @Override protected void onResume() { super.onResume(); if (body != null) render(); }
    private void render() {
        clearContent();
        int current = db.currentCycle(group);
        selected = selected < 1 ? current : Math.min(selected, current);
        heading("Rotation.", "Ordre des bénéficiaires par tour.");
        list(db.payouts(group));
        if (current == 0) return;
        section("Confirmer un cycle");
        cyclePicker(current, selected, cycle -> { if (cycle != selected) { selected = cycle; render(); } });
        action("Confirmer le versement du cycle", true, () ->
            alert("Confirmer le versement ?", "Confirmez que le versement de ce cycle a été effectué en dehors de DARET.", () -> {
                try {
                    db.confirmPayout(group, userId, selected); message("Versement confirmé.");
                    Reminders.show(this, "Versement confirmé", "Le versement du cycle " + selected + " a été enregistré.");
                    render();
                }
                catch (IllegalArgumentException e) { message(e.getMessage()); }
            }));
    }
    @Override protected void onSaveInstanceState(Bundle out) { out.putInt("cycle", selected); super.onSaveInstanceState(out); }
}
