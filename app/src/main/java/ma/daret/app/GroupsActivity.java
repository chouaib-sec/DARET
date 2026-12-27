package ma.daret.app;

import android.os.Bundle;

public class GroupsActivity extends ScreenActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requireSession()) return;
        shell("Mes groupes", false, 1);
    }
    @Override protected void onResume() {
        super.onResume();
        if (body == null) return;
        clearContent();
        heading("Mes groupes.", "Vos cercles d’épargne.");
        groupCards(db.groups(userId), false);
        action("Créer un groupe", true, () -> open(CreateGroupActivity.class));
        action("Rejoindre un groupe", false, () -> open(JoinGroupActivity.class));
    }
    @Override protected void onRowSelected(long id) { openGroup(GroupDetailActivity.class, id); }
}
