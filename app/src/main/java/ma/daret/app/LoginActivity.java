package ma.daret.app;

import android.os.Bundle;
import android.text.InputType;
import android.util.Patterns;
import android.widget.*;

public class LoginActivity extends ScreenActivity {
    private EditText email, password;
    private ImageButton toggle;
    private boolean visible;
    private BiometricLogin biometric;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (userId > 0) { signIn(userId); return; }
        setContentView(R.layout.activity_login);
        email = findViewById(R.id.email); password = findViewById(R.id.password); toggle = findViewById(R.id.toggle_password);
        visible = state != null && state.getBoolean("visible");
        updateVisibility();
        toggle.setOnClickListener(v -> { visible = !visible; updateVisibility(); });
        findViewById(R.id.login_button).setOnClickListener(v -> login());
        findViewById(R.id.register_link).setOnClickListener(v -> open(RegisterActivity.class));
        biometric = new BiometricLogin(this, this::message);
        findViewById(R.id.biometric_button).setOnClickListener(v -> biometric.login(email.getText().toString(), id -> {
            try (android.database.Cursor c = db.user(id)) {
                if (c.moveToFirst()) signIn(id); else { biometric.disable(); message("Compte introuvable."); }
            }
        }));
        findViewById(R.id.demo_button).setOnClickListener(v -> authWork(DaretDatabase::ensureDemo, this::signIn));
        password.setOnEditorActionListener((view, action, event) -> {
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) { login(); return true; }
            return false;
        });
    }
    private void updateVisibility() {
        int cursor = password.getSelectionEnd();
        password.setInputType(InputType.TYPE_CLASS_TEXT | (visible ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD));
        if (cursor >= 0) password.setSelection(Math.min(cursor, password.length()));
        toggle.setContentDescription(getString(visible ? R.string.hide_password : R.string.show_password));
    }
    private void login() {
        String address = email.getText().toString().trim(), pass = password.getText().toString();
        if (!Patterns.EMAIL_ADDRESS.matcher(address).matches()) { email.setError(getString(R.string.invalid_email)); return; }
        if (pass.isEmpty()) { password.setError(getString(R.string.invalid_password)); return; }
        authWork(database -> database.authenticate(address, pass), id -> {
            if (id > 0) signIn(id); else password.setError("Identifiants incorrects.");
        });
    }
    @Override protected void onSaveInstanceState(Bundle out) { out.putBoolean("visible", visible); super.onSaveInstanceState(out); }
    @Override protected void onDestroy() { if (biometric != null) biometric.cancel(); super.onDestroy(); }
}
