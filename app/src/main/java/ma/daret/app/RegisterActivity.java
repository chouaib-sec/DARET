package ma.daret.app;

import android.os.Bundle;
import android.util.Patterns;

public class RegisterActivity extends ScreenActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        shell("Inscription", true, -1);
        heading("Créer un compte.", "Rejoignez votre communauté DARET.");
        form(R.layout.form_register);
        action("Créer mon compte", true, this::register);
    }
    private void register() {
        String name = field(R.id.reg_name), email = field(R.id.reg_email), phone = field(R.id.reg_phone);
        String pass = ((android.widget.EditText)findViewById(R.id.reg_password)).getText().toString();
        String confirm = ((android.widget.EditText)findViewById(R.id.reg_confirm)).getText().toString();
        if (name.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches() || email.toLowerCase(java.util.Locale.ROOT).endsWith("@daret.local")) {
            message("Saisissez un nom et une adresse e-mail valide."); return;
        }
        if (pass.length() < 8 || !pass.equals(confirm)) { message("Vérifiez le mot de passe et sa confirmation."); return; }
        authWork(database -> database.register(name, email, pass, phone), this::signIn);
    }
}
