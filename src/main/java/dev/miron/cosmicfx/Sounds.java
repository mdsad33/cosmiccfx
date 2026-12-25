package dev.miron.cosmicfx;

import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundCategory;
import org.lwjgl.BufferUtils;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.system.libc.LibCStdlib;

import javax.sound.sampled.*;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Свои звуки: WAV и OGG. Пустое имя файла = встроенный приглушённый щелчок. */
public class Sounds {
    private record Pcm(AudioFormat format, byte[] data) {}

    private static final ExecutorService THREAD = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "cosmicfx-sound");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicInteger PLAYING = new AtomicInteger();
    private static final long MAX_BYTES = 2_000_000;

    public static void play(String name) {
        float master = MinecraftClient.getInstance().options.getSoundVolume(SoundCategory.MASTER);
        float gain = Config.get.volume / 100f * master;
        if (gain <= 0) return;
        THREAD.execute(() -> {
            if (PLAYING.get() >= 6) return;
            try {
                Pcm pcm = name.isEmpty() ? click() : decode(Config.SOUNDS.resolve(name));
                byte[] data = pcm.data().clone();
                ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
                for (int i = 0; i + 1 < data.length; i += 2) b.putShort(i, (short) (b.getShort(i) * gain));
                Clip clip = AudioSystem.getClip();
                clip.open(pcm.format(), data, 0, data.length - data.length % pcm.format().getFrameSize());
                PLAYING.incrementAndGet();
                clip.addLineListener(ev -> {
                    if (ev.getType() == LineEvent.Type.STOP) {
                        PLAYING.decrementAndGet();
                        THREAD.execute(clip::close);
                    }
                });
                clip.start();
            } catch (Exception e) {
                System.err.println("[CosmicFX] Не удалось проиграть звук: " + e);
            }
        });
    }

    /** Копирует выбранный файл в папку мода. Возвращает имя или бросает понятную ошибку. */
    public static String importFile(Path source) throws IOException {
        String name = source.getFileName().toString();
        String lower = name.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".wav") && !lower.endsWith(".ogg")) throw new IOException("Нужен файл WAV или OGG");
        if (Files.size(source) > MAX_BYTES) throw new IOException("Файл больше 2 МБ");
        try {
            decode(source);
        } catch (Exception e) {
            throw new IOException("Файл не читается");
        }
        Files.createDirectories(Config.SOUNDS);
        Path target = Config.SOUNDS.resolve(name);
        if (!source.toAbsolutePath().equals(target.toAbsolutePath())) {
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return name;
    }

    private static Pcm decode(Path file) throws Exception {
        byte[] bytes = Files.readAllBytes(file);
        if (file.toString().toLowerCase(Locale.ROOT).endsWith(".ogg")) return ogg(bytes);
        try (AudioInputStream in = AudioSystem.getAudioInputStream(new ByteArrayInputStream(bytes))) {
            AudioFormat f = in.getFormat();
            AudioFormat target = new AudioFormat(f.getSampleRate(), 16, f.getChannels(), true, false);
            try (AudioInputStream converted = AudioSystem.getAudioInputStream(target, in)) {
                return new Pcm(target, converted.readAllBytes());
            }
        }
    }

    private static Pcm ogg(byte[] bytes) throws IOException {
        ByteBuffer input = BufferUtils.createByteBuffer(bytes.length);
        input.put(bytes).flip();
        IntBuffer channels = BufferUtils.createIntBuffer(1);
        IntBuffer rate = BufferUtils.createIntBuffer(1);
        ShortBuffer samples = STBVorbis.stb_vorbis_decode_memory(input, channels, rate);
        if (samples == null) throw new IOException("bad ogg");
        try {
            ByteBuffer out = ByteBuffer.allocate(samples.remaining() * 2).order(ByteOrder.LITTLE_ENDIAN);
            out.asShortBuffer().put(samples.duplicate());
            return new Pcm(new AudioFormat(rate.get(0), 16, channels.get(0), true, false), out.array());
        } finally {
            LibCStdlib.free(samples);
        }
    }

    /** Глухой короткий щелчок: низкий тон + отфильтрованный шум. */
    private static Pcm click() {
        int rate = 44100;
        int n = rate * 70 / 1000;
        ByteBuffer out = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN);
        Random random = new Random(7);
        double low = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / rate;
            low += 0.12 * (random.nextDouble() * 2 - 1 - low); // фильтр низких частот
            double tone = Math.sin(2 * Math.PI * (380 - 1800 * t) * t);
            double env = Math.min(1, i / 40.0) * Math.exp(-t * 90);
            double v = Math.max(-1, Math.min(1, (tone * 0.7 + low * 1.2) * env));
            out.putShort((short) (v * 26000));
        }
        return new Pcm(new AudioFormat(rate, 16, 1, true, false), out.array());
    }
}
