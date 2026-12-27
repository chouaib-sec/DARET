package ma.daret.app;

import android.os.Bundle;

public class ContributionActivity extends ScreenActivity {
    private long group;
    private int selected;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requireSession()) return;
        group = groupId();
        if (!db.isMember(group, userId)) { finish(); return; }
        if (state != null) selected = state.getInt("cycle");
        shell("Contributions", true, -1);
    }
    @Override protected void onResume() { super.onResume(); if (body != null) render(); }
    private void render() {
        clearContent();
        int current = db.currentCycle(group);
        selected = selected < 1 ? current : Math.min(selected, current);
        heading("Contributions.", "Consultez l’historique des cycles.");
        if (current == 0) { add(text("Le groupe n’a pas encore commencé.", 14, R.color.daret_muted, false), 12); return; }
        cyclePicker(current, selected, cycle -> { if (cycle != selected) { selected = cycle; render(); } });
        list(db.contributionStatus(group, selected));
        action("Enregistrer ma contribution", true, () ->
            alert("Enregistrer la contribution ?", "Confirmez que votre contribution de ce cycle a été effectuée en dehors de DARET.", () -> {
                try { db.recordContribution(group, userId, selected); message("Contribution enregistrée."); render(); }
                catch (IllegalArgumentException e) { message(e.getMessage()); }
            }));
        add(text("DARET conserve une confirmation locale. Aucun paiement n’est transféré.", 13, R.color.daret_muted, false), 14);
    }
    @Override protected void onSaveInstanceState(Bundle out) { out.putInt("cycle", selected); super.onSaveInstanceState(out); }
}
