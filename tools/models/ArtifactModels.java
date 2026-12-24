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
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Модели одиночных артефактов (GeckoLib): ключ к базе, резонатор, накопитель, котёл душ, лагерь. Облик один — прототип
 * («Внешний вид» в docs/artifacts.md), сегментов пока нет. Инструменты и палитры — в {@link GaussModel}.
 *
 * Модели малы нарочно: в слоте 16×16 деталь тоньше 2 единиц пропадает, поэтому 3–5 крупных форм, светлый основной тон
 * и один акцент. Лицо смотрит в −Z. Преобразования показа считаются по габаритам, размер в руке у всех один.
 *
 * Запуск из корня: java tools/models/ArtifactModels.java core/src/main/resources/assets/adept_core [лист.png]
 */
public class ArtifactModels extends GaussModel {
    /** Артефакт: id, подпись, форма, наклон, поворот и крен в слоте. */
    record Artifact(String id, String label, Runnable shape, double pitch, double yaw, double roll) {
    }

    static final List<Artifact> ARTIFACTS = List.of(
            new Artifact("key", "Ключ к базе", ArtifactModels::key, 10, 160, -45),
            new Artifact("resonator", "Резонатор", ArtifactModels::resonator, 12, 155, 0),
            new Artifact("accumulator", "Накопитель", ArtifactModels::accumulator, 18, 155, 0),
            new Artifact("soul_cauldron", "Котёл душ", ArtifactModels::cauldron, 24, 155, 0),
            new Artifact("camp", "Лагерь", ArtifactModels::camp, 28, 145, 0));

    /** Восьмигранное кольцо лицом к −Z: радиус до середины бруска, толщина t, глубина d. */
    static void ring(Mat m, double cx, double cy, double radius, int len, int t, double z, int d) {
        for (int k = 0; k < 8; k++) {
            double a = Math.toRadians(45 * k);
            Cube q = box(m, cx + radius * Math.cos(a) - t / 2.0, cy + radius * Math.sin(a) - len / 2.0, z + (k % 2) * 0.02, t, len, d);
            q.round = true;
            if (k % 4 != 0) {
                // У файла geo угол вокруг Z обратный (см. turnAxis).
                q.rotZ(-45 * k);
            }
        }
    }

    /** Циферблат: латунный обод, светлая эмаль, красная стрелка. */
    static void dial(double cx, double cy, double z, int D, int a) {
        oct(Mat.BRASS, D, a, cx, cy, z, 2);
        oct(Mat.ENAMEL, D - 2, a - 1, cx, cy, z - 0.6, 1);
        box(Mat.LAMP, cx - 0.2, cy - 0.7, z - 1.2, 1, 3, 1).rotZ(-35);
    }

    static void key() {
        // Головка-кольцо с кристаллом, рунный воротник, стержень и две крупные бородки.
        ring(Mat.BRASS, 0, 19, 6, 6, 3, -2, 4);
        box(Mat.CRYSTAL, -2.5, 16.5, -1.5, 5, 5, 3).rotZ(45);
        cz(Mat.STEEL, 6, 9.5, 3, 5);
        cz(Mat.BRASS, 3, -4, 14, 3);
        box(Mat.BRASS, 1.4, -3.5, -1.4, 5, 3, 3);
        box(Mat.BRASS, 1.4, 1.5, -1.4, 4, 3, 3);
    }

    /** Куб, центрированный по X и Z. */
    static Cube cz(Mat m, int w, double y, int h, int d) {
        return box(m, -w / 2.0, y, -d / 2.0, w, h, d);
    }

    static void resonator() {
        // Камертон: два зубца на перемычке, под ней корпус с индикатором, рукоять с катушкой.
        both(Mat.COPPER, 4, 13, -2.5, 5, 10, 5);
        c(Mat.COPPER, 18, 9.2, 4, -2.5, 5).inflate(0.05);
        cz(Mat.STEEL, 13, -1, 11, 7);
        dial(0, 4.5, -4.8, 10, 4);
        octY(Mat.COPPER, 8, 3, 0, -4, 0, 3);
        octY(Mat.LEATHER, 6, 2, 0, -8, 0, 4);
    }

