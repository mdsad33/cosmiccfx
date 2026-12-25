package dev.miron.cosmicfx;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class Effects {
    private static final Random RANDOM = new Random();
    private static final List<Spark> SPARKS = new ArrayList<>();
    private static final double RANGE = 24;
    private static final List<Wave> WAVES = new ArrayList<>();

    private static class Wave {
        Vec3d pos;
        int age;
    }

    private static class Spark {
        Vec3d pos, prev, vel;
        int age, life;
        boolean crystal;
        double size, roll, spin;
    }

    public static void clear() {
        SPARKS.clear();
        WAVES.clear();
    }

    public static void hit(LivingEntity target) {
        Config c = Config.get;
        if (c.hitSound) Sounds.play(c.hitFile);
        if (!c.sparks) return;
        Vec3d head = new Vec3d(target.getX(), target.getEyeY() + 0.1, target.getZ());
        Wave wave = new Wave();
        wave.pos = head;
        WAVES.add(wave);
        for (int i = 0; i < c.sparkCount; i++) {
            Spark s = new Spark();
            s.pos = s.prev = head;
            double angle = i * Math.PI * 2 / c.sparkCount; // равные промежутки
            double speed = i % 2 == 0 ? 0.22 : 0.15;
            s.vel = new Vec3d(Math.cos(angle) * speed, i % 2 == 0 ? 0.14 : 0.06, Math.sin(angle) * speed);
            s.crystal = i % 2 == 0;
            s.size = s.crystal ? 0.16 : 0.06;
            s.roll = 0;
            s.spin = 0.12;
            s.life = 20;
            SPARKS.add(s);
        }
    }

    public static void tick() {
        SPARKS.removeIf(s -> ++s.age >= s.life);
        WAVES.removeIf(w -> ++w.age >= 10);
        for (Spark s : SPARKS) {
            s.prev = s.pos;
            s.pos = s.pos.add(s.vel);
            s.vel = s.vel.multiply(0.88).add(0, -0.022, 0);
        }
    }

    public static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null || ctx.consumers() == null || ctx.matrixStack() == null) return;
        Config c = Config.get;
        float delta = ctx.tickDelta();
        Vec3d cam = ctx.camera().getPos();
        Matrix4f m = ctx.matrixStack().peek().getPositionMatrix();
        VertexConsumer vc = ctx.consumers().getBuffer(RenderLayer.getDebugQuads());
        double time = (mc.world.getTime() % 24000 + delta) / 20.0;
        Vector3f r = ctx.camera().getRotation().transform(new Vector3f(1, 0, 0));
        Vector3f u = ctx.camera().getRotation().transform(new Vector3f(0, 1, 0));
        Vec3d right = new Vec3d(r.x, r.y, r.z);
        Vec3d up = new Vec3d(u.x, u.y, u.z);

        if (c.rings || c.stars) {
            int drawn = 0;
            for (Entity e : mc.world.getEntities()) {
                if (!(e instanceof LivingEntity living) || !living.isAlive() || living.isInvisible() || living.isSpectator()) continue;
                boolean self = e == mc.player;
                if (self ? !c.onSelf : !c.onMobs) continue;
                if (e.squaredDistanceTo(cam) > RANGE * RANGE) continue;
                Vec3d base = e.getLerpedPos(delta).subtract(cam);
                if (c.rings) rings(vc, m, base, e, time);
                if (c.stars && c.style == 0) orbs(vc, m, base, e, time, right, up);
                if (c.stars && c.style == 1) constellations(vc, m, base, e, time, right, up);
                if (++drawn >= 24) break;
            }
        }

        for (Wave w : WAVES) {
            float k = Math.min(1, (w.age + delta) / 10f);
            circle(vc, m, w.pos.subtract(cam), 0.25 + 1.4 * k, 0xC8BFE7, 1 - k);
        }

        for (Spark s : SPARKS) {
            Vec3d pos = s.prev.lerp(s.pos, delta).subtract(cam);
            float left = 1f - (s.age + delta) / s.life;
            float alpha = Math.max(0, Math.min(1, left * 2)); // растворяется во второй половине жизни
            if (c.style == 1) {
                Shapes.sparkle(vc, m, pos, right, up, s.crystal ? 0.14 : 0.07, s.spin * (s.age + delta), alpha);
            } else if (s.crystal) {
                Shapes.crystal(vc, m, pos, right, up, s.size, s.roll + s.spin * (s.age + delta), alpha, time);
            } else {
                Shapes.orb(vc, m, pos, right, up, s.size, alpha, time);
            }
        }
    }

    /** Короткие дуги-линии, вращающиеся вокруг тела. */
    private static void rings(VertexConsumer vc, Matrix4f m, Vec3d base, Entity e, double time) {
        Config c = Config.get;
        double radius = e.getWidth() * 0.5 + 0.35;
        for (int r = 0; r < c.ringCount; r++) {
            double height = e.getHeight() * (r + 1.0) / (c.ringCount + 1.0);
            double dir = r % 2 == 0 ? 1 : -1;
            for (int arc = 0; arc < 2; arc++) {
                double start = time * 2.6 * dir + arc * Math.PI + r * 1.3 + e.getId();
                int color = Palette.rgb(c.ringColor, r * 0.2f);
                Vec3d last = null;
                for (int i = 0; i <= 24; i++) {
                    double a = start + i * 0.075 * dir;
                    Vec3d p = base.add(Math.cos(a) * radius, height + Math.sin(a + r) * 0.08, Math.sin(a) * radius);
                    // к концу дуги линия ярче: получается хвост, как у кометы
                    if (last != null) {
                        float k = i / 24f;
                        line(vc, m, last, p, 0.02 + 0.07 * k, Palette.argb(color, k * 0.25f));
                        line(vc, m, last, p, 0.006 + 0.022 * k, Palette.argb(color, k));
                    }
                    last = p;
                }
            }
        }
    }

    /** Ровный хоровод: шары и кристаллы по очереди на равном расстоянии. */
    private static void orbs(VertexConsumer vc, Matrix4f m, Vec3d base, Entity e, double time, Vec3d right, Vec3d up) {
        double radius = e.getWidth() * 0.5 + 0.8;
        Vec3d center = base.add(0, e.getHeight() * 0.55, 0);
        // кольцо изгибается той же волной, по которой летают фигуры
        Vec3d last = center.add(radius, wave(0, time), 0);
        for (int i = 1; i <= 64; i++) {
            double a = i * Math.PI / 32;
            Vec3d next = center.add(Math.cos(a) * radius, wave(a, time), Math.sin(a) * radius);
            line(vc, m, last, next, 0.06, Palette.argb(0x99D9EA, 0.15f));
            line(vc, m, last, next, 0.012, Palette.argb(0x99D9EA, 0.6f));
            last = next;
        }
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + time * 0.7;
            Vec3d p = center.add(Math.cos(a) * radius, wave(a, time), Math.sin(a) * radius);
            if (i % 2 == 0) Shapes.crystal(vc, m, p, right, up, 0.19, 0, 1f, time);
            else Shapes.orb(vc, m, p, right, up, 0.07, 1f, time);
        }
    }

    /** Четыре созвездия на равном расстоянии, крутятся навстречу хороводу. */
    private static void constellations(VertexConsumer vc, Matrix4f m, Vec3d base, Entity e, double time, Vec3d right, Vec3d up) {
        double radius = e.getWidth() * 0.5 + 1.35;
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2 - time * 0.45;
            double y = e.getHeight() * 0.75 + Math.sin(time * 1.4 + i * Math.PI / 2) * 0.3;
            Vec3d p = base.add(Math.cos(a) * radius, y, Math.sin(a) * radius);
            Shapes.constellation(vc, m, p, right, up, i, 0.36, time);
        }
    }

    /** Высота в точке круга: две плавные волны, которые бегут по кольцу. */
    private static double wave(double angle, double time) {
        return Math.sin(angle * 2 - time * 2.5) * 0.25;
    }

    /** Гладкая светящаяся окружность. */
    private static void circle(VertexConsumer vc, Matrix4f m, Vec3d center, double radius, int color, float alpha) {
        Vec3d last = center.add(radius, 0, 0);
        for (int i = 1; i <= 48; i++) {
            double a = i * Math.PI / 24;
            Vec3d p = center.add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
            line(vc, m, last, p, 0.06, Palette.argb(color, alpha * 0.25f));
            line(vc, m, last, p, 0.012, Palette.argb(color, alpha));
            last = p;
        }
    }

    /** Отрезок в виде плоской ленты, повёрнутой к камере (координаты относительно камеры). */
    private static void line(VertexConsumer vc, Matrix4f m, Vec3d a, Vec3d b, double width, int argb) {
        Vec3d side = b.subtract(a).crossProduct(a);
        if (side.lengthSquared() < 1.0E-10) return;
        side = side.normalize().multiply(width / 2);
        vertex(vc, m, a.add(side), argb);
        vertex(vc, m, a.subtract(side), argb);
        vertex(vc, m, b.subtract(side), argb);
        vertex(vc, m, b.add(side), argb);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Vec3d p, int argb) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(argb).next();
    }
}
