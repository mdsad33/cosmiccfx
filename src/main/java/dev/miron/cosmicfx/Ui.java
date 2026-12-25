package dev.miron.cosmicfx;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Гладкие скруглённые фигуры и мягкий шрифт для меню. */
public class Ui {
    private static final Style FONT = Style.EMPTY.withFont(new Identifier("cosmicfx", "ui"));

    public static Text text(String s) {
        return Text.literal(s).setStyle(FONT);
    }

    public static void label(DrawContext ctx, String s, int x, int y, int color) {
        ctx.drawText(MinecraftClient.getInstance().textRenderer, text(s), x, y, color, false);
    }

    public static void centered(DrawContext ctx, String s, int cx, int y, int color) {
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        ctx.drawText(font, text(s), cx - font.getWidth(text(s)) / 2, y, color, false);
    }

    /** Рисуется в настоящих пикселях экрана, края сглажены прозрачностью. */
    public static void round(DrawContext ctx, int x, int y, int w, int h, int radius, int color) {
        float s = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        ctx.getMatrices().push();
        ctx.getMatrices().scale(1 / s, 1 / s, 1);
        int px = Math.round(x * s), py = Math.round(y * s);
        int pw = Math.round(w * s), ph = Math.round(h * s);
        int r = Math.min(Math.round(radius * s), Math.min(pw, ph) / 2);
        ctx.fill(px, py + r, px + pw, py + ph - r, color);
        int alpha = color >>> 24, rgb = color & 0xFFFFFF;
        for (int row = 0; row < r; row++) {
            double dy = r - row - 0.5;
            double inset = r - Math.sqrt(r * r - dy * dy);
            int full = (int) Math.ceil(inset);
            int edge = Palette.argb(rgb, (float) (alpha / 255.0 * (full - inset)));
            for (int line : new int[]{py + row, py + ph - 1 - row}) {
                ctx.fill(px + full, line, px + pw - full, line + 1, color);
                if (edge >>> 24 > 0) {
                    ctx.fill(px + full - 1, line, px + full, line + 1, edge);
                    ctx.fill(px + pw - full, line, px + pw - full + 1, line + 1, edge);
                }
            }
        }
        ctx.getMatrices().pop();
    }

    private interface Width {
        double at(double t);
    }

    /** Симметричная фигура по строкам в настоящих пикселях; t идёт от -1 (верх) до 1 (низ). */
    private static void shape(DrawContext ctx, float cx, float cy, float rx, float ry, Width width, java.util.function.DoubleFunction<Integer> color) {
        float s = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        ctx.getMatrices().push();
        ctx.getMatrices().scale(1 / s, 1 / s, 1);
        int rows = Math.round(ry * s);
        for (int row = -rows; row < rows; row++) {
            double t = (row + 0.5) / rows;
            int half = (int) Math.round(width.at(t) * rx * s);
            int x = Math.round(cx * s), y = Math.round(cy * s) + row;
            ctx.fill(x - half, y, x + half, y + 1, color.apply(t));
        }
        ctx.getMatrices().pop();
    }

    public static void gem(DrawContext ctx, float cx, float cy, float r) {
        shape(ctx, cx, cy, r * 0.5f, r, t -> t < 0.2 ? (t + 1) / 1.2 : (1 - t) / 0.8,
                t -> 0xFF000000 | (t < -0.5 ? 0x99D9EA : t < 0.2 ? 0xC8BFE7 : 0xA349A4));
    }

    public static void orb(DrawContext ctx, float cx, float cy, float r) {
        shape(ctx, cx, cy, r, r, t -> Math.sqrt(1 - t * t),
                t -> 0xFF000000 | (t < -0.12 ? 0x99D9EA : t < 0.12 ? 0xC8BFE7 : 0xA349A4));
    }

    public static void star(DrawContext ctx, float cx, float cy, float r, int color) {
        shape(ctx, cx, cy, r, r, t -> Math.pow(1 - Math.sqrt(Math.abs(t)), 2), t -> color);
    }

    /** Заголовок с переливом по буквам. */
    public static void shimmer(DrawContext ctx, String s, int cx, int y) {
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        int x = cx - font.getWidth(text(s)) / 2;
        double time = System.currentTimeMillis() / 500.0;
        for (int i = 0; i < s.length(); i++) {
            String letter = s.substring(i, i + 1);
            float k = (float) (Math.sin(time - i * 0.5) * 0.5 + 0.5);
            ctx.drawText(font, text(letter), x, y, 0xFF000000 | Palette.mix(0x99D9EA, 0xE59AE8, k), false);
            x += font.getWidth(text(letter));
        }
    }

    /** Плавное приближение значения к цели, не зависит от FPS. */
    public static float approach(float value, float target, float deltaTicks) {
        return value + (target - value) * Math.min(1, deltaTicks * 0.45f);
    }
}
