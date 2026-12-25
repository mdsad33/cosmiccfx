package dev.miron.cosmicfx;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Гладкие фигуры по эскизам: шар и кристалл. Без текстур, поэтому без пикселей. */
public class Shapes {
    private static final int BLUE = 0x99D9EA;
    private static final int LILAC = 0xC8BFE7;
    private static final int PURPLE = 0xA349A4;
    private static final int WHITE = 0xFFFFFF;

    /** Плоскость, повёрнутая к камере: центр, оси, размер и поворот фигуры. */
    private record Plane(VertexConsumer vc, Matrix4f m, Vec3d c, Vec3d x, Vec3d y, float alpha) {
        static Plane of(VertexConsumer vc, Matrix4f m, Vec3d c, Vec3d right, Vec3d up, double size, double roll, float alpha) {
            double cos = Math.cos(roll) * size, sin = Math.sin(roll) * size;
            return new Plane(vc, m, c,
                    right.multiply(cos).add(up.multiply(sin)),
                    up.multiply(cos).subtract(right.multiply(sin)), alpha);
        }

        /** layer чуть придвигает слой к камере, чтобы слои не мерцали друг в друге. */
        void v(double u, double w, int layer, int rgb, double a) {
            Vec3d p = c.add(x.multiply(u)).add(y.multiply(w)).multiply(1.0 - layer * 0.0015);
            vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(Palette.argb(rgb, (float) (a * alpha))).next();
        }

        /** Четырёхугольник одного цвета, координаты парами u, w. */
        void quad(int layer, int rgb, double a, double... q) {
            for (int i = 0; i < 8; i += 2) v(q[i], q[i + 1], layer, rgb, a);
        }

        /** Кольцо между двумя эллипсами: для свечения и обводки. */
        void ring(int layer, int rgb, double in, double inA, double out, double outA) {
            for (int i = 0; i < 32; i++) {
                double a = i * Math.PI / 16, b = (i + 1) * Math.PI / 16;
                v(Math.cos(a) * in * 0.92, Math.sin(a) * in, layer, rgb, inA);
                v(Math.cos(a) * out * 0.92, Math.sin(a) * out, layer, rgb, outA);
                v(Math.cos(b) * out * 0.92, Math.sin(b) * out, layer, rgb, outA);
                v(Math.cos(b) * in * 0.92, Math.sin(b) * in, layer, rgb, inA);
            }
        }

        /** Мягкая линия: яркая середина не нужна, края растворяются. */
        void edge(int layer, double u1, double w1, double u2, double w2, int rgb, double width, double a) {
            double len = Math.hypot(u2 - u1, w2 - w1);
            double nu = -(w2 - w1) / len * width, nw = (u2 - u1) / len * width;
            for (int side = -1; side <= 1; side += 2) {
                v(u1, w1, layer, rgb, a);
                v(u2, w2, layer, rgb, a);
                v(u2 + nu * side, w2 + nw * side, layer, rgb, 0);
                v(u1 + nu * side, w1 + nw * side, layer, rgb, 0);
            }
        }
    }

    /** Шар с тремя слоями «жидкости», которые плавно колышутся. */
    public static void orb(VertexConsumer vc, Matrix4f m, Vec3d center, Vec3d right, Vec3d up,
                           double size, float alpha, double time) {
        Plane p = Plane.of(vc, m, center, right, up, size, 0, alpha);
        glow(p, 2.0, time);
        int columns = 20;
        for (int i = 0; i < columns; i++) {
            // шаг по синусу делает края круга гладкими
            double u1 = -Math.cos(i * Math.PI / columns), u2 = -Math.cos((i + 1) * Math.PI / columns);
            double h1 = Math.sqrt(1 - u1 * u1), h2 = Math.sqrt(1 - u2 * u2);
            double top1 = 0.12 + 0.05 * Math.sin(u1 * 3 + time * 2), top2 = 0.12 + 0.05 * Math.sin(u2 * 3 + time * 2);
            double low1 = -0.12 + 0.06 * Math.sin(u1 * 2.5 + time * 2 + 1), low2 = -0.12 + 0.06 * Math.sin(u2 * 2.5 + time * 2 + 1);
            band(p, BLUE, u1, u2, clamp(top1, h1), h1, clamp(top2, h2), h2);
            band(p, LILAC, u1, u2, clamp(low1, h1), clamp(top1, h1), clamp(low2, h2), clamp(top2, h2));
            band(p, PURPLE, u1, u2, -h1, clamp(low1, h1), -h2, clamp(low2, h2));
        }
        Plane shine = Plane.of(vc, m, center.add(right.multiply(-size * 0.38)).add(up.multiply(size * 0.5)),
                right, up, size * 0.28, 0, alpha);
        shine.ring(3, WHITE, 0.0, 0.85, 1.0, 0.0); // блик
    }