    static void accumulator() {
        // Две колбы в стальных торцах, медная шина сверху, ремень посередине.
        for (int s = -1; s <= 1; s += 2) {
            octY(s < 0 ? Mat.FLASK_RED : Mat.FLASK_MANA, 8, 3, s * 5, 3, 0, 14);
        }
        cz(Mat.STEEL, 20, 0, 4, 10);
        cz(Mat.STEEL, 20, 16.5, 3, 10);
        cz(Mat.COPPER, 14, 19.3, 3, 4);
        cz(Mat.LEATHER, 20, 8, 3, 9);
        c(Mat.BRASS, 4, 7.5, 4, -5.2, 2);
    }

    static void cauldron() {
        // Пузатый котёл на ножках, пламя над краем, манометр спереди и медная труба сбоку.
        octY(Mat.STEEL, 14, 6, 0, 2, 0, 3);
        octY(Mat.STEEL, 18, 7, 0, 4.5, 0, 7);
        octY(Mat.GUNMETAL, 20, 8, 0, 11, 0, 3);
        for (int i = 0; i < 4; i++) {
            box(Mat.GUNMETAL, (i & 1) == 0 ? -7 : 4, -1, (i & 2) == 0 ? -7 : 4, 3, 5, 3);
        }
        octY(Mat.FLAME, 12, 5, 0, 13, 0, 3);
        box(Mat.FLAME, -5, 15.5, -2, 4, 4, 4);
        box(Mat.FLAME, -1.5, 15.4, -1.5, 4, 8, 4);
        box(Mat.FLAME, 2, 15.3, -1, 3, 5, 3);
        dial(0, 7.5, -10.4, 7, 3);
        box(Mat.COPPER, -12, 5, -1.5, 4, 3, 3);
        box(Mat.COPPER, -13, 5.1, -1.6, 3, 11, 3);
        box(Mat.COPPER, -12.9, 14, -1.55, 5, 3, 3);
    }

    static void camp() {
        // Стальная площадка, в центре установка с большим кристаллом, по углам рунные столбы.
        cz(Mat.STEEL, 24, 0, 3, 24);
        octY(Mat.STEEL, 12, 5, 0, 3, 0, 4);
        octY(Mat.BRASS, 9, 4, 0, 7, 0, 2);
        cz(Mat.CRYSTAL, 6, 9, 9, 6);
        cz(Mat.CRYSTAL, 4, 18, 3, 4);
        for (int i = 0; i < 4; i++) {
            double x = (i & 1) == 0 ? -11.5 : 7.5, z = (i & 2) == 0 ? -11.5 : 7.5;
            box(Mat.BRASS, x, 3, z, 4, 8, 4);
            box(Mat.CRYSTAL, x + 0.5, 11, z + 0.5, 3, 3, 3);
        }
    }

    /** Габарит модели на экране в координатах файла: {середина x, y, z, размер по большей стороне}. */
    static double[] frame(double pitch, double yaw, double roll) {
        POSE = roll == 0 ? Map.of() : Map.of("artifact", new double[]{0, 0, roll, 0, 0, 0, 1, 1, 1});
        double cy = Math.cos(Math.toRadians(-yaw)), sy = Math.sin(Math.toRadians(-yaw));
        double cp = Math.cos(Math.toRadians(pitch)), sp = Math.sin(Math.toRadians(pitch));
        double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9};
        for (Cube q : CUBES) {
            for (int i = 0; i < 8; i++) {
                double[] p = posed(q.bone, turn(q, q.x + ((i & 1) == 0 ? 0 : q.w), q.y + ((i & 2) == 0 ? 0 : q.h), q.z + ((i & 4) == 0 ? 0 : q.d), true));
                double[] v = rot(p[0], p[1], p[2], cy, sy, cp, sp);
                for (int a = 0; a < 3; a++) {
                    lo[a] = Math.min(lo[a], v[a]);
                    hi[a] = Math.max(hi[a], v[a]);
                }
            }
        }
        return new double[]{(lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2, Math.max(hi[0] - lo[0], hi[1] - lo[1])};
    }

    static String transform(String name, double pitch, double yaw, double roll, double size, double dx, double dy, double dz) {
        double[] f = frame(pitch, yaw, roll);
        double s = size / f[3];
        // В игре модель отражена по X.
        return String.format(Locale.ROOT, "    \"%s\": {\"rotation\": [%.0f, %.0f, %.0f], \"translation\": [%.2f, %.2f, %.2f], \"scale\": [%.3f, %.3f, %.3f]}",
                name, pitch, yaw, roll, dx + s * f[0], dy - s * f[1], dz - s * f[2], s, s, s);
    }

