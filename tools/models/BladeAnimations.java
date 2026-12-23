import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Анимации энергоклинка: пишет energy_blade.animation.json и лист кадров. Правятся здесь, а не в json.
 *
 * Запуск из корня (JDK 22+): {@code java tools/models/BladeAnimations.java <assets> [лист.png]}.
 *
 * Движутся части клинка и поле лезвия, а не весь предмет: рукой уже машет ванильный взмах, и поворот предмета
 * поверх него сбивал бы удар. Поле отстаёт от взмаха и догоняет его, гарда проворачивается, гнёзда фокусов
 * крутятся на силовых ударах. Время — секунды; {@code hold} — середина движения, её снимают сцены автотеста
 * ({@code GaussScenes}, те же числа в тиках).
 */
public class BladeAnimations extends BladeModel {
    /** Ключ: время и значение x, y, z. */
    record Key(double t, double x, double y, double z) {
    }

    record Anim(String id, String name, double length, boolean loop, double hold, Map<String, Map<String, List<Key>>> bones) {
        Anim key(String bone, String channel, double... v) {
            List<Key> keys = new ArrayList<>();
            for (int i = 0; i < v.length; i += 4) {
                keys.add(new Key(v[i], v[i + 1], v[i + 2], v[i + 3]));
            }
            bones.computeIfAbsent(bone, b -> new LinkedHashMap<>()).put(channel, keys);
            return this;
        }

        /** Поле лезвия — у каждой ступени своё, движутся все одинаково (видно одно); с ним светящиеся кромки. */
        Anim field(String channel, double... v) {
            for (int i = 0; i < 4; i++) {
                key("emitter_base" + i + "_field", channel, v);
            }
            key("emitter_add2", channel, v);
            key("emitter_add3", channel, v);
            return this;
        }
    }

    static final List<Anim> ANIMS = new ArrayList<>();

    static Anim anim(String id, String name, double length, boolean loop, double hold) {
        Anim a = new Anim(id, name, length, loop, hold, new LinkedHashMap<>());
        ANIMS.add(a);
        return a;
    }

    /** Обычный удар серии: side = 1 — слева направо, -1 — обратно. */
    static void swing(String id, String name, int side) {
        anim(id, name, 0.3, false, 0.12)
                .field("rotation", 0, 0, 0, 0, 0.04, 0, 0, 8 * side, 0.12, 0, 0, -20 * side, 0.2, 0, 0, 5 * side, 0.3, 0, 0, 0)
                .field("scale", 0, 1, 1, 1, 0.12, 1.5, 1.12, 1.6, 0.3, 1, 1, 1)
                .key("drive", "rotation", 0, 0, 0, 0, 0.12, 0, 32 * side, 0, 0.3, 0, 0, 0)
                .key("emitter", "position", 0, 0, 0, 0, 0.12, 0, 1.2, 0, 0.3, 0, 0, 0)
                .key("battery", "position", 0, 0, 0, 0, 0.12, 0, -1, 0, 0.3, 0, 0, 0);
    }

