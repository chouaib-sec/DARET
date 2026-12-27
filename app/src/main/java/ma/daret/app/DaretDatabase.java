package ma.daret.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Base64;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.Locale;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Local DARET data. Amounts are stored as integer centimes (MAD × 100). */
public class DaretDatabase extends SQLiteOpenHelper {
    private static final String DB = "daret.db";
    private static final int VERSION = 1;
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom random = new SecureRandom();

    public DaretDatabase(Context context) { super(context.getApplicationContext(), DB, null, VERSION); }

    @Override public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE users (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, email TEXT NOT NULL UNIQUE COLLATE NOCASE, phone TEXT NOT NULL DEFAULT '', salt TEXT NOT NULL, password_hash TEXT NOT NULL)");
        db.execSQL("CREATE TABLE savings_groups (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, owner_id INTEGER NOT NULL REFERENCES users(_id), amount INTEGER NOT NULL CHECK(amount > 0), frequency TEXT NOT NULL CHECK(frequency IN ('WEEKLY','MONTHLY')), capacity INTEGER NOT NULL CHECK(capacity BETWEEN 2 AND 20), start_date TEXT NOT NULL, invite_code TEXT NOT NULL UNIQUE)");
        db.execSQL("CREATE TABLE members (_id INTEGER PRIMARY KEY AUTOINCREMENT, group_id INTEGER NOT NULL REFERENCES savings_groups(_id) ON DELETE CASCADE, user_id INTEGER NOT NULL REFERENCES users(_id), position INTEGER NOT NULL, UNIQUE(group_id,user_id), UNIQUE(group_id,position))");
        db.execSQL("CREATE TABLE contributions (_id INTEGER PRIMARY KEY AUTOINCREMENT, member_id INTEGER NOT NULL REFERENCES members(_id) ON DELETE CASCADE, cycle INTEGER NOT NULL CHECK(cycle > 0), recorded_at TEXT NOT NULL, UNIQUE(member_id,cycle))");
        db.execSQL("CREATE TABLE payouts (_id INTEGER PRIMARY KEY AUTOINCREMENT, group_id INTEGER NOT NULL REFERENCES savings_groups(_id) ON DELETE CASCADE, cycle INTEGER NOT NULL CHECK(cycle > 0), confirmed_at TEXT NOT NULL, UNIQUE(group_id,cycle))");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Migration requise de " + oldVersion + " vers " + newVersion);
    }

    private static ContentValues values(Object... pairs) {
        ContentValues v = new ContentValues();
        for (int i = 0; i < pairs.length; i += 2) {
            String key = (String)pairs[i];
            Object value = pairs[i + 1];
            if (value instanceof Long) v.put(key, (Long)value);
            else if (value instanceof Integer) v.put(key, (Integer)value);
            else v.put(key, (String)value);
        }
        return v;
    }

    private byte[] hash(String password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 120000, 256);
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
        catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
        finally { spec.clearPassword(); }
    }

    private long insertUser(SQLiteDatabase db, String name, String email, String password, String phone) {
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        return db.insertOrThrow("users", null, values("name", name.trim(), "email", normalized,
                "phone", phone.trim(), "salt", Base64.encodeToString(salt, Base64.NO_WRAP),
                "password_hash", Base64.encodeToString(hash(password, salt), Base64.NO_WRAP)));
    }

    public long register(String name, String email, String password, String phone) {
        if (name.trim().isEmpty() || password.length() < 8) throw new IllegalArgumentException("Nom requis et mot de passe de 8 caractères minimum.");
        return insertUser(getWritableDatabase(), name, email, password, phone);
    }

    public long authenticate(String email, String password) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT _id,salt,password_hash FROM users WHERE email = ?", new String[]{email.trim()})) {
            if (!c.moveToFirst()) return -1;
            byte[] salt = Base64.decode(c.getString(1), Base64.NO_WRAP);
            byte[] expected = Base64.decode(c.getString(2), Base64.NO_WRAP);
            return MessageDigest.isEqual(expected, hash(password, salt)) ? c.getLong(0) : -1;
        }
    }

    public Cursor user(long id) {
        return getReadableDatabase().rawQuery("SELECT _id,name,email,phone FROM users WHERE _id=?", args(id));
    }

    public void updateProfile(long id, String name, String phone) {
        if (name.trim().isEmpty()) throw new IllegalArgumentException("Le nom est obligatoire.");
        getWritableDatabase().update("users", values("name", name.trim(), "phone", phone.trim()), "_id=?", args(id));
    }

    private static String[] args(long id) { return new String[]{String.valueOf(id)}; }

    private String newCode(SQLiteDatabase db) {
        while (true) {
            StringBuilder code = new StringBuilder();
            for (int i = 0; i < 8; i++) code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            try (Cursor c = db.rawQuery("SELECT 1 FROM savings_groups WHERE invite_code=?", new String[]{code.toString()})) {
                if (!c.moveToFirst()) return code.toString();
            }
        }
    }

    private long insertGroup(SQLiteDatabase db, long owner, String name, long amount, String frequency, int capacity, LocalDate start) {
        long id = db.insertOrThrow("savings_groups", null, values("name", name.trim(), "owner_id", owner,
                "amount", amount, "frequency", frequency, "capacity", capacity, "start_date", start.toString(), "invite_code", newCode(db)));
        db.insertOrThrow("members", null, values("group_id", id, "user_id", owner, "position", 1));
        return id;
    }

    public long createGroup(long owner, String name, long amount, String frequency, int capacity, LocalDate start) {
        if (name.trim().isEmpty() || amount <= 0 || amount > 10000000000L || capacity < 2 || capacity > 20 ||
                !(frequency.equals("WEEKLY") || frequency.equals("MONTHLY"))) throw new IllegalArgumentException("Vérifiez les règles du groupe.");
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            long id = insertGroup(db, owner, name, amount, frequency, capacity, start);
            db.setTransactionSuccessful();
            return id;
        } finally { db.endTransaction(); }
    }

    public long joinGroup(long user, String code) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            long group;
            int capacity;
            try (Cursor c = db.rawQuery("SELECT _id,capacity FROM savings_groups WHERE invite_code=?",
                    new String[]{code.trim().toUpperCase(Locale.ROOT)})) {
                if (!c.moveToFirst()) throw new IllegalArgumentException("Code d’invitation introuvable sur cet appareil.");
                group = c.getLong(0); capacity = c.getInt(1);
            }
            try (Cursor c = db.rawQuery("SELECT COUNT(*),MAX(position),SUM(CASE WHEN user_id=? THEN 1 ELSE 0 END) FROM members WHERE group_id=?", new String[]{""+user, ""+group})) {
                c.moveToFirst();
                if (c.getInt(2) > 0) throw new IllegalArgumentException("Vous êtes déjà membre de ce groupe.");
                if (c.getInt(0) >= capacity) throw new IllegalArgumentException("Ce groupe est complet.");
                db.insertOrThrow("members", null, values("group_id", group, "user_id", user, "position", c.getInt(1) + 1));
            }
            db.setTransactionSuccessful();
            return group;
        } finally { db.endTransaction(); }
    }

    public boolean isMember(long group, long user) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT 1 FROM members WHERE group_id=? AND user_id=?", new String[]{""+group, ""+user})) {
            return c.moveToFirst();
        }
    }

    private void requireEditable(SQLiteDatabase db, long group, long owner) {
        try (Cursor c = db.rawQuery("SELECT g.owner_id,(SELECT COUNT(*) FROM members WHERE group_id=g._id)," +
                "(SELECT COUNT(*) FROM contributions c JOIN members m ON m._id=c.member_id WHERE m.group_id=g._id) " +
                "FROM savings_groups g WHERE g._id=?", args(group))) {
            if (!c.moveToFirst() || c.getLong(0) != owner || c.getInt(1) != 1 || c.getInt(2) != 0)
                throw new IllegalArgumentException("Modification réservée à l’organisateur avant les premières adhésions ou contributions.");
        }
    }

    public void updateGroup(long group, long owner, String name, long amount, String frequency, int capacity, LocalDate start) {
        if (name.trim().isEmpty() || amount <= 0 || amount > 10000000000L || capacity < 2 || capacity > 20 ||
                !(frequency.equals("WEEKLY") || frequency.equals("MONTHLY"))) throw new IllegalArgumentException("Règles invalides.");
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            requireEditable(db, group, owner);
            db.update("savings_groups", values("name", name.trim(), "amount", amount, "frequency", frequency,
                    "capacity", capacity, "start_date", start.toString()), "_id=?", args(group));
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    public void deleteGroup(long group, long owner) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            requireEditable(db, group, owner);
            db.delete("savings_groups", "_id=?", args(group));
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    public Cursor groups(long user) {
        return getReadableDatabase().rawQuery(
            "SELECT g._id,g.name AS title, g.capacity, g.amount, g.frequency, g.invite_code, " +
            "(SELECT COUNT(*) FROM members m WHERE m.group_id=g._id) AS member_count, " +
            "(SELECT COUNT(*) FROM members m WHERE m.group_id=g._id)||' / '||g.capacity||' membres · '||CASE g.frequency WHEN 'MONTHLY' THEN 'Mensuel' ELSE 'Hebdomadaire' END AS subtitle " +
            "FROM savings_groups g JOIN members me ON me.group_id=g._id WHERE me.user_id=? ORDER BY g._id DESC", args(user));
    }

    public Cursor group(long id) {
        return getReadableDatabase().rawQuery("SELECT g.*,u.name AS owner_name,u.phone AS owner_phone FROM savings_groups g JOIN users u ON u._id=g.owner_id WHERE g._id=?", args(id));
    }

    public Cursor members(long group) {
        return getReadableDatabase().rawQuery("SELECT m._id,u.name AS title,'Tour '||m.position AS subtitle,m.position,m.user_id FROM members m JOIN users u ON u._id=m.user_id WHERE m.group_id=? ORDER BY m.position", args(group));
    }

    public int currentCycle(long group) {
        try (Cursor c = group(group)) {
            if (!c.moveToFirst()) return 0;
            LocalDate start = LocalDate.parse(c.getString(c.getColumnIndexOrThrow("start_date")));
            String frequency = c.getString(c.getColumnIndexOrThrow("frequency"));
            int capacity = c.getInt(c.getColumnIndexOrThrow("capacity"));
            LocalDate today = LocalDate.now();
            if (today.isBefore(start)) return 0;
            for (int i = 1; i <= capacity; i++) {
                LocalDate next = frequency.equals("MONTHLY") ? start.plusMonths(i) : start.plusWeeks(i);
                if (today.isBefore(next)) return i;
            }
            return capacity;
        }
    }

    public Cursor contributionStatus(long group, int cycle) {
        return getReadableDatabase().rawQuery(
            "SELECT m._id,u.name AS title,CASE WHEN c._id IS NOT NULL THEN 'Enregistrée' WHEN CAST(? AS INTEGER) < CAST(? AS INTEGER) THEN 'En retard' ELSE 'En attente' END AS subtitle,m.user_id,c._id AS contribution_id " +
            "FROM members m JOIN users u ON u._id=m.user_id LEFT JOIN contributions c ON c.member_id=m._id AND c.cycle=? WHERE m.group_id=? ORDER BY m.position",
            new String[]{""+cycle, ""+currentCycle(group), ""+cycle, ""+group});
    }

    public void recordContribution(long group, long user, int cycle) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (cycle < 1 || cycle > currentCycle(group)) throw new IllegalArgumentException("Ce cycle n’a pas encore commencé.");
            long member;
            try (Cursor c = db.rawQuery("SELECT _id FROM members WHERE group_id=? AND user_id=?", new String[]{""+group,""+user})) {
                if (!c.moveToFirst()) throw new IllegalArgumentException("Vous ne faites pas partie du groupe.");
                member = c.getLong(0);
            }
            long result = db.insertWithOnConflict("contributions", null, values("member_id", member, "cycle", cycle, "recorded_at", LocalDate.now().toString()), SQLiteDatabase.CONFLICT_IGNORE);
            if (result == -1) throw new IllegalArgumentException("Votre contribution est déjà enregistrée.");
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    public Cursor payouts(long group) {
        return getReadableDatabase().rawQuery(
            "SELECT m._id,u.name AS title,'Tour '||m.position||CASE WHEN p._id IS NOT NULL THEN ' · Confirmé' WHEN m.position=? THEN ' · Cycle actuel' ELSE ' · À venir' END AS subtitle,m.position " +
            "FROM members m JOIN users u ON u._id=m.user_id LEFT JOIN payouts p ON p.group_id=m.group_id AND p.cycle=m.position WHERE m.group_id=? ORDER BY m.position",
                new String[]{""+currentCycle(group), ""+group});
    }

    public boolean payoutConfirmed(long group, int cycle) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT 1 FROM payouts WHERE group_id=? AND cycle=?", new String[]{""+group, ""+cycle})) {
            return c.moveToFirst();
        }
    }

    public void confirmPayout(long group, long user, int cycle) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            int capacity;
            try (Cursor c = group(group)) {
                if (!c.moveToFirst() || c.getLong(c.getColumnIndexOrThrow("owner_id")) != user)
                    throw new IllegalArgumentException("Seul l’organisateur peut confirmer un versement.");
                capacity = c.getInt(c.getColumnIndexOrThrow("capacity"));
            }
            if (cycle < 1 || cycle > currentCycle(group)) throw new IllegalArgumentException("Ce cycle n’a pas encore commencé.");
            try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM payouts WHERE group_id=? AND cycle<?", new String[]{""+group,""+cycle})) {
                c.moveToFirst();
                if (c.getInt(0) != cycle - 1) throw new IllegalArgumentException("Confirmez d’abord les versements précédents.");
            }
            try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM contributions c JOIN members m ON m._id=c.member_id WHERE m.group_id=? AND c.cycle=?", new String[]{""+group,""+cycle})) {
                c.moveToFirst();
                if (c.getInt(0) != capacity) throw new IllegalArgumentException("Toutes les contributions du cycle sont nécessaires.");
            }
            long result = db.insertWithOnConflict("payouts", null, values("group_id", group, "cycle", cycle, "confirmed_at", LocalDate.now().toString()), SQLiteDatabase.CONFLICT_IGNORE);
            if (result == -1) throw new IllegalArgumentException("Ce versement est déjà confirmé.");
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    public long totalContributions(long user) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COALESCE(SUM(g.amount),0) FROM contributions c JOIN members m ON m._id=c.member_id JOIN savings_groups g ON g._id=m.group_id WHERE m.user_id=?", args(user))) {
            c.moveToFirst(); return c.getLong(0);
        }
    }

    /** Creates a repeatable local demonstration, only when the demo button is used. */
    public long ensureDemo() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            try (Cursor c = db.rawQuery("SELECT _id FROM users WHERE email='demo@daret.local'", null)) {
                if (c.moveToFirst()) { long id = c.getLong(0); db.setTransactionSuccessful(); return id; }
            }
            String pass = "DaretDemo2027!";
            long owner = insertUser(db, "Yasmine El Fassi", "demo@daret.local", pass, "");
            long[] people = {owner,
                insertUser(db,"Omar Amrani","omar@daret.local",pass,""),
                insertUser(db,"Salma Idrissi","salma@daret.local",pass,""),
                insertUser(db,"Adam Bennani","adam@daret.local",pass,""),
                insertUser(db,"Meriem Alaoui","meriem@daret.local",pass,"")};
            long group = insertGroup(db, owner, "Cercle Atlas", 100000L, "MONTHLY", 5, LocalDate.now().minusMonths(1));
            for (int i = 1; i < people.length; i++) db.insertOrThrow("members", null, values("group_id", group, "user_id", people[i], "position", i + 1));
            try (Cursor c = db.rawQuery("SELECT _id,user_id FROM members WHERE group_id=?", args(group))) {
                while (c.moveToNext()) {
                    db.insertOrThrow("contributions", null, values("member_id", c.getLong(0), "cycle", 1, "recorded_at", LocalDate.now().minusMonths(1).toString()));
                    if (c.getLong(1) != owner) db.insertOrThrow("contributions", null, values("member_id", c.getLong(0), "cycle", 2, "recorded_at", LocalDate.now().toString()));
                }
            }
            db.insertOrThrow("payouts", null, values("group_id", group, "cycle", 1, "confirmed_at", LocalDate.now().minusMonths(1).toString()));
            db.setTransactionSuccessful();
            return owner;
        } finally { db.endTransaction(); }
    }
}
