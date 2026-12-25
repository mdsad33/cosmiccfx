package dev.miron.cosmicfx;

public class Palette {
    public static final String[] NAMES = {"Небесный", "Лавандовый", "Фиолетовый", "Бирюзовый", "Туманность", "Космос (перелив)"};
    private static final int[] RGB = {0x9FD8FF, 0xC3AEFF, 0x9B6DFF, 0x8CF5E8, 0xF0A8FF};

    /** phase сдвигает перелив, чтобы соседние частицы различались. */
    public static int rgb(int index, float phase) {
        int i = Math.floorMod(index, NAMES.length);
        if (i < RGB.length) return RGB[i];
        float t = (System.currentTimeMillis() % 4000) / 4000f + phase;
        float k = (float) (Math.sin(t * Math.PI * 2) * 0.5 + 0.5);
        return mix(RGB[0], RGB[2], k);
    }

    public static int mix(int a, int b, float k) {
        int r = (int) (((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int g = (int) (((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int bl = (int) ((a & 255) * (1 - k) + (b & 255) * k);
        return r << 16 | g << 8 | bl;
    }

    public static int argb(int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, (int) (alpha * 255)));
        return a << 24 | rgb;
    }
}