    static void animations() {
        anim("ignite", "Включение", 0.35, false, 0.12)
                .field("scale", 0, 1, 0, 1, 0.25, 1.15, 1.05, 1, 0.35, 1, 1, 1);
        Anim idle = anim("idle", "Покой", 1.2, true, 0);
        idle.key("emitter_base0_field", "scale", 0, 1, 1, 1, 0.15, 1.2, 0.97, 1, 0.3, 0.9, 1.02, 1, 0.6, 1.15, 0.98, 1, 0.9, 0.95, 1.01, 1, 1.2, 1, 1, 1);
        idle.key("emitter_base1_field", "scale", 0, 1, 1, 1, 0.6, 1.06, 1, 1, 1.2, 1, 1, 1);
        idle.key("emitter_base2_field", "scale", 0, 1, 1, 1, 0.6, 1.04, 1, 1, 1.2, 1, 1, 1);
        idle.key("emitter_base3_field", "scale", 0, 1, 1, 1, 0.6, 1.03, 1, 1, 1.2, 1, 1, 1);

        swing("swing1", "Удар 1", 1);
        swing("swing2", "Удар 2", -1);
        // Последний удар серии: шире и длиннее, гнёзда фокусов делают оборот, гарда выезжает.
        anim("finish", "Пятый удар", 0.45, false, 0.2)
                .field("rotation", 0, 0, 0, 0, 0.08, 0, 0, 16, 0.2, 0, 0, -26, 0.32, 0, 0, 6, 0.45, 0, 0, 0)
                .field("scale", 0, 1, 1, 1, 0.08, 0.8, 0.9, 0.8, 0.2, 2.1, 1.28, 2.2, 0.45, 1, 1, 1)
                .key("focus", "rotation", 0, 0, 0, 0, 0.45, 0, 360, 0)
                .key("drive", "position", 0, 0, 0, 0, 0.2, 0, -1.6, 0, 0.45, 0, 0, 0)
                .key("drive", "rotation", 0, 0, 0, 0, 0.2, 0, 50, 0, 0.45, 0, 0, 0)
                .key("emitter", "position", 0, 0, 0, 0, 0.2, 0, 2, 0, 0.45, 0, 0, 0)
                .key("battery", "position", 0, 0, 0, 0, 0.2, 0, -1.6, 0, 0.45, 0, 0, 0);
        // «Волна поля»: поле сжимается, срывается с эмиттера широким серпом, новое вырастает на его месте.
        anim("wave", "Волна поля", 0.65, false, 0.26)
                .field("position", 0, 0, 0, 0, 0.12, 0, 0, 0, 0.26, 0, 14, 0, 0.4, 0, 44, 0, 0.41, 0, 0, 0, 0.65, 0, 0, 0)
                .field("scale", 0, 1, 1, 1, 0.12, 1.5, 0.55, 1.6, 0.26, 4.2, 0.42, 1.6, 0.4, 5.5, 0.05, 0.4, 0.41, 1, 0, 1, 0.58, 1.15, 1.06, 1, 0.65, 1, 1, 1)
                .key("focus", "rotation", 0, 0, 0, 0, 0.4, 0, 360, 0, 0.65, 0, 360, 0)
                .key("emitter", "position", 0, 0, 0, 0, 0.12, 0, -1, 0, 0.26, 0, 2, 0, 0.65, 0, 0, 0)
                .key("drive", "position", 0, 0, 0, 0, 0.26, 0, -2, 0, 0.65, 0, 0, 0)
                .key("sync", "scale", 0, 1, 1, 1, 0.26, 1.3, 1, 1.3, 0.65, 1, 1, 1);
        // Рывок: поле вытягивается в иглу и отстаёт назад, гарда и навершие прижаты к рукояти.
        anim("dash", "Рывок", 0.4, false, 0.14)
                .field("rotation", 0, 0, 0, 0, 0.14, 14, 0, 0, 0.26, -4, 0, 0, 0.4, 0, 0, 0)
                .field("scale", 0, 1, 1, 1, 0.14, 0.55, 1.45, 0.6, 0.26, 1.25, 0.95, 1.2, 0.4, 1, 1, 1)
                .key("drive", "position", 0, 0, 0, 0, 0.14, 0, -3, 0, 0.4, 0, 0, 0)
                .key("drive", "scale", 0, 1, 1, 1, 0.14, 0.75, 1, 1.35, 0.4, 1, 1, 1)
                .key("battery", "scale", 0, 1, 1, 1, 0.14, 1.3, 0.8, 1.3, 0.4, 1, 1, 1)
                .key("contour", "position", 0, 0, 0, 0, 0.14, 0, 0, 1, 0.4, 0, 0, 0);
        // Перегрузка: заряд поднимается по рукояти снизу вверх, узлы проворачиваются, поле гаснет и бьёт вдвое длиннее.
        anim("overload", "Перегрузка", 0.8, false, 0.5)
                .key("battery", "scale", 0, 1, 1, 1, 0.12, 1.4, 1.15, 1.4, 0.3, 0.9, 1, 0.9, 0.8, 1, 1, 1)
                .key("contour", "scale", 0.05, 1, 1, 1, 0.22, 1.5, 1.1, 1.5, 0.4, 1, 1, 1)
                .key("sync", "rotation", 0, 0, 0, 0, 0.8, 0, 360, 0)
                .key("sync", "scale", 0.12, 1, 1, 1, 0.3, 1.35, 1, 1.35, 0.6, 1, 1, 1)
                .key("drive", "rotation", 0, 0, 0, 0, 0.2, 0, 0, 0, 0.5, 0, 180, 0, 0.8, 0, 360, 0)
                .key("focus", "rotation", 0, 0, 0, 0, 0.8, 0, -360, 0)
                .key("emitter", "position", 0, 0, 0, 0, 0.25, 0, -1.5, 0, 0.5, 0, 2.5, 0, 0.8, 0, 0, 0)
                .field("scale", 0, 1, 1, 1, 0.25, 0.5, 0.15, 0.5, 0.5, 2.3, 2.05, 2.4, 0.8, 1.35, 1.8, 1.35);
        // Пока перегрузка держится, лезвие остаётся длинным и дрожит.
        anim("overdrive", "Перегрузка держится", 0.4, true, 0)
                .field("scale", 0, 1.35, 1.8, 1.35, 0.1, 1.55, 1.76, 1.5, 0.2, 1.3, 1.84, 1.3, 0.3, 1.5, 1.79, 1.5, 0.4, 1.35, 1.8, 1.35);
    }

