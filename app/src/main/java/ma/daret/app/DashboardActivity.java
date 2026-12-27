package ma.daret.app;

import android.database.Cursor;
import android.os.Bundle;

public class DashboardActivity extends ScreenActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requireSession()) return;
        shell("DARET  ·  دارت", false, 0);
    }
    @Override protected void onResume() {
        super.onResume();
        if (body == null) return;
        Reminders.sync(this);
        clearContent();
        String name = "";
        try (Cursor c = db.user(userId)) { if (c.moveToFirst()) name = c.getString(c.getColumnIndexOrThrow("name")).split(" ")[0]; }
        heading("Salam, " + name + ".", "Voici votre aperçu du jour.");
        int groupCount;
        try (Cursor groups = db.groups(userId)) { groupCount = groups.getCount(); }
        android.widget.LinearLayout savings = financialCard("ÉPARGNE TOTALE", money(db.totalContributions(userId)),
                "Total des contributions · " + groupCount + " groupe(s)");
        if (groupCount == 1) {
            try (Cursor groups = db.groups(userId)) {
                if (groups.moveToFirst()) {
                    progress(savings, db.currentCycle(groups.getLong(groups.getColumnIndexOrThrow("_id"))),
                            groups.getInt(groups.getColumnIndexOrThrow("capacity")));
                }
            }
        }
        section("Rappels");
        boolean reminder = false;
        try (Cursor groups = db.groups(userId)) {
            while (groups.moveToNext()) {
                long id = groups.getLong(groups.getColumnIndexOrThrow("_id"));
                int cycle = db.currentCycle(id);
                if (cycle == 0) continue;
                try (Cursor c = db.contributionStatus(id, cycle)) {
                    while (c.moveToNext()) {
                        if (c.getLong(c.getColumnIndexOrThrow("user_id")) == userId && c.isNull(c.getColumnIndexOrThrow("contribution_id"))) {
                            android.widget.LinearLayout reminderCard = card("Contribution à enregistrer",
                                    groups.getString(groups.getColumnIndexOrThrow("title")) + " · Cycle " + cycle);
                            reminderCard.setOnClickListener(v -> openGroup(ContributionActivity.class, id));
                            reminder = true; break;
                        }
                    }
                }
            }
        }
        if (!reminder) add(text("Aucun rappel en attente.", 14, R.color.daret_muted, false), 10);
        section("Mes groupes");
        groupCards(db.groups(userId), true);
        action("Voir mes groupes", false, () -> open(GroupsActivity.class));
    }
    @Override protected void onRowSelected(long id) { openGroup(GroupDetailActivity.class, id); }
}
