package ma.daret.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.PopupMenu;

public class GroupDetailActivity extends ScreenActivity {
    private long group, owner;
    private String code, phone, name;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requireSession()) return;
        group = groupId();
        if (!db.isMember(group, userId)) { message("Accès au groupe refusé."); finish(); return; }
        shell("Détails du groupe", true, -1);
    }
    @Override protected void onResume() {
        super.onResume();
        if (body == null) return;
        clearContent();
        try (Cursor c = db.group(group)) {
            if (!c.moveToFirst()) { finish(); return; }
            name = c.getString(c.getColumnIndexOrThrow("name")); code = c.getString(c.getColumnIndexOrThrow("invite_code"));
            phone = c.getString(c.getColumnIndexOrThrow("owner_phone")); owner = c.getLong(c.getColumnIndexOrThrow("owner_id"));
            int capacity = c.getInt(c.getColumnIndexOrThrow("capacity"));
            long amount = c.getLong(c.getColumnIndexOrThrow("amount"));
            android.widget.LinearLayout identity = horizontal();
            android.widget.ImageView emblem = new android.widget.ImageView(this);
            emblem.setImageResource(R.drawable.ic_daret);
            identity.addView(emblem, new android.widget.LinearLayout.LayoutParams(dp(66), dp(66)));
            android.widget.LinearLayout labels = vertical();
            labels.addView(text(name, 27, R.color.daret_text, true));
            labels.addView(text("Créé par " + c.getString(c.getColumnIndexOrThrow("owner_name")), 14, R.color.daret_muted, false));
            android.widget.LinearLayout.LayoutParams bp = new android.widget.LinearLayout.LayoutParams(-2, -2);
            bp.topMargin = dp(5);
            boolean full;
            try (Cursor members = db.members(group)) { full = members.getCount() == capacity; }
            labels.addView(badge(full ? "Actif" : "En attente", full), bp);
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(0, -2, 1);
            lp.setMarginStart(dp(12)); identity.addView(labels, lp);
            add(identity, 4);
            financialCard("VERSEMENT DU GROUPE", money(Math.multiplyExact(amount, capacity)),
                    money(amount) + " par membre · " + capacity + " membres");
            action("Inviter par lien", true, this::share);
            action("Afficher le QR code", false, this::showQr);
            action("Appeler l’organisateur", false, this::dial);
            action("Contributions", false, () -> openGroup(ContributionActivity.class, group));
            action("Rotation des versements", false, () -> openGroup(PayoutActivity.class, group));
            section("Membres"); list(db.members(group));
            if (owner == userId) {
                android.widget.Button options = action("Options du groupe", false, () -> {});
                options.setOnClickListener(v -> options(v));
            }
        }
    }
    private void share() {
        String link = "daret://join?code=" + Uri.encode(code);
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "Invitation DARET · " + name + "\n" + link + "\nCode : " + code);
        startActivity(Intent.createChooser(send, "Partager l’invitation"));
    }
    private void showQr() {
        android.widget.ImageView image = new android.widget.ImageView(this);
        image.setImageBitmap(InviteQr.bitmap(code));
        image.setContentDescription("QR d’invitation pour " + name + ", code " + code);
        int size = dp(250);
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        frame.setPadding(dp(16), dp(12), dp(16), dp(12));
        frame.addView(image, new android.widget.FrameLayout.LayoutParams(size, size, android.view.Gravity.CENTER));
        new android.app.AlertDialog.Builder(this).setTitle("Invitation · " + name).setView(frame)
                .setMessage("Code : " + code).setPositiveButton("Partager", (d,w) -> share())
                .setNegativeButton("Fermer", null).show();
    }
    private void dial() {
        if (phone == null || phone.trim().isEmpty()) { message("L’organisateur n’a pas partagé de numéro."); return; }
        try { startActivity(new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null))); }
        catch (android.content.ActivityNotFoundException e) { message("Aucune application de téléphone disponible."); }
    }
    private void options(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add("Copier le code"); menu.getMenu().add("Modifier"); menu.getMenu().add("Supprimer");
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getTitle().toString()) {
                case "Copier le code":
                    ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Code DARET", code));
                    message("Code copié."); break;
                case "Modifier": openGroup(CreateGroupActivity.class, group); break;
                case "Supprimer":
                    alert("Supprimer le groupe ?", "Cette action est définitive.", () -> {
                        try { db.deleteGroup(group, userId); finish(); }
                        catch (IllegalArgumentException e) { message(e.getMessage()); }
                    }); break;
            }
            return true;
        });
        menu.show();
    }
}
