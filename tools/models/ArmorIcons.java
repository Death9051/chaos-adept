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

/**
 * Тяжёлая броня в слоте, в руке и на земле: модели предметов heavy_helmet, heavy_chestplate, heavy_leggings.
 * Рисует предметы ядро (HeavyPartRenderer) той же моделью, что на игроке; здесь считаются только преобразования показа:
 * часть вписывается в слот по габаритам своих кубов, ракурс три четверти. Размер один на все ступени.
 *
 * Запуск из корня репозитория: java tools/models/ArmorIcons.java core/src/main/resources/assets/adept_core [лист.png]
 */
public class ArmorIcons extends ArmorModel {
    /** Предмет: id, сегменты модели, наклон и поворот в слоте. */
    record Icon(String id, String label, List<String> segments, double pitch, double yaw) {
    }

    static final List<Icon> ICONS = List.of(
            new Icon("heavy_helmet", "Шлем", List.of("helmet"), 14, 150),
            new Icon("heavy_chestplate", "Нагрудник", List.of("chest", "arms", "reactor", "rune"), 14, 150),
            new Icon("heavy_leggings", "Ноги", List.of("legs"), 14, 150));

    /** Габарит части на экране при таком ракурсе: левый, правый, нижний, верхний край, в пикселях модели. */
    static double[] extent(List<Cube> cubes, double pitch, double yaw) {
        double cy = Math.cos(Math.toRadians(yaw)), sy = Math.sin(Math.toRadians(yaw));
        double cp = Math.cos(Math.toRadians(pitch)), sp = Math.sin(Math.toRadians(pitch));
        double[] e = {1e9, -1e9, 1e9, -1e9};
        for (Cube q : cubes) {
            double k = q.inflate;
            for (int i = 0; i < 8; i++) {
                double[] p = turn(q, (i & 1) == 0 ? q.x - k : q.x + q.w + k, (i & 2) == 0 ? q.y - k : q.y + q.h + k,
                        (i & 4) == 0 ? q.z - k : q.z + q.d + k, true);
                // GeckoLib при загрузке отражает модель по X; единица модели — половина пикселя.
                double[] v = rot(-p[0] / 2, p[1] / 2, p[2] / 2, cy, sy, cp, sp);
                e[0] = Math.min(e[0], v[0]);
                e[1] = Math.max(e[1], v[0]);
                e[2] = Math.min(e[2], v[1]);
                e[3] = Math.max(e[3], v[1]);
            }
        }
        return e;
    }

    static String transform(String name, List<Cube> cubes, double pitch, double yaw, double size, double dx, double dy, double dz) {
        double[] e = extent(cubes, pitch, yaw);
        double s = size / Math.max(e[1] - e[0], e[3] - e[2]);
        double cy = Math.cos(Math.toRadians(yaw)), sy = Math.sin(Math.toRadians(yaw));
        double cp = Math.cos(Math.toRadians(pitch)), sp = Math.sin(Math.toRadians(pitch));
        // По глубине — середина части, чтобы предмет не выезжал из слота и из руки.
        double y0 = 1e9, y1 = -1e9;
        for (Cube q : cubes) {
            y0 = Math.min(y0, q.y / 2);
            y1 = Math.max(y1, (q.y + q.h) / 2);
        }
        double[] mid = rot(0, (y0 + y1) / 2, 0, cy, sy, cp, sp);
        return String.format(Locale.ROOT, "    \"%s\": {\"rotation\": [%.0f, %.0f, 0], \"translation\": [%.2f, %.2f, %.2f], \"scale\": [%.3f, %.3f, %.3f]}",
                name, pitch, yaw, dx - s * (e[0] + e[1]) / 2, dy - s * (e[2] + e[3]) / 2, dz - s * mid[2], s, s, s);
    }