    /** Двойное пульсирующее свечение: плотное у фигуры и широкий мягкий ореол. */
    private static void glow(Plane p, double reach, double time) {
        double pulse = 0.85 + 0.15 * Math.sin(time * 3);
        p.ring(0, LILAC, 0.0, 0.45 * pulse, reach * 0.65, 0.18 * pulse);
        p.ring(0, LILAC, reach * 0.65, 0.18 * pulse, reach * pulse, 0.0);
    }

    private static double clamp(double v, double h) {
        return Math.max(-h, Math.min(h, v));
    }

    private static void band(Plane p, int rgb, double u1, double u2, double a1, double b1, double a2, double b2) {
        p.v(u1 * 0.92, a1, 1, rgb, 1);
        p.v(u2 * 0.92, a2, 1, rgb, 1);
        p.v(u2 * 0.92, b2, 1, rgb, 1);
        p.v(u1 * 0.92, b1, 1, rgb, 1);
    }

    // точки кристалла с эскиза: верх, два плеча, два широких угла, низ и центральное ребро
    private static final double[] T = {0, 1.0}, UL = {-0.21, 0.54}, UR = {0.21, 0.54},
            WL = {-0.46, -0.2}, WR = {0.46, -0.2}, B = {0, -1.0},
            A = {0, 0.54}, C = {0, -0.2};

    /** Кристалл из трёх цветов; левая грань светлее, поэтому он выглядит объёмным. */
    public static void crystal(VertexConsumer vc, Matrix4f m, Vec3d center, Vec3d right, Vec3d up,
                               double size, double roll, float alpha, double time) {
        Plane p = Plane.of(vc, m, center, right, up, size, roll, alpha);
        glow(p, 1.5, time);

        face(p, Palette.mix(BLUE, WHITE, 0.3f), T, UL, A, A);
        face(p, BLUE, T, A, UR, UR);
        face(p, Palette.mix(LILAC, WHITE, 0.3f), UL, WL, C, A);
        face(p, LILAC, A, C, WR, UR);
        face(p, Palette.mix(PURPLE, WHITE, 0.18f), WL, B, C, C);
        face(p, PURPLE, C, B, WR, WR);

        double[][] outline = {T, UR, WR, B, WL, UL};
        int[] colors = {BLUE, LILAC, PURPLE, PURPLE, LILAC, BLUE};
        for (int i = 0; i < 6; i++) {
            double[] a = outline[i], b = outline[(i + 1) % 6];
            p.edge(2, a[0], a[1], b[0], b[1], colors[i], 0.05, 1.0);
        }
        float flash = (float) (0.45 + 0.35 * Math.sin(time * 3 + center.x * 7));
        p.edge(3, T[0], T[1], A[0], A[1], WHITE, 0.03, flash);
        p.edge(3, A[0], A[1], C[0], C[1], WHITE, 0.03, flash);
        p.edge(3, C[0], C[1], B[0], B[1], WHITE, 0.03, flash);
    }