    /** Кадр слота в игре: сторона size точек, предмет занимает 15,5 из 16. */
    static BufferedImage slot(Artifact a, int size) {
        double[] f = frame(a.pitch, a.yaw, a.roll);
        double cy = Math.cos(Math.toRadians(-a.yaw)), sy = Math.sin(Math.toRadians(-a.yaw));
        double cp = Math.cos(Math.toRadians(a.pitch)), sp = Math.sin(Math.toRadians(a.pitch));
        double y = f[1] * cp + f[2] * sp, z1 = -f[1] * sp + f[2] * cp;
        CENTER = new double[]{f[0] * cy - z1 * sy, y, f[0] * sy + z1 * cy};
        BufferedImage view = render(Look.of(0, 0, false), -a.yaw, a.pitch, size * 15.5 / 16 / f[3], size, size);
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int v = 0; v < size; v++) {
            int g = 0x16 + v * 0x0C / size, bg = g << 16 | g << 8 | g + 6;
            for (int u = 0; u < size; u++) {
                int rgb = view.getRGB(size - 1 - u, v) & 0xFFFFFF;
                out.setRGB(u, v, rgb == bg ? 0x8B8B8B : rgb);
            }
        }
        return out;
    }

    public static void main(String[] args) throws IOException {
        Path assets = Path.of(args[0]);
        SEGMENTS = new String[0];
        FRONT_TONE = 1;
        LIGHT = true;
        int cell = 260;
        BufferedImage sheet = new BufferedImage(20 + (cell + 10) * ARTIFACTS.size(), cell + 230, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0xC6C6C6));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        for (int i = 0; i < ARTIFACTS.size(); i++) {
            Artifact a = ARTIFACTS.get(i);
            CUBES.clear();
            BONES.clear();
            NAME = a.id;
            bone("artifact", null, 0, 0, 0);
            a.shape.run();
            pack();
            paintTextures();
            System.out.println(a.label + ": кубов " + CUBES.size() + ", текстура " + texW + "×" + texH);
            checkCoplanar();
            Files.writeString(assets.resolve("geo/item/" + a.id + ".geo.json"), geoJson(), StandardCharsets.UTF_8);
            ImageIO.write(texture, "png", assets.resolve("textures/artifact/" + a.id + ".png").toFile());
            ImageIO.write(glowmask, "png", assets.resolve("textures/artifact/" + a.id + "_glowmask.png").toFile());
            List<String> display = new ArrayList<>(List.of(
                    transform("gui", a.pitch, a.yaw, a.roll, 15.5, 0, 0, 0),
                    transform("ground", 0, 0, 0, 8, 0, 3, 0),
                    transform("fixed", 0, 180, 0, 13, 0, 0, 0)));
            for (String hand : List.of("righthand", "lefthand")) {
                display.add(transform("thirdperson_" + hand, 0, 180, 0, 7, 0, 3, 1));
                display.add(transform("firstperson_" + hand, 0, 155, 0, FIRST_PERSON, 0.5, 2.5, 0));
            }
            Files.writeString(assets.resolve("models/item/" + a.id + ".json"), "{\n  \"parent\": \"minecraft:builtin/entity\",\n  \"gui_light\": \"front\",\n  \"display\": {\n"
                    + String.join(",\n", display) + "\n  }\n}\n", StandardCharsets.UTF_8);
            int x = 10 + i * (cell + 10);
            g.setColor(new Color(0x26262B));
            g.drawString(a.label, x, 20);
            g.drawImage(slot(a, cell), x, 30, null);
            // Как в игре: 32 точки на слот без сглаживания, рядом увеличенный вчетверо.
            BufferedImage real = slot(a, 32);
            g.drawImage(real, x, cell + 60, null);
            g.drawImage(real, x + 50, cell + 60, 128, 128, null);
        }
        g.drawString("В слоте 32×32 точки и тот же кадр ×4", 10, cell + 50);
        g.dispose();
        if (args.length > 1) {
            ImageIO.write(sheet, "png", Path.of(args[1]).toFile());
        }
    }
}