    static double[] at(List<Key> keys, double t) {
        Key a = keys.getFirst();
        for (Key b : keys) {
            if (b.t >= t) {
                double k = b.t == a.t ? 1 : Math.max(0, (t - a.t) / (b.t - a.t));
                return new double[]{a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k, a.z + (b.z - a.z) * k};
            }
            a = b;
        }
        return new double[]{a.x, a.y, a.z};
    }

    static Map<String, double[]> pose(Anim anim, double t) {
        Map<String, double[]> out = new HashMap<>();
        anim.bones.forEach((bone, channels) -> {
            double[] v = {0, 0, 0, 0, 0, 0, 1, 1, 1};
            channels.forEach((channel, keys) -> System.arraycopy(at(keys, t), 0, v,
                    channel.equals("rotation") ? 0 : channel.equals("position") ? 3 : 6, 3));
            out.put(bone, v);
        });
        return out;
    }

    static String json() {
        StringBuilder s = new StringBuilder("{\n  \"format_version\": \"1.8.0\",\n  \"animations\": {\n");
        for (int i = 0; i < ANIMS.size(); i++) {
            Anim a = ANIMS.get(i);
            s.append("    \"").append(a.id).append("\": {\n").append(a.loop ? "      \"loop\": true,\n" : "")
                    .append("      \"animation_length\": ").append(num(a.length)).append(",\n      \"bones\": {\n");
            int n = 0;
            for (var bone : a.bones.entrySet()) {
                s.append("        \"").append(bone.getKey()).append("\": {");
                int m = 0;
                for (var channel : bone.getValue().entrySet()) {
                    s.append(m++ > 0 ? ", " : "").append("\"").append(channel.getKey()).append("\": {");
                    int k = 0;
                    for (Key key : channel.getValue()) {
                        s.append(k++ > 0 ? ", " : "").append(String.format(Locale.ROOT, "\"%s\": [%s, %s, %s]",
                                key.t == Math.rint(key.t) ? num(key.t) + ".0" : num(key.t), num(key.x), num(key.y), num(key.z)));
                    }
                    s.append("}");
                }
                s.append("}").append(++n < a.bones.size() ? ",\n" : "\n");
            }
            s.append("      }\n    }").append(i < ANIMS.size() - 1 ? ",\n" : "\n");
        }
        return s.append("  }\n}\n").toString();
    }

    public static void main(String[] args) throws IOException {
        Path assets = Path.of(args.length > 0 ? args[0] : "core/src/main/resources/assets/adept_core");
        NAME = "energy_blade";
        SEGMENTS = new String[]{"emitter", "drive", "battery", "focus", "contour", "sync"};
        CENTER = new double[]{0, 44, 0};
        buildBlade();
        pack();
        animations();
        for (Anim a : ANIMS) {
            for (String bone : a.bones.keySet()) {
                if (!BONES.containsKey(bone)) {
                    throw new IllegalStateException(a.id + ": нет кости " + bone);
                }
            }
        }
        Files.writeString(assets.resolve("animations/item/energy_blade.animation.json"), json(), StandardCharsets.UTF_8);
        System.out.println("Анимаций: " + ANIMS.size());
        if (args.length > 1) {
            List<Anim> shown = ANIMS.stream().filter(a -> a.hold > 0 && !a.id.equals("ignite")).toList();
            int cw = 170, ch = 380, left = 110, frames = 6;
            BufferedImage out = new BufferedImage(left + cw * frames, 30 + ch * shown.size(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(new Color(0x1A1720));
            g.fillRect(0, 0, out.getWidth(), out.getHeight());
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
            for (int r = 0; r < shown.size(); r++) {
                Anim a = shown.get(r);
                g.setColor(new Color(0xE8E0D0));
                g.drawString(a.name, 8, 30 + r * ch + 24);
                double[] times = {0, a.hold / 2, a.hold, (a.hold * 2 + a.length) / 3, (a.hold + a.length * 2) / 3, a.length};
                for (int i = 0; i < frames; i++) {
                    POSE = pose(a, times[i]);
                    g.drawImage(render(Look.of(3, 3, true), 205, 12, 2.7, cw - 2, ch - 2), left + i * cw, 30 + r * ch, null);
                    g.setColor(i == 2 ? new Color(0xF6D488) : new Color(0x9A9080));
                    g.drawString(String.format(Locale.ROOT, "%.2f с%s", times[i], i == 2 ? " — кадр сцены" : ""), left + i * cw + 6, 30 + r * ch + 16);
                }
            }
            g.dispose();
            ImageIO.write(out, "png", Path.of(args[1]).toFile());
        }
    }
}
