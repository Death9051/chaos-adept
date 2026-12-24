import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Анимации рельсы: пишет rail_gun.animation.json и лист кадров. Правятся здесь, а не в json; ключи, запись и позы —
 * общие с {@link BladeAnimations}.
 *
 * Запуск из корня (JDK 22+): {@code java tools/models/RailAnimations.java <assets> [лист.png]}.
 *
 * Два набора с непересекающимися костями, чтобы шли одновременно: выстрел (charge → hold → fire, feed) и сошки
 * (bipod_open держит последний кадр, bipod_close). Конец charge совпадает с началом hold и fire. С прокачкой
 * заряд короче и charge обрывается на hold, поэтому к 0,4 с поза уже почти конечная, дальше — только нарастание.
 * Барабан в конце feed возвращается в ноль рывком: повёрнутый на целую ячейку, он выглядит так же.
 */
public class RailAnimations extends RailModel {
    /** Во сколько раз вытягивается разряд при полном заряде: от коробки до конца рельс прототипа. */
    static final double SPARK = 14;

    static BladeAnimations.Anim anim(String id, String name, double length, boolean loop, double hold) {
        return BladeAnimations.anim(id, name, length, loop, hold);
    }

    static void animations() {
        // Заряд: разряд ползёт от казённика к дулу, конденсатор набухает толчками, кольцо раскручивается, ствол подаётся вперёд.
        anim("charge", "Заряд", 1, false, 0.4)
                .key("spark", "scale", 0, 1, 1, 1, 0.08, 1.2, 0.8, 1, 0.25, 1.4, 0.7, 7, 0.4, 1.3, 0.9, SPARK - 1, 0.6, 1, 0.7, SPARK - 0.6, 0.8, 1.4, 1.1, SPARK - 0.3, 1, 1.6, 1, SPARK)
                .key("capacitor", "scale", 0, 1, 1, 1, 0.2, 1.06, 1.06, 1, 0.3, 1.01, 1.01, 1, 0.5, 1.08, 1.08, 1, 0.6, 1.03, 1.03, 1,
                        0.8, 1.1, 1.1, 1, 1, 1.06, 1.06, 1)
                .key("capacitor_apex", "rotation", 0, 0, 0, 0, 0.4, 0, 0, 70, 1, 0, 0, 90)
                .key("barrel", "position", 0, 0, 0, 0, 0.4, 0, 0, -1, 1, 0, 0, -1.2)
                .key("gun", "position", 0, 0, 0, 0, 0.4, 0, 0.25, 0.8, 1, 0, 0.3, 1);
        // Заряд удерживается: разряд дрожит, кольцо крутится, оружие мелко трясёт.
        anim("hold", "Заряд удерживается", 0.4, true, 0.1)
                .key("spark", "scale", 0, 1.6, 1, SPARK, 0.1, 0.9, 1.5, SPARK - 0.6, 0.2, 1.8, 0.8, SPARK, 0.3, 1.1, 1.4, SPARK - 0.4, 0.4, 1.6, 1, SPARK)
                .key("capacitor", "scale", 0, 1.06, 1.06, 1, 0.2, 1.1, 1.1, 1, 0.4, 1.06, 1.06, 1)
                .key("capacitor_apex", "rotation", 0, 0, 0, 90, 0.4, 0, 0, 180)
                .key("barrel", "position", 0, 0, 0, -1.2, 0.4, 0, 0, -1.2)
                .key("gun", "position", 0, 0, 0.3, 1, 0.1, 0.12, 0.36, 1, 0.2, 0, 0.26, 1, 0.3, -0.12, 0.34, 1, 0.4, 0, 0.3, 1);
        // Выстрел: разряд срывается с дула, ствол откатывается раньше оружия, потом всё возвращается.
        anim("fire", "Выстрел", 0.4, false, 0.06)
                .key("spark", "scale", 0, 1.6, 1, SPARK, 0.03, 3.4, 2, 20, 0.08, 2, 1.2, 19, 0.14, 0.4, 0.4, 16, 0.16, 1, 1, 1)
                .key("capacitor", "scale", 0, 1.06, 1.06, 1, 0.05, 1.16, 1.16, 1, 0.12, 0.94, 0.94, 1, 0.3, 1, 1, 1)
                .key("capacitor_apex", "rotation", 0, 0, 0, 90, 0.4, 0, 0, 0)
                .key("capacitor_apex", "position", 0, 0, 0, 0, 0.05, 0, 0, -5, 0.3, 0, 0, 0)
                .key("barrel", "position", 0, 0, 0, -1.2, 0.05, 0, 0, 5, 0.25, 0, 0, 0)
                .key("gun", "rotation", 0, 0, 0, 0, 0.07, -5, 0, 0, 0.2, -2, 0, 0, 0.4, 0, 0, 0)
                .key("gun", "position", 0, 0, 0.3, 1, 0.06, 0, 0.6, 5, 0.2, 0, 0.2, 2, 0.4, 0, 0, 0);
        // Подача болта: рычаг назад, барабан на ячейку, болт входит в коробку слева.
        BladeAnimations.Anim feed = anim("feed", "Подача болта", 0.4, false, 0.16)
                .key("bolt", "scale", 0, 1, 1, 1, 0.007, 0.01, 0.01, 0.01, 0.053, 0.01, 0.01, 0.01, 0.107, 1.9, 1.9, 1.3, 0.24, 1.9, 1.9, 1.3, 0.307, 1, 1, 1)
                .key("bolt", "position", 0, 0, 0, 0, 0.053, 9, 1, 0, 0.173, 8, 1, 0, 0.28, 0, 0, 0)
                .key("breech_add1", "position", 0, 0, 0, 0, 0.093, 0, 0, 4, 0.24, 0, 0, 4, 0.307, 0, 0, -0.6, 0.347, 0, 0, 0)
                .key("gun", "rotation", 0, 0, 0, 0, 0.093, 3, 0, -8, 0.267, 3, 0, -8, 0.307, 1, 0, -6, 0.4, 0, 0, 0);
        for (int step = 1; step <= 3; step++) {
            double turn = 360.0 / (step + 1);
            feed.key("breech_base" + step + "_drum", "rotation", 0, 0, 0, 0, 0.08, 0, 0, 0, 0.227, 0, 0, turn * 1.06, 0.267, 0, 0, turn, 0.387, 0, 0, turn, 0.388, 0, 0, 0);
        }
        // Сошки: сложены вперёд вдоль ствола, встают вниз и в стороны.
        legs(anim("bipod_open", "Сошки раскладываются", 0.3, false, 0.1), 0, 0, 0.2, 1.08, 0.3, 1);
        legs(anim("bipod_close", "Сошки складываются", 0.3, false, 0.15), 0, 1, 0.24, -0.04, 0.3, 0);
    }

