package ma.daret.app;

import android.database.Cursor;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.Button;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.net.Uri;

public class ProfileActivity extends ScreenActivity {
    private static final int NOTIFICATION_PERMISSION = 71;
    private BiometricLogin biometric;
    private Button biometricButton, reminderButton;
    private boolean testAfterPermission;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requireSession()) return;
        shell("Mon profil", false, 2);
        String name, email, phone;
        try (Cursor c = db.user(userId)) {
            if (!c.moveToFirst()) { signOut(); return; }
            name = c.getString(c.getColumnIndexOrThrow("name"));
            email = c.getString(c.getColumnIndexOrThrow("email"));
            phone = c.getString(c.getColumnIndexOrThrow("phone"));
        }
        heading(name + ".", email);
        form(R.layout.form_profile);
        ((EditText)findViewById(R.id.profile_name)).setText(name);
        ((EditText)findViewById(R.id.profile_phone)).setText(phone);
        add(text("Le numéro est visible par les membres lorsque vous organisez un groupe.", 13, R.color.daret_muted, false), 10);
        action("Enregistrer le profil", true, () -> {
            try { db.updateProfile(userId, field(R.id.profile_name), field(R.id.profile_phone)); message("Profil enregistré."); }
            catch (IllegalArgumentException e) { message(e.getMessage()); }
        });
        section("Sécurité");
        biometric = new BiometricLogin(this, this::message);
        biometricButton = action("Activer la connexion biométrique", false, () -> {
            if (biometric.enrolled(userId)) {
                alert("Désactiver la biométrie ?", "Le mot de passe restera disponible.", () -> {
                    biometric.disable(); updateFeatureLabels(); message("Biométrie désactivée.");
                });
            } else biometric.enable(userId, email, () -> { updateFeatureLabels(); message("Biométrie activée."); });
        });
        section("Notifications");
        reminderButton = action("Activer les rappels", false, () -> {
            if (Reminders.enabled(this, userId) && Reminders.permitted(this)) {
                Reminders.setEnabled(this, userId, false); updateFeatureLabels(); message("Rappels désactivés.");
            } else enableReminders(false);
        });
        action("Tester une notification", false, () -> {
            if (Reminders.enabled(this, userId) && Reminders.permitted(this))
                Reminders.show(this, "Notification de test DARET", "Les notifications sont activées.");
            else enableReminders(true);
        });
        updateFeatureLabels();
        action("Se déconnecter", false, this::signOut);
    }
    private void updateFeatureLabels() {
        if (biometricButton != null) biometricButton.setText(biometric.enrolled(userId)
                ? "Désactiver la connexion biométrique" : "Activer la connexion biométrique");
        if (reminderButton != null) reminderButton.setText(Reminders.enabled(this, userId) && Reminders.permitted(this)
                ? "Désactiver les rappels" : "Activer les rappels");
    }
    private void enableReminders(boolean test) {
        testAfterPermission = test;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION); return;
        }
        finishEnableReminders();
    }
    private void finishEnableReminders() {
        if (!Reminders.permitted(this)) {
            new android.app.AlertDialog.Builder(this).setTitle("Notifications bloquées")
                    .setMessage("Autorisez les notifications dans les paramètres Android.")
                    .setPositiveButton("Paramètres", (d,w) -> startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())))
                    .setNegativeButton("Annuler", null).show();
            return;
        }
        Reminders.setEnabled(this, userId, true); updateFeatureLabels();
        if (testAfterPermission) Reminders.show(this, "Notification de test DARET", "Les notifications sont activées.");
        else message("Rappels quotidiens activés.");
        testAfterPermission = false;
    }
    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == NOTIFICATION_PERMISSION) finishEnableReminders();
    }
    @Override protected void onResume() { super.onResume(); updateFeatureLabels(); }
    @Override protected void onDestroy() { if (biometric != null) biometric.cancel(); super.onDestroy(); }
}