    public static void main(String[] args) throws IOException {
        NAME = "heavy_armor";
        SEGMENTS = new String[]{"helmet", "chest", "arms", "legs", "reactor", "rune"};
        GEO_SCALE = 0.5;
        FRONT_TONE = 2;
        PLATES = true;
        buildArmor();
        pack();
        List<Cube> all = new ArrayList<>(CUBES);
        int cell = 260;
        BufferedImage sheet = new BufferedImage(110 + cell * 4 + 40, 30 + (cell + 10) * ICONS.size() + 60, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0xC6C6C6));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        String[] names = {"Прототип", "Оба пути I", "Оба пути II", "Оба пути III, вершина"};
        for (int r = 0; r < ICONS.size(); r++) {
            Icon icon = ICONS.get(r);
            List<Cube> own = all.stream().filter(q -> icon.segments.stream().anyMatch(s -> q.bone.startsWith(s + "_"))).toList();
            String json = "{\n  \"parent\": \"minecraft:builtin/entity\",\n  \"gui_light\": \"front\",\n  \"display\": {\n" + String.join(",\n",
                    transform("gui", own, icon.pitch, icon.yaw, 15.5, 0, 0, 0),
                    transform("ground", own, 0, 0, 8, 0, 3, 0),
                    transform("fixed", own, 0, 180, 13, 0, 0, 0),
                    transform("thirdperson_righthand", own, 0, 180, 9, 0, 2.5, 1),
                    transform("thirdperson_lefthand", own, 0, 180, 9, 0, 2.5, 1),
                    transform("firstperson_righthand", own, 0, 150, FIRST_PERSON, 0.5, 2.5, 0),
                    transform("firstperson_lefthand", own, 0, 150, FIRST_PERSON, 0.5, 2.5, 0)) + "\n  }\n}\n";
            Files.writeString(Path.of(args[0], "models/item", icon.id + ".json"), json, StandardCharsets.UTF_8);
            // Предпросмотр слота: тот же кадр, что в игре (модель отражена по X).
            double[] e = extent(own, icon.pitch, icon.yaw);
            double s = 15.5 / Math.max(e[1] - e[0], e[3] - e[2]);
            CUBES.clear();
            CUBES.addAll(own);
            for (int i = 0; i < 4; i++) {
                double k = cell / 16.0 * s / 2;
                // Сдвиг кадра к середине габарита — через центр предпросмотра.
                CENTER = new double[]{0, 0, 0};
                int big = 1600;
                BufferedImage view = render(Look.of(i, i, i == 3), -icon.yaw, icon.pitch, k, big, big);
                int cx = (int) Math.round(big / 2.0 + (e[0] + e[1]) / 2 * 2 * k), cyy = (int) Math.round(big / 2.0 - (e[2] + e[3]) / 2 * 2 * k);
                int x = 100 + i * (cell + 8), y = 30 + r * (cell + 10);
                BufferedImage slot = new BufferedImage(cell, cell, BufferedImage.TYPE_INT_RGB);
                for (int v = 0; v < cell; v++) {
                    for (int u = 0; u < cell; u++) {
                        int sx = big - 1 - (cx - cell / 2 + u), syy = cyy - cell / 2 + v;
                        int rgb = sx >= 0 && syy >= 0 && sx < big && syy < big ? view.getRGB(sx, syy) & 0xFFFFFF : 0;
                        int bg = 0x16 + syy * 0x0C / big;
                        slot.setRGB(u, v, rgb == (bg << 16 | bg << 8 | bg + 6) || rgb == 0 ? 0x8B8B8B : rgb);
                    }
                }
                g.drawImage(slot, x, y, null);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.drawImage(slot, 100 + (r * 4 + i) * 40, sheet.getHeight() - 46, 36, 36, null);
                g.setColor(new Color(0x26262B));
                g.drawString(r == 0 ? names[i] : "", x, 20);
            }
            g.drawString(icon.label, 10, 30 + r * (cell + 10) + cell / 2);
        }
        g.drawString("В слоте ×2", 10, sheet.getHeight() - 24);
        g.dispose();
        if (args.length > 1) {
            ImageIO.write(sheet, "png", Path.of(args[1]).toFile());
        }
    }
}