    /** Ноги сошек: пары «время, доля раскрытия». */
    static void legs(BladeAnimations.Anim a, double... v) {
        for (int side : new int[]{1, -1}) {
            double[] keys = new double[v.length * 2];
            for (int i = 0; i < v.length; i += 2) {
                keys[i * 2] = v[i];
                keys[i * 2 + 1] = 84 * v[i + 1];
                keys[i * 2 + 2] = 0;
                keys[i * 2 + 3] = -16 * side * v[i + 1];
            }
            a.key(side > 0 ? "stabilizer_apex_l" : "stabilizer_apex_r", "rotation", keys);
        }
    }

    public static void main(String[] args) throws IOException {
        Path assets = Path.of(args.length > 0 ? args[0] : "core/src/main/resources/assets/adept_core");
        setup();
        animations();
        for (BladeAnimations.Anim a : BladeAnimations.ANIMS) {
            for (String bone : a.bones().keySet()) {
                if (!BONES.containsKey(bone)) {
                    throw new IllegalStateException(a.id() + ": нет кости " + bone);
                }
            }
        }
        Files.writeString(assets.resolve("animations/item/rail_gun.animation.json"), BladeAnimations.json(), StandardCharsets.UTF_8);
        System.out.println("Анимаций: " + BladeAnimations.ANIMS.size());
        if (args.length > 1) {
            Look firing = PROTO.with(1, 0, 0, true), loading = PROTO.with(3, 3, 1, false);
            Map<String, Look> looks = Map.of("feed", loading, "bipod_open", FULL, "bipod_close", FULL);
            List<BladeAnimations.Anim> shown = BladeAnimations.ANIMS.stream().filter(a -> a.hold() > 0).toList();
            int cw = 330, ch = 210, frames = 5;
            BufferedImage out = new BufferedImage(cw * frames, 34 + ch * shown.size(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = canvas(out, "Рельса: анимации по кадрам");
            for (int r = 0; r < shown.size(); r++) {
                BladeAnimations.Anim a = shown.get(r);
                double[] times = {0, a.hold() / 2, a.hold(), (a.hold() + a.length()) / 2, a.length()};
                for (int i = 0; i < frames; i++) {
                    POSE = BladeAnimations.pose(a, times[i]);
                    g.drawImage(shot(looks.getOrDefault(a.id(), firing), turnView(0, 12, 118), 3.3, cw - 2, ch - 2), i * cw, 34 + r * ch, null);
                    g.setColor(i == 0 ? INK : new Color(0x9A9080));
                    g.drawString((i == 0 ? a.name() + ", " : "") + String.format(Locale.ROOT, "%.2f с", times[i]), i * cw + 8, 34 + r * ch + 17);
                }
            }
            g.dispose();
            ImageIO.write(out, "png", Path.of(args[1]).toFile());
        }
    }
}
