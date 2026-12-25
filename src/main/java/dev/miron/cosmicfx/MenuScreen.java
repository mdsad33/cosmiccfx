package dev.miron.cosmicfx;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.text.Text;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public class MenuScreen extends Screen {
    private static final String[] TABS = {"Стиль", "Эффекты", "Цели", "Звуки"};
    private static final int W = 340, H = 230;
    private static int tab = 0;
    private String status = "";
    private int left, top, row;
    private boolean dialogOpen;
    private float open; // анимация появления, переживает смену вкладок

    public MenuScreen() {
        super(Text.literal("Cosmic FX"));
    }

    @Override
    protected void init() {
        Config c = Config.get;
        left = (width - W) / 2;
        top = (height - H) / 2;
        row = 0;
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            addDrawableChild(new Soft(left + 10, top + 38 + i * 26, 84, 22, () -> TABS[index], null,
                    () -> tab == index, () -> { tab = index; status = ""; clearAndInit(); }));
        }
        switch (tab) {
            case 0 -> {
                style(0, "Кристаллы", "кристаллы и шары на волне");
                style(1, "Созвездия", "звёзды кружат вокруг");
            }
            case 1 -> {
                toggle("Орбита вокруг", () -> c.stars, () -> c.stars = !c.stars);
                toggle("Вспышка при ударе", () -> c.sparks, () -> c.sparks = !c.sparks);
                toggle("Линии с хвостом", () -> c.rings, () -> c.rings = !c.rings);
                value(() -> "Цвет линий: " + Palette.NAMES[Math.floorMod(c.ringColor, 6)], () -> c.ringColor = (c.ringColor + 1) % 6);
                slider("Колец линий", 1, 5, () -> c.ringCount, v -> c.ringCount = v);
                slider("Осколков за удар", 12, 48, () -> c.sparkCount, v -> c.sparkCount = v);
            }
            case 2 -> {
                toggle("Вокруг меня", () -> c.onSelf, () -> c.onSelf = !c.onSelf);
                toggle("Мобы и игроки", () -> c.onMobs, () -> c.onMobs = !c.onMobs);
            }
            default -> {
                toggle("Щелчок в меню", () -> c.menuSound, () -> c.menuSound = !c.menuSound);
                toggle("Звук при ударе", () -> c.hitSound, () -> c.hitSound = !c.hitSound);
                slider("Громкость", 0, 100, () -> c.volume, v -> c.volume = v);
                value(() -> "Свой щелчок: " + file(c.menuFile), () -> pickFile(true));
                value(() -> "Свой звук удара: " + file(c.hitFile), () -> pickFile(false));
                value(() -> "Вернуть стандартные", () -> { c.menuFile = ""; c.hitFile = ""; });
            }
        }
    }

    private void style(int id, String name, String about) {
        addDrawableChild(new Soft(left + 106, top + 38 + row++ * 56, W - 118, 48, () -> name, () -> about,
                () -> Config.get.style == id, () -> { Config.get.style = id; Config.save(); }));
    }

    private void toggle(String name, BooleanSupplier state, Runnable action) {
        Soft button = new Soft(left + 106, top + 38 + row++ * 26, W - 118, 22, () -> name, null,
                () -> false, () -> { action.run(); Config.save(); });
        button.knobState = state;
        button.knob = state.getAsBoolean() ? 1 : 0;
        addDrawableChild(button);
    }

    private void value(Supplier<String> label, Runnable action) {
        addDrawableChild(new Soft(left + 106, top + 38 + row++ * 26, W - 118, 22, label, null,
                () -> false, () -> { action.run(); Config.save(); }));
    }

    private void slider(String name, int min, int max, IntSupplier get, IntConsumer set) {
        addDrawableChild(new Slider(left + 106, top + 38 + row++ * 26, W - 118, name, min, max, get, set));
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        open = Ui.approach(open, 1, client.getLastFrameDuration());
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0, (1 - open) * 30, 0);
        renderBackground(ctx); // в 1.20.1 фон надо рисовать самим
        super.render(ctx, mouseX, mouseY, delta);
        ctx.getMatrices().pop();
    }

    private static String file(String name) {
        if (name.isEmpty()) return "стандартный";
        return name.length() > 16 ? name.substring(0, 15) + "…" : name;
    }

    /** Системное окно выбора файла в отдельном потоке, чтобы игра не зависала. */
    private void pickFile(boolean menu) {
        if (dialogOpen) return;
        dialogOpen = true;
        Thread thread = new Thread(() -> {
            String path;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                PointerBuffer filters = stack.mallocPointer(2);
                filters.put(stack.UTF8("*.wav")).put(stack.UTF8("*.ogg")).flip();
                path = TinyFileDialogs.tinyfd_openFileDialog("Выберите звук", "", filters, "WAV, OGG", false);
            }
            client.execute(() -> {
                dialogOpen = false;
                if (path != null) use(Path.of(path), menu);
            });
        }, "cosmicfx-dialog");
        thread.setDaemon(true);
        thread.start();
    }

    private void use(Path path, boolean menu) {
        try {
            String name = Sounds.importFile(path);
            if (menu) Config.get.menuFile = name;
            else Config.get.hitFile = name;
            Config.save();
            Sounds.play(name);
            status = "Звук загружен";
        } catch (IOException e) {
            status = e.getMessage();
        }
    }

    @Override
    public void filesDragged(List<Path> paths) {
        if (tab == 3 && !paths.isEmpty()) use(paths.get(0), false);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_DELETE) {
            close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void renderBackground(DrawContext ctx) {
        ctx.fill(0, -40, width, height, 0x77050514);
        long time = System.currentTimeMillis();
        // звёзды и созвездия плывут позади окна
        for (int i = 0; i < 40; i++) {
            float x = (i * 137 + time / (90f + i % 5 * 30)) % (width + 20) - 10;
            float y = (i * 89) % height + (float) Math.sin(time / 900.0 + i) * 4;
            Ui.star(ctx, x, y, 2 + i % 4, Palette.argb(i % 2 == 0 ? 0x99D9EA : 0xC8BFE7, 0.75f));
        }
        Ui.round(ctx, left - 3, top - 3, W + 6, H + 6, 19, 0x407C6BD6); // мягкий ореол
        Ui.round(ctx, left, top, W, H, 16, 0xF5141233);
        Ui.round(ctx, left + 6, top + 32, 92, H - 40, 12, 0xFF1B1842);
        long now = System.currentTimeMillis();
        for (int i = 0; i < 30; i++) {
            int x = left + 14 + (i * 73) % (W - 28);
            int y = top + 8 + (i * 41) % 20;
            float a = (float) (Math.sin(now / 600.0 + i) * 0.3 + 0.4);
            Ui.round(ctx, x, y, 2, 2, 1, Palette.argb(0xC3DFFF, a));
        }
        Ui.shimmer(ctx, "✦ Cosmic FX ✦", left + W / 2, top + 12);
        Ui.gem(ctx, left + 24, top + 17, 10);
        Ui.orb(ctx, left + W - 24, top + 17, 7);
        String hint = !status.isEmpty() ? status : tab == 3 ? "WAV/OGG до 2 МБ" : "Delete или Esc: закрыть";
        Ui.centered(ctx, hint, left + 100 + (W - 100) / 2, top + H - 18, 0xFF8F95C9);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** Ползунок: можно нажать или тянуть мышью. */
    private class Slider extends PressableWidget {
        private final String name;
        private final int min, max;
        private final IntSupplier get;
        private final IntConsumer set;

        Slider(int x, int y, int w, String name, int min, int max, IntSupplier get, IntConsumer set) {
            super(x, y, w, 22, Text.literal(name));
            this.name = name;
            this.min = min;
            this.max = max;
            this.get = get;
            this.set = set;
        }

        private void move(double mouseX) {
            double k = Math.max(0, Math.min(1, (mouseX - getX() - 10) / (width - 20)));
            set.accept(min + (int) Math.round(k * (max - min)));
        }

        @Override
        public void onPress() {
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            move(mouseX);
        }

        @Override
        protected void onDrag(double mouseX, double mouseY, double dx, double dy) {
            move(mouseX);
        }

        @Override
        public void onRelease(double mouseX, double mouseY) {
            Config.save();
        }

        @Override
        public void playDownSound(SoundManager manager) {
            if (Config.get.menuSound) Sounds.play(Config.get.menuFile);
        }

        @Override
        protected void renderButton(DrawContext ctx, int mouseX, int mouseY, float delta) {
            Ui.round(ctx, getX(), getY(), width, height, 11, isHovered() ? 0xFF38327A : 0xFF28245A);
            Ui.label(ctx, name + ": " + get.getAsInt(), getX() + 11, getY() + 4, 0xFFEAF0FF);
            int track = width - 20;
            int fill = Math.round(track * (get.getAsInt() - min) / (float) (max - min));
            Ui.round(ctx, getX() + 10, getY() + 16, track, 3, 1, 0xFF4A4680);
            Ui.round(ctx, getX() + 10, getY() + 16, Math.max(3, fill), 3, 1, 0xFF99D9EA);
            Ui.round(ctx, getX() + 7 + fill, getY() + 14, 7, 7, 3, 0xFFFFFFFF);
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }

    private class Soft extends PressableWidget {
        private final Supplier<String> label, about;
        private final BooleanSupplier selected;
        private final Runnable action;
        BooleanSupplier knobState;
        float knob;
        private float hover;

        Soft(int x, int y, int w, int h, Supplier<String> label, Supplier<String> about,
             BooleanSupplier selected, Runnable action) {
            super(x, y, w, h, Text.literal(label.get()));
            this.label = label;
            this.about = about;
            this.selected = selected;
            this.action = action;
        }

        @Override
        public void onPress() {
            action.run();
            setMessage(Text.literal(label.get()));
        }

        @Override
        public void playDownSound(SoundManager manager) {
            if (Config.get.menuSound) Sounds.play(Config.get.menuFile);
        }

        @Override
        protected void renderButton(DrawContext ctx, int mouseX, int mouseY, float delta) {
            float ticks = client.getLastFrameDuration();
            hover = Ui.approach(hover, isHovered() ? 1 : 0, ticks);
            boolean active = selected.getAsBoolean();
            int base = active ? 0x5B47B8 : 0x28245A;
            int fill = 0xFF000000 | Palette.mix(base, 0x6F62D0, hover * 0.45f);
            int radius = height > 30 ? 14 : 11;
            if (active) Ui.round(ctx, getX() - 1, getY() - 1, width + 2, height + 2, radius + 1, 0xFF99D9EA);
            Ui.round(ctx, getX(), getY(), width, height, radius, fill);
            if (about != null) {
                // живой значок стиля: три фигуры кружат в правой части карточки
                double t = System.currentTimeMillis() / 800.0;
                boolean gems = label.get().equals("Кристаллы");
                for (int i = 0; i < 3; i++) {
                    double a = t + i * Math.PI * 2 / 3;
                    float x = getX() + width - 34 + (float) Math.cos(a) * 20;
                    float y = getY() + 24 + (float) Math.sin(a) * 9;
                    if (!gems) Ui.star(ctx, x, y, 8, 0xFFE6F0FF);
                    else if (i == 0) Ui.orb(ctx, x, y, 5);
                    else Ui.gem(ctx, x, y, 10);
                }
                Ui.label(ctx, label.get(), getX() + 14, getY() + 11, 0xFFFFFFFF);
                Ui.label(ctx, about.get(), getX() + 14, getY() + 28, 0xFFB9BEEA);
            } else if (knobState != null) {
                knob = Ui.approach(knob, knobState.getAsBoolean() ? 1 : 0, ticks);
                Ui.label(ctx, label.get(), getX() + 11, getY() + 7, 0xFFEAF0FF);
                Ui.round(ctx, getX() + width - 34, getY() + 5, 26, 12, 6,
                        0xFF000000 | Palette.mix(0x4A4680, 0xA349A4, knob));
                Ui.round(ctx, getX() + width - 32 + Math.round(knob * 14), getY() + 7, 8, 8, 4, 0xFFFFFFFF);
            } else {
                Ui.centered(ctx, label.get(), getX() + width / 2, getY() + 7, 0xFFEAF0FF);
            }
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }
}
