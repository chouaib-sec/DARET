package ma.daret.app;

import android.graphics.Bitmap;
import android.graphics.Color;

/** Version 1-L QR codes for DARET's eight-character invitation codes. */
public final class InviteQr {
    private static final int SIZE = 21;
    private static final String CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:";
    private final boolean[][] modules = new boolean[SIZE][SIZE];
    private final boolean[][] function = new boolean[SIZE][SIZE];

    private void fixed(int x, int y, boolean dark) {
        if (x >= 0 && y >= 0 && x < SIZE && y < SIZE) {
            modules[y][x] = dark; function[y][x] = true;
        }
    }
    private void finder(int cx, int cy) {
        for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) {
            int distance = Math.max(Math.abs(dx), Math.abs(dy));
            fixed(cx + dx, cy + dy, distance != 2 && distance != 4);
        }
    }
    private static int multiply(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z;
    }
    private static int[] correction(int[] data) {
        int[] divisor = new int[7];
        divisor[6] = 1;
        int root = 1;
        for (int i = 0; i < 7; i++) {
            for (int j = 0; j < 7; j++) {
                divisor[j] = multiply(divisor[j], root);
                if (j + 1 < 7) divisor[j] ^= divisor[j + 1];
            }
            root = multiply(root, 2);
        }
        int[] result = new int[7];
        for (int value : data) {
            int factor = value ^ result[0];
            System.arraycopy(result, 1, result, 0, 6);
            result[6] = 0;
            for (int j = 0; j < 7; j++) result[j] ^= multiply(divisor[j], factor);
        }
        return result;
    }
    private static void bits(int[] data, int[] position, int value, int length) {
        for (int i = length - 1; i >= 0; i--) {
            int p = position[0]++;
            data[p >>> 3] |= ((value >>> i) & 1) << (7 - (p & 7));
        }
    }
    private void encode(String code) {
        if (code.length() != 8) throw new IllegalArgumentException("Code de huit caractères requis.");
        int[] data = new int[19], position = {0};
        bits(data, position, 2, 4); // alphanumeric mode
        bits(data, position, code.length(), 9);
        for (int i = 0; i < code.length(); i += 2) {
            int a = CHARS.indexOf(code.charAt(i)), b = CHARS.indexOf(code.charAt(i + 1));
            if (a < 0 || b < 0) throw new IllegalArgumentException("Code invalide.");
            bits(data, position, a * 45 + b, 11);
        }
        bits(data, position, 0, Math.min(4, 152 - position[0]));
        while ((position[0] & 7) != 0) bits(data, position, 0, 1);
        boolean alternate = false;
        while (position[0] < 152) { bits(data, position, alternate ? 0x11 : 0xEC, 8); alternate = !alternate; }
        int[] ecc = correction(data), all = new int[26];
        System.arraycopy(data, 0, all, 0, 19);
        System.arraycopy(ecc, 0, all, 19, 7);

        for (int i = 0; i < SIZE; i++) { fixed(6, i, (i & 1) == 0); fixed(i, 6, (i & 1) == 0); }
        finder(3, 3); finder(SIZE - 4, 3); finder(3, SIZE - 4);
        // Format information for error correction L and mask 0.
        int format = 0x77C4;
        for (int i = 0; i <= 5; i++) fixed(8, i, ((format >>> i) & 1) != 0);
        fixed(8, 7, ((format >>> 6) & 1) != 0);
        fixed(8, 8, ((format >>> 7) & 1) != 0);
        fixed(7, 8, ((format >>> 8) & 1) != 0);
        for (int i = 9; i < 15; i++) fixed(14 - i, 8, ((format >>> i) & 1) != 0);
        for (int i = 0; i < 8; i++) fixed(SIZE - 1 - i, 8, ((format >>> i) & 1) != 0);
        for (int i = 8; i < 15; i++) fixed(8, SIZE - 15 + i, ((format >>> i) & 1) != 0);
        fixed(8, SIZE - 8, true);
        int bit = 0;
        for (int right = SIZE - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int vertical = 0; vertical < SIZE; vertical++) {
                int y = ((right + 1) & 2) == 0 ? SIZE - 1 - vertical : vertical;
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    if (function[y][x]) continue;
                    boolean value = bit < 208 && ((all[bit >>> 3] >>> (7 - (bit & 7))) & 1) != 0;
                    bit++;
                    modules[y][x] = value ^ ((x + y) % 2 == 0);
                }
            }
        }
    }
    public static Bitmap bitmap(String code) {
        InviteQr qr = new InviteQr();
        qr.encode(code);
        int scale = 10, quiet = 4, side = (SIZE + quiet * 2) * scale;
        Bitmap image = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        image.eraseColor(Color.WHITE);
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) if (qr.modules[y][x]) {
            for (int dy = 0; dy < scale; dy++) for (int dx = 0; dx < scale; dx++)
                image.setPixel((x + quiet) * scale + dx, (y + quiet) * scale + dy, Color.BLACK);
        }
        return image;
    }
}
