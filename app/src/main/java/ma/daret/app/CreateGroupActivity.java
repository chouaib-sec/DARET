package ma.daret.app;

import android.app.DatePickerDialog;
import android.database.Cursor;
import android.os.Bundle;
import android.widget.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class CreateGroupActivity extends ScreenActivity {
    private LocalDate date;
    private long editing;
    private Spinner frequency;
    private Button dateButton;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requireSession()) return;
        editing = groupId();
        date = state == null ? LocalDate.now() : LocalDate.parse(state.getString("date", LocalDate.now().toString()));
        shell(editing > 0 ? "Modifier le groupe" : "Nouveau groupe", true, -1);
        heading(editing > 0 ? "Modifier le groupe." : "Créer un groupe.", "Définissez les règles du cercle.");
        form(R.layout.form_create_group);
        fieldIcon(R.id.group_name, R.drawable.ic_people);
        fieldIcon(R.id.group_amount, R.drawable.ic_wallet);
        fieldIcon(R.id.group_capacity, R.drawable.ic_people);
        frequency = findViewById(R.id.group_frequency);
        ArrayAdapter<String> choices = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, new String[]{"Mensuelle", "Hebdomadaire"});
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        frequency.setAdapter(choices);
        dateButton = findViewById(R.id.group_date);
        fieldIcon(R.id.group_date, R.drawable.ic_calendar);
        updateDate();
        dateButton.setOnClickListener(v -> new DatePickerDialog(this, (picker, year, month, day) -> {
            date = LocalDate.of(year, month + 1, day); updateDate();
        }, date.getYear(), date.getMonthValue()-1, date.getDayOfMonth()).show());
        if (editing > 0) {
            if (!db.isMember(editing, userId)) { finish(); return; }
            try (Cursor c = db.group(editing)) {
                if (c.moveToFirst()) {
                    setText(R.id.group_name, c.getString(c.getColumnIndexOrThrow("name")));
                    setText(R.id.group_amount, BigDecimal.valueOf(c.getLong(c.getColumnIndexOrThrow("amount")),2).toPlainString());
                    setText(R.id.group_capacity, c.getString(c.getColumnIndexOrThrow("capacity")));
                    frequency.setSelection("MONTHLY".equals(c.getString(c.getColumnIndexOrThrow("frequency"))) ? 0 : 1);
                    if (state == null) date = LocalDate.parse(c.getString(c.getColumnIndexOrThrow("start_date")));
                    updateDate();
                }
            }
        }
        action(editing > 0 ? "Enregistrer les modifications" : "Créer le groupe", true, this::save);
    }
    private void setText(int id, String s) { ((EditText)findViewById(id)).setText(s); }
    private void updateDate() { dateButton.setText(date.format(DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.FRENCH))); }
    private void save() {
        try {
            String name = field(R.id.group_name);
            long amount = new BigDecimal(field(R.id.group_amount).replace(',', '.')).movePointRight(2).longValueExact();
            int capacity = Integer.parseInt(field(R.id.group_capacity));
            String freq = frequency.getSelectedItemPosition() == 0 ? "MONTHLY" : "WEEKLY";
            if (editing > 0) {
                db.updateGroup(editing, userId, name, amount, freq, capacity, date);
                message("Groupe modifié."); finish();
            } else {
                long id = db.createGroup(userId, name, amount, freq, capacity, date);
                message("Groupe créé."); openGroup(GroupDetailActivity.class, id); finish();
            }
        } catch (NumberFormatException | ArithmeticException e) { message("Vérifiez le montant et le nombre de membres."); }
        catch (IllegalArgumentException e) { message(e.getMessage()); }
    }
    @Override protected void onSaveInstanceState(Bundle out) { if (date != null) out.putString("date", date.toString()); super.onSaveInstanceState(out); }
}