    // четыре разных созвездия: координаты звёзд и пары соединённых звёзд
    private static final double[][][] STARS = {
            {{-1.0, 0.45}, {-0.5, -0.35}, {0.0, 0.15}, {0.45, -0.45}, {1.0, 0.3}},           // зигзаг
            {{0.0, 1.0}, {0.0, 0.2}, {-0.75, 0.05}, {0.75, 0.35}, {0.05, -0.9}},              // крест
            {{-0.9, -0.5}, {0.0, 0.8}, {0.8, -0.3}, {0.05, -0.1}, {0.95, -0.85}},             // треугольник с хвостом
            {{-1.0, 0.4}, {-0.7, -0.15}, {-0.2, -0.45}, {0.35, -0.35}, {0.8, 0.05}, {0.95, 0.6}} // корона
    };
    private static final int[][][] LINKS = {
            {{0, 1}, {1, 2}, {2, 3}, {3, 4}},
            {{0, 1}, {1, 4}, {2, 1}, {1, 3}},
            {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {2, 4}},
            {{0, 1}, {1, 2}, {2, 3}, {3, 4}, {4, 5}}
    };

    /** Созвездие: мерцающие звёзды, линии и бегущий по ним огонёк. */
    public static void constellation(VertexConsumer vc, Matrix4f m, Vec3d center, Vec3d right, Vec3d up,
                                     int type, double size, double time) {
        double[][] stars = STARS[type];
        int[][] links = LINKS[type];
        Plane p = Plane.of(vc, m, center, right, up, size, 0, 1f);
        for (int[] link : links) {
            double[] a = stars[link[0]], b = stars[link[1]];
            p.edge(1, a[0], a[1], b[0], b[1], LILAC, 0.06, 0.25);  // свечение линии
            p.edge(2, a[0], a[1], b[0], b[1], BLUE, 0.018, 0.9);
        }
        double run = (time * 1.5 + type) % links.length;
        int[] now = links[(int) run];
        double k = run - (int) run;
        double[] a = stars[now[0]], b = stars[now[1]];
        Vec3d spark = center.add(right.multiply((a[0] + (b[0] - a[0]) * k) * size))
                .add(up.multiply((a[1] + (b[1] - a[1]) * k) * size));
        Plane.of(vc, m, spark, right, up, size * 0.14, 0, 1f).ring(4, WHITE, 0.0, 0.95, 1.0, 0.0);
        for (int i = 0; i < stars.length; i++) {
            double twinkle = 0.85 + 0.15 * Math.sin(time * 3 + i * 1.7 + type);
            Vec3d at = center.add(right.multiply(stars[i][0] * size)).add(up.multiply(stars[i][1] * size));
            star(Plane.of(vc, m, at, right, up, size * 0.2 * twinkle, 0, 1f), i % 2 == 0 ? BLUE : LILAC);
        }
    }

    /** Одиночная звезда для удара в стиле «Созвездия». */
    public static void sparkle(VertexConsumer vc, Matrix4f m, Vec3d center, Vec3d right, Vec3d up,
                               double size, double roll, float alpha) {
        star(Plane.of(vc, m, center, right, up, size, roll, alpha), LILAC);
    }

    /** Четырёхлучевая звезда со свечением и белым центром. */
    private static void star(Plane p, int rgb) {
        p.ring(2, rgb, 0.0, 0.55, 1.3, 0.0);
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2, l = a - Math.PI / 4, r = a + Math.PI / 4;
            p.v(0, 0, 3, WHITE, 1);
            p.v(Math.cos(l) * 0.2, Math.sin(l) * 0.2, 3, rgb, 1);
            p.v(Math.cos(a), Math.sin(a), 3, rgb, 0.9);
            p.v(Math.cos(r) * 0.2, Math.sin(r) * 0.2, 3, rgb, 1);
        }
    }

    private static void face(Plane p, int rgb, double[] a, double[] b, double[] c, double[] d) {
        p.quad(1, rgb, 1, a[0], a[1], b[0], b[1], c[0], c[1], d[0], d[1]);
    }
}
