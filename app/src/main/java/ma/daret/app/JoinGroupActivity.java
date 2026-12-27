package ma.daret.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.EditText;
import android.Manifest;
import android.content.pm.PackageManager;

public class JoinGroupActivity extends ScreenActivity {
    private static final int CAMERA_PERMISSION = 70;
    private QrScannerDialog scanner;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String code = invitationCode(getIntent());
        if (userId <= 0) {
            if (code != null) getSharedPreferences("pending_invite", MODE_PRIVATE).edit().putString("code", code).apply();
            open(LoginActivity.class); finish(); return;
        }
        shell("Invitation", true, -1);
        hero(R.drawable.ic_daret);
        centeredHeading("Rejoindre un groupe.", "Saisissez le code ou collez\nle lien d’invitation.");
        form(R.layout.form_join_group);
        fieldIcon(R.id.invite_code, R.drawable.ic_link);
        if (code != null && state == null) ((EditText)findViewById(R.id.invite_code)).setText(code);
        action("Rejoindre le groupe", true, () -> {
            String input = field(R.id.invite_code);
            if (input.startsWith("daret://")) {
                String parsed = invitationCode(new Intent(Intent.ACTION_VIEW, Uri.parse(input)));
                if (parsed != null) input = parsed;
            }
            try {
                long group = db.joinGroup(userId, input);
                message("Vous avez rejoint le groupe."); openGroup(GroupDetailActivity.class, group); finish();
            } catch (IllegalArgumentException e) { message(e.getMessage()); }
        });
        android.widget.TextView separator = text("ou", 14, R.color.daret_muted, false);
        separator.setGravity(android.view.Gravity.CENTER); add(separator, 16);
        action("Scanner le QR code", false, this::requestScanner);
    }
    private void requestScanner() {
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) { showScanner(); return; }
        requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION);
    }
    private void showScanner() {
        scanner = new QrScannerDialog(this, code -> {
            if (findViewById(R.id.invite_code) != null) ((EditText)findViewById(R.id.invite_code)).setText(code);
            message("Code scanné. Confirmez pour rejoindre le groupe.");
        }, this::message);
        scanner.show();
    }
    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == CAMERA_PERMISSION) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) showScanner();
            else message("La caméra est nécessaire pour scanner. Vous pouvez saisir le code.");
        }
    }
    @Override protected void onPause() {
        if (scanner != null) { scanner.dismiss(); scanner = null; }
        super.onPause();
    }
    public static String invitationCode(Intent intent) {
        Uri uri = intent.getData();
        if (uri != null && "daret".equalsIgnoreCase(uri.getScheme()) && "join".equalsIgnoreCase(uri.getHost()))
            return uri.getQueryParameter("code");
        return null;
    }
}
