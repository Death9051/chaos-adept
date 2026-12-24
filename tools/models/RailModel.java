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
 * Генератор модели рельсы для GeckoLib. Общие инструменты (кубы, раскраска, развёртка, geo, предпросмотр) —
 * в {@link GaussModel}; здесь форма рельсы, показ в слоте и руке, листы предпросмотра. Анимации — в {@link RailAnimations}.
 *
 * Запуск из корня (JDK 22+): {@code java tools/models/RailModel.java <assets> [папка_предпросмотра]}.
 *
 * Отличие от гаусса — в силуэте: две плоские медные рельсы одна над другой с просветом, угловатый светлый корпус,
 * сквозной приклад; у гаусса ствол круглый, корпус тёмный. Ствол смотрит в −Z, верх +Y. При загрузке GeckoLib отражает
 * модель по X: сторона +X здесь — левая в игре, её видно от первого лица.
 *
 * Зоны: ствол z −62…−8 (y 13…28), стабилизатор под ним z −46…−22, конденсатор z −22…−8, казённик z −8…8,
 * аккумулятор в просвете приклада z 13…27, прицел над коробкой (y от 26).
 * Кости движения: {@code spark} — разряд между рельсами, {@code bolt} — болт; в покое обе спрятаны внутри коробки,
 * поэтому «Ядру» прятать их не нужно. {@code breech_baseN_drum} — барабан, {@code stabilizer_apex_l}/{@code _r} — сошки.
 */
public class RailModel extends GaussModel {
    static final String[] RAIL_SEGMENTS = {"barrel", "capacitor", "battery", "breech", "stabilizer", "scope"};
    static final double AXIS = 20;

    /** Кольцо из восьми брусков вокруг ствола; кость в центре, чтобы оно крутилось ровно. */
    static void ring(Mat m, double radius, int len, int t, double z, int d) {
        for (int k = 0; k < 8; k++) {
            double a = Math.toRadians(45 * k);
            Cube q = box(m, radius * Math.cos(a) - t / 2.0, AXIS + radius * Math.sin(a) - len / 2.0, z + (k % 2) * 0.02, t, len, d);
            q.round = true;
            if (k % 4 != 0) {
                q.rotZ(-45 * k);
            }
        }
    }

    /** Верхний и нижний брусок симметрично оси ствола: y — нижняя грань верхнего. */
    static void pair(Mat m, int w, double y, int h, double z, int d) {
        c(m, w, y, h, z, d);
        c(m, w, 2 * AXIS - y - h, h, z, d);
    }

    /** Скошенная кромка: брусок, повёрнутый на 45°, вместо ступеньки. */
    static void bevel(Mat m, int w, double y, double z, int d) {
        c(m, w, y, w, z, d).rotZ(45);
    }

    static void buildRail() {
        bone("gun", null, 0, 16, 4);
        // Рама: светлая угловатая коробка, шасси под рельсами, рукоять, сквозной приклад.
        bone("frame", "gun", 0, 16, 4);
        c(Mat.STEEL, 6, 14, 11, -7, 19);
        c(Mat.DARK, 4, 24.9, 1, -6.5, 18);
        c(Mat.DARK, 5, 12, 2, -8, 20);
        c(Mat.DARK, 4, 11.6, 2, -38, 31);
        c(Mat.LEATHER, 4, 2, 11, 7, 5).rotX(18);
        c(Mat.DARK, 2, 6.6, 1, 1.6, 6);
        c(Mat.DARK, 2, 6.8, 5, 1.5, 1).inflate(0.05);
        c(Mat.BRASS, 1, 8.5, 4, 4, 1);
        c(Mat.STEEL, 4, 18.9, 4, 11.5, 17);
        c(Mat.DARK, 3, 6.6, 3, 10.5, 18).rotX(-8);
        c(Mat.DARK, 5, 4, 19, 27.5, 2);
        c(Mat.LEATHER, 4, 4.5, 18, 29.3, 2);

        // Разряд между рельсами: в покое спрятан в коробке, при заряде вытягивается вперёд.
        bone("spark", "gun", 0, AXIS, -3);
        c(Mat.ARC, 1, AXIS - 1, 2, -6, 3);
        bone("bolt", "gun", 0, AXIS, 0);
        c(Mat.COPPER, 2, AXIS - 1, 2, -3, 7);
        c(Mat.BRASS, 1, AXIS - 0.4, 1, -4.5, 2).inflate(-0.1);

        barrel();
        capacitor();
        battery();
        breech();
        stabilizer();
        scope();
    }

    static void barrel() {
        bone("barrel", "gun", 0, AXIS, -8);
        // Прототип: голые медные рельсы на трёх рунных скобах.
        part("barrel", "base0");
        pair(Mat.COPPER, 3, 22, 4, -46, 39);
        for (double z : new double[]{-44, -34, -24}) {
            bracket(z);
        }
        // Переход I: рельсы до середины в кожухе, концы голые, руна осталась одна.
        part("barrel", "base1");
        pair(Mat.COPPER, 3, 22, 4, -50, 43);
        pair(Mat.DARK, 6, 21.5, 5, -34, 26);
        pair(Mat.BRASS, 7, 21.2, 6, -35, 2);
        bracket(-46.6);
        // Переход II: кожух почти на всю длину, просвет уже.
        part("barrel", "base2");
        pair(Mat.COPPER, 3, 22, 4, -54, 47);
        pair(Mat.STEEL, 6, 20.8, 5, -47, 39);
        bevel(Mat.STEEL, 4, 23.6, -46.5, 38);
        bevel(Mat.STEEL, 4, 12.4, -46.5, 38);
        pair(Mat.BRASS, 7, 21.2, 6, -48.5, 2);
        // Финал: длинный закрытый ствол, рельсы видны только в щели и у дула.
        part("barrel", "base3");
        pair(Mat.COPPER, 3, 21, 4, -60, 53);
        pair(Mat.HULL, 6, 20.5, 5, -55, 47);
        bevel(Mat.HULL, 4, 23.4, -54.5, 46);
        bevel(Mat.HULL, 4, 12.6, -54.5, 46);
        pair(Mat.DARK, 7, 20.7, 6, -56.8, 4);
        for (int[] w : new int[][]{{-53, 11}, {-38, 11}, {-22, 13}}) {
            c(Mat.DARK, 5, 19, 2, w[0], w[1]);
        }
        // «Пробой»: стяжки, накладки между ними, клиновой наконечник.
        part("barrel", "add1");
        hoop(-39);
        hoop(-29);
        part("barrel", "add2");
        both(Mat.STEEL, 3.2, 22.6, -41.5, 1, 3, 16);
        both(Mat.STEEL, 3.2, 14.4, -41.5, 1, 3, 16);
        part("barrel", "add3");
        pair(Mat.STEEL, 2, 26.8, 2, -58, 16);
        c(Mat.STEEL, 3, 24.4, 2, -66, 11).rotX(28);
        c(Mat.STEEL, 3, 13.6, 2, -66, 11).rotX(-28);
        // Вершина «Ионный след»: ряд разрядников по верхней кромке.
        part("barrel", "apex");
        for (double z : new double[]{-46, -34.5, -23}) {
            c(Mat.BRASS, 3, 26.35, 2, z + 0.1, 3);
            c(Mat.ARC, 1, 28, 2, z + 0.5, 2);
        }
    }

    /** Рунная скоба прототипа: держит обе рельсы снаружи, просвет сбоку остаётся. */
    static void bracket(double z) {
        both(Mat.RUNE, 1.4, 13.5, z, 1, 13, 2);
        pair(Mat.BRASS, 5, 25.8, 1, z - 0.3, 3);
    }

    static void hoop(double z) {
        both(Mat.STEEL, 3.6, 13, z, 1, 14, 2);
        pair(Mat.STEEL, 9, 26.5, 1, z - 0.3, 3);
    }

    static void capacitor() {
        bone("capacitor", "gun", 0, 7, -14);
        // Прототип: медная банка на ремне, снизу торчит кристалл.
        part("capacitor", "base0");
        oct(Mat.COPPER, 8, 3, 8, -18, 9);
        oct(Mat.BRASS, 9, 4, 8, -19, 1);
        c(Mat.LEATHER, 9, 7, 2, -14, 2);
        c(Mat.CRYSTAL, 3, 1.5, 4, -16, 3);
        // Переход I: катушка в латунных щёчках.
        part("capacitor", "base1");
        oct(Mat.BRASS, 11, 5, 7, -19, 1);
        oct(Mat.COIL, 9, 4, 7, -18, 7);
        oct(Mat.BRASS, 11, 5, 7, -11, 1);
        c(Mat.CRYSTAL, 2, 0.4, 2, -15.5, 2);
        // Переход II: две катушки в стальных щёчках.
        part("capacitor", "base2");
        for (double z : new double[]{-20, -15, -10}) {
            oct(Mat.STEEL, 12, 5, 6.6, z, 1);
        }
        oct(Mat.COIL, 10, 4, 6.6, -19, 4);
        oct(Mat.COIL, 10, 4, 6.6, -14, 4);
        // Финал: цельный блок, кристалл виден только в окне сердечника.
        part("capacitor", "base3");
        c(Mat.CORE, 8, 3, 9, -20, 11);
        c(Mat.HULL, 9, 9.9, 2, -20.5, 12);
        c(Mat.HULL, 5, 0.2, 5, -19.5, 10).rotZ(45);
        // «Буфер»: вторая банка, шина, третья банка.
        part("capacitor", "add1");
        oct(Mat.CAP, 5, 2, 6.4, 14.6, -19, 9);
        part("capacitor", "add2");
        box(Mat.BRASS, 3.3, 18, -19.5, 2, 2, 12);
        part("capacitor", "add3");
        oct(Mat.CAP, 5, 2, -6.4, 14.6, -19, 9);
        // Вершина «Отдача поля»: кольцо-излучатель вокруг ствола.
        bone("capacitor_apex", "capacitor", 0, AXIS, -21);
        ring(Mat.HULL, 10, 9, 2, -22, 2);
        ring(Mat.ARC, 9, 6, 1, -21.6, 1);
    }

    static void battery() {
        bone("battery", "gun", 0, 14, 20);
        // Прототип: кристалл в латунной клетке.
        part("battery", "base0");
        c(Mat.CRYSTAL, 3, 11, 6, 18, 4);
        c(Mat.BRASS, 5, 9.6, 2, 16, 8);
        c(Mat.BRASS, 5, 17, 2, 16, 8);
        both(Mat.BRASS, 1.4, 11, 16.2, 1, 7, 1);
        both(Mat.BRASS, 1.4, 11, 22.8, 1, 7, 1);
        // Переход I: круглая ячейка.
        part("battery", "base1");
        oct(Mat.CAP, 7, 3, 14.6, 15, 10);
        // Переход II: две ячейки одна над другой.
        part("battery", "base2");
        oct(Mat.CAP, 6, 2, 16, 13.5, 13);
        oct(Mat.CAP, 6, 2, 11, 13.8, 12);
        // Финал: батарея заполняет приклад целиком, на борту ряд красных ламп.
        part("battery", "base3");
        c(Mat.HULL, 6, 9, 11, 13, 14);
        c(Mat.DARK, 5, 6.4, 3, 14.1, 12);
        both(Mat.LAMPS, 2.3, 13, 15, 1, 3, 9);
        // «Рекуперация»: шина, катушка-уловитель, кристалл преобразователя.
        part("battery", "add1");
        c(Mat.BRASS, 2, 22.8, 1, 13, 13);
        part("battery", "add2");
        oct(Mat.COIL, 5, 2, 25.6, 16, 6);
        part("battery", "add3");
        box(Mat.BRASS, 3.1, 10, 18, 1, 1, 5);
        box(Mat.CRYSTAL, 3.5, 11, 19, 2, 2, 3);
        // Вершина «Контур маны»: светящаяся трубка от аккумулятора к конденсатору.
        part("battery", "apex");
        box(Mat.MANA_TUBE, 3.4, 16.05, -10, 1, 1, 27);
        box(Mat.BRASS, 3.1, 15.5, 14, 2, 2, 2);
        box(Mat.BRASS, 3.1, 15.5, -6, 2, 2, 2);
        box(Mat.BRASS, 3.1, 11, -11.2, 2, 6, 2);
    }

    static void breech() {
        bone("breech", "gun", 0, 8, -3);
        // Прототип: открытый лоток слева, в нём болт.
        part("breech", "base0");
        box(Mat.BRASS, 2.8, 16.2, -5, 5, 1, 9);
        box(Mat.BRASS, 7, 17, -5.2, 1, 2, 9);
        box(Mat.STEEL, 4.2, 17.4, -4.4, 2, 2, 7);
        // Барабаны под коробкой: ячеек столько, сколько типов болтов.
        drum(1, 2, 3);
        drum(2, 3, 3.6);
        drum(3, 4, 4.3);
        // «Подача»: рычаг, привод, возвратный лоток.
        part("breech", "add1");
        box(Mat.STEEL, 2.6, 21, 2, 3, 1, 2);
        box(Mat.RED_PAINT, 5, 20.4, 1.6, 2, 2, 3);
        part("breech", "add2");
        octX(Mat.BRASS, 6, 2, -4.6, 15, -2.5, 2);
        box(Mat.GUNMETAL, -5.4, 14, -3.5, 1, 2, 2);
        part("breech", "add3");
        box(Mat.BRASS, -6, 18, 3, 3, 1, 6);
        box(Mat.BRASS, -6.6, 18.4, 2.7, 1, 2, 6);
        // Вершина «Холостой разряд»: электроды у входа в рельсы.
        part("breech", "apex");
        both(Mat.BRASS, 2.5, 22, -8.4, 2, 2, 4);
        both(Mat.ARC, 3, 22.5, -9.6, 1, 1, 2);
    }

    static void drum(int step, int cells, double radius) {
        part("breech", "base" + step);
        double cy = 6.5;
        c(Mat.GUNMETAL, 3, cy, 5, -6.5, 1);
        bone("breech_base" + step + "_drum", "breech_base" + step, 0, cy, -2);
        oct(Mat.STEEL, 3, 1, cy, -6, 7);
        for (int i = 0; i < cells; i++) {
            double a = Math.PI / 2 + Math.PI * 2 * i / cells + (cells == 4 ? Math.PI / 4 : cells == 2 ? Math.PI / 2 : 0);
            double x = radius * Math.cos(a), y = cy + radius * Math.sin(a);
            oct(cells == 4 ? Mat.HULL : Mat.CAP, 6, 2, x, y, -5.5 - i * 0.03, 6);
            // Носики болтов разного металла — видно, что типы разные.
            box(new Mat[]{Mat.COPPER, Mat.BRASS, Mat.STEEL, Mat.DARK}[i], x - 1, y - 1, -7, 2, 2, 2);
        }
    }

    static void stabilizer() {
        bone("stabilizer", "gun", 0, 10, -30);
        // Прототип: деревянная накладка с кожаной обмоткой.
        part("stabilizer", "base0");
        c(Mat.WOOD, 5, 8.4, 4, -36, 13);
        c(Mat.LEATHER, 5, 8.2, 4, -32, 4).inflate(0.3);
        // Переход I: пружинный блок — открытая пружина между стальными щеками.
        part("stabilizer", "base1");
        c(Mat.STEEL, 5, 6.4, 6, -37, 2);
        c(Mat.STEEL, 5, 6.4, 6, -25, 2);
        oct(Mat.CAP, 3, 1, 9, -35, 10);
        for (double z = -34.5; z < -25.5; z += 2.2) {
            oct(Mat.COPPER, 5, 2, 9, z, 1);
        }
        // Переход II: две пружины и рукоятка.
        part("stabilizer", "base2");
        c(Mat.STEEL, 7, 6.4, 6, -37, 2);
        c(Mat.STEEL, 7, 6.4, 6, -25, 3);
        for (double z = -34.5; z < -25.5; z += 2.2) {
            oct(Mat.COPPER, 4, 2, 2.2, 9.4, z, 1);
            oct(Mat.COPPER, 4, 2, -2.2, 9.4, z, 1);
        }
        c(Mat.LEATHER, 3, 1, 7, -25.5, 3);
        // Финал: цельный демпфер с наклонной рукояткой.
        part("stabilizer", "base3");
        c(Mat.HULL, 6, 7, 6, -37, 14);
        c(Mat.HULL, 4, 5.4, 4, -36.5, 13).rotZ(45);
        c(Mat.DARK, 4, 0.5, 9, -27, 4).rotX(-14);
        both(Mat.BRASS, 2.4, 9, -35, 1, 2, 10);
        // «Подвижность»: ремень петлёй, противовес, сервопривод.
        part("stabilizer", "add1");
        box(Mat.LEATHER, 3.4, 10, -24.4, 1, 2, 2);
        box(Mat.LEATHER, 3.5, 3, -24.3, 1, 8, 2);
        box(Mat.LEATHER, -4.5, 3, -24.3, 1, 8, 2);
        c(Mat.LEATHER, 8, 2.2, 1, -24.4, 2);
        part("stabilizer", "add2");
        oct(Mat.GUNMETAL, 6, 2, 10.4, -41.5, 4);
        oct(Mat.BRASS, 3, 1, 10.4, -42.5, 1);
        part("stabilizer", "add3");
        both(Mat.GUNMETAL, 3.6, 7.6, -33, 2, 4, 5);
        both(Mat.LAMP, 5.2, 9, -31.5, 1, 1, 2);
        // Вершина «Сошки»: сложены вдоль ствола, раскладываются вниз.
        part("stabilizer", "apex");
        c(Mat.DARK, 8, 10.6, 3, -45.9, 3);
        for (int s : new int[]{1, -1}) {
            bone(s > 0 ? "stabilizer_apex_l" : "stabilizer_apex_r", "stabilizer_apex", s * 5, 12, -44.5);
            box(Mat.GUNMETAL, s * 5 - 1, 11, -58, 2, 2, 15);
            box(Mat.STEEL, s * 5 - 1.5, 10.5, -61, 3, 3, 3);
        }
    }

    static void scope() {
        bone("scope", "gun", 0, 26, 2);
        // Прототип: мушка с кристаллом и целик.
        part("scope", "base0");
        both(Mat.DARK, 1.2, 25.8, 9, 1, 4, 2);
        c(Mat.BRASS, 3, 25.7, 2, -5, 3);
        c(Mat.CRYSTAL, 2, 27.5, 3, -4.5, 2);
        // Переход I: труба на двух опорах.
        part("scope", "base1");
        tube(-4, 11);
        legs();
        // Переход II: труба длиннее, широкая бленда.
        part("scope", "base2");
        tube(-4, 14);
        oct(Mat.STEEL, 8, 3, 30.5, -7, 4);
        c(Mat.ARC, 4, 28.5, 4, -7.2, 1);
        legs();
        // Финал: гранёный короб оптики с козырьком.
        part("scope", "base3");
        c(Mat.HULL, 6, 27.6, 7, -5, 16);
        c(Mat.DARK, 8, 27, 8, -8, 4);
        c(Mat.ARC, 4, 29, 4, -8.3, 1);
        c(Mat.DARK, 5, 28.4, 5, 10.6, 3);
        c(Mat.GLASS, 3, 29.4, 3, 12.9, 1);
        legs();
        // «Сканер»: сенсор, антенна, проектор линии выстрела.
        part("scope", "add1");
        box(Mat.GUNMETAL, 4.1, 27.5, -3, 3, 4, 5);
        box(Mat.ARC, 5, 28.5, -3.4, 1, 2, 1);
        box(Mat.STEEL, 1, 26, -1, 4, 2, 2);
        part("scope", "add2");
        box(Mat.DARK, 5.1, 31, 0, 1, 5, 1);
        box(Mat.LAMP, 5.1, 35.9, 0, 1, 1, 1).inflate(0.2);
        part("scope", "add3");
        box(Mat.BRASS, -7, 27.5, -4, 3, 3, 7);
        box(Mat.ARC, -6, 28.5, -4.4, 1, 1, 1);
        box(Mat.STEEL, -5, 26, -1, 4, 2, 2);
        // Вершина «Метка»: излучатель над прицелом.
        part("scope", "apex");
        c(Mat.BRASS, 3, 34.8, 3, -3, 7);
        c(Mat.ARC, 2, 35.3, 2, -4, 2);
        c(Mat.STEEL, 1, 25.6, 10, 2.5, 1);
    }

    /** Труба прицела: линза светится только спереди, окуляр — тёмное стекло, чтобы не слепить от первого лица. */
    static void tube(double z, int len) {
        oct(Mat.DARK, 6, 2, 30.5, z, len);
        c(Mat.ARC, 4, 28.5, 4, z - 0.2, 1);
        c(Mat.GLASS, 4, 28.5, 4, z + len - 0.8, 1);
    }

    static void legs() {
        c(Mat.GUNMETAL, 2, 25.7, 3, -1.5, 2);
        c(Mat.GUNMETAL, 2, 25.7, 3, 5, 2);
    }

    // ================= показ: слот, руки, земля =================

    /** Поворот модели в игре (координаты игры: X вправо, Y вверх, Z на зрителя), углы экрана: крен, наклон, поворот. */
    static double[][] turnView(double roll, double pitch, double yaw) {
        return mul(rz(roll), mul(rx(pitch), ry(yaw)));
    }

    static double[][] rx(double d) {
        double c = Math.cos(Math.toRadians(d)), s = Math.sin(Math.toRadians(d));
        return new double[][]{{1, 0, 0}, {0, c, -s}, {0, s, c}};
    }

    static double[][] ry(double d) {
        double c = Math.cos(Math.toRadians(d)), s = Math.sin(Math.toRadians(d));
        return new double[][]{{c, 0, s}, {0, 1, 0}, {-s, 0, c}};
    }

    static double[][] rz(double d) {
        double c = Math.cos(Math.toRadians(d)), s = Math.sin(Math.toRadians(d));
        return new double[][]{{c, -s, 0}, {s, c, 0}, {0, 0, 1}};
    }

    static double[][] mul(double[][] a, double[][] b) {
        double[][] m = new double[3][3];
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                for (int k = 0; k < 3; k++) {
                    m[i][j] += a[i][k] * b[k][j];
                }
            }
        }
        return m;
    }

    /** Показ предмета: поворот, сдвиг в пикселях, масштаб. Порядок как у ванили: сдвиг · (Rx·Ry·Rz) · масштаб. */
    record Display(double[][] r, double[] t, double s) {
        double[] view(double unit, double ox, double oy, double oz) {
            double[] v = new double[12];
            double[] o = {ox, oy, oz};
            for (int i = 0; i < 3; i++) {
                // GeckoLib отражает модель по X.
                v[i * 4] = -r[i][0] * s * unit;
                v[i * 4 + 1] = r[i][1] * s * unit;
                v[i * 4 + 2] = r[i][2] * s * unit;
                v[i * 4 + 3] = t[i] * unit + o[i];
            }
            return v;
        }

        String json(String name) {
            double y = Math.asin(Math.max(-1, Math.min(1, r[0][2])));
            double x = Math.atan2(-r[1][2], r[2][2]), z = Math.atan2(-r[0][1], r[0][0]);
            return String.format(Locale.ROOT, "    \"%s\": {\"rotation\": [%s, %s, %s], \"translation\": [%s, %s, %s], \"scale\": [%s, %s, %s]}", name,
                    num(Math.toDegrees(x)), num(Math.toDegrees(y)), num(Math.toDegrees(z)), num(t[0]), num(t[1]), num(t[2]), num(s), num(s), num(s));
        }
    }

    /** Габарит облика после поворота: {min x, y, z, max x, y, z} в координатах игры. */
    static double[] extent(Look look, double[][] r) {
        double[] e = {1e9, 1e9, 1e9, -1e9, -1e9, -1e9};
        for (Cube q : CUBES) {
            if (!look.visible(q.bone)) {
                continue;
            }
            for (int i = 0; i < 8; i++) {
                double[] p = turn(q, q.x + ((i & 1) == 0 ? 0 : q.w), q.y + ((i & 2) == 0 ? 0 : q.h), q.z + ((i & 4) == 0 ? 0 : q.d), true);
                for (int a = 0; a < 3; a++) {
                    double v = -r[a][0] * p[0] + r[a][1] * p[1] + r[a][2] * p[2];
                    e[a] = Math.min(e[a], v);
                    e[a + 3] = Math.max(e[a + 3], v);
                }
            }
        }
        return e;
    }

    /** Вписать полную модель в квадрат size пикселей по центру предмета. */
    static Display fit(double[][] r, double size, double dy) {
        double[] e = extent(FULL, r);
        double s = size / Math.max(e[3] - e[0], e[4] - e[1]);
        return new Display(r, new double[]{-s * (e[0] + e[3]) / 2, dy - s * (e[1] + e[4]) / 2, -s * (e[2] + e[5]) / 2}, s);
    }

    static final Look PROTO = Look.of(0, 0, false), FULL = Look.of(3, 3, true);

    /** Точка хвата (рукоять, координаты файла) ложится в точку at предмета. */
    static Display grip(double[][] r, double s, double... at) {
        double[] g = {0, 9, 8};
        double[] t = new double[3];
        for (int i = 0; i < 3; i++) {
            t[i] = at[i] - s * (r[i][1] * g[1] + r[i][2] * g[2]);
        }
        return new Display(r, t, s);
    }

    static Map<String, Display> displays() {
        Map<String, Display> d = new java.util.LinkedHashMap<>();
        d.put("gui", fit(turnView(32, 14, 112), 15.6, 0));
        // На земле модель лежит вдоль Z, размер задаёт длина.
        d.put("fixed", fit(turnView(0, 0, 90), 15.5, 0));
        d.put("ground", new Display(turnView(0, 0, 0), new double[]{0, 2 - 0.2 * 16, 0.2 * 16}, 0.2));
        d.put("thirdperson_righthand", grip(rx(90), 0.34, 0, 0.6, -1));
        d.put("thirdperson_lefthand", d.get("thirdperson_righthand"));
        d.put("firstperson_righthand", grip(turnView(0, 0, 0), 0.3, -1.2, -3.4, -1));
        d.put("firstperson_lefthand", d.get("firstperson_righthand"));
        return d;
    }

    // ================= листы =================

    static final Color INK = new Color(0xE8E0D0);

    static Graphics2D canvas(BufferedImage out, String title) {
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x1A1720));
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.setColor(INK);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        g.drawString(title, 12, 23);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        return g;
    }

    /** Вид как в игре (без отражения): центр кадра — середина полной модели. */
    static BufferedImage shot(Look look, double[][] r, double scale, int W, int H) {
        double[] e = extent(FULL, r);
        VIEW = new Display(r, new double[]{-(e[0] + e[3]) / 2, -(e[1] + e[4]) / 2, 0}, 1).view(1, 0, 0, 0);
        BufferedImage img = render(look, 0, 0, scale, W, H);
        VIEW = null;
        return img;
    }

    static BufferedImage railSheet(String title, List<Shot> shots) {
        int cw = 640, ch = 330, head = 34;
        BufferedImage out = new BufferedImage(cw * 2, head + ch * shots.size(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas(out, title);
        for (int i = 0; i < shots.size(); i++) {
            int y = head + i * ch;
            g.drawImage(shot(shots.get(i).look(), turnView(0, 18, 125), 6.8, cw - 2, ch - 2), 0, y, null);
            g.drawImage(shot(shots.get(i).look(), turnView(0, 0, 90), 6.4, cw - 2, ch - 2), cw, y, null);
            g.setColor(INK);
            g.drawString(shots.get(i).label(), 10, y + 18);
        }
        g.dispose();
        return out;
    }

    /** Кадр слота: size точек, фон слота. */
    static BufferedImage slot(Look look, int size) {
        VIEW = displays().get("gui").view(1, 0, 0, 0);
        BufferedImage view = render(look, 0, 0, size / 16.0, size, size);
        VIEW = null;
        return onto(view, 0x8B8B8B);
    }

    static BufferedImage onto(BufferedImage view, int back) {
        int h = view.getHeight();
        BufferedImage out = new BufferedImage(view.getWidth(), h, BufferedImage.TYPE_INT_RGB);
        for (int v = 0; v < h; v++) {
            int g = 0x16 + v * 0x0C / h, bg = g << 16 | g << 8 | g + 6;
            for (int u = 0; u < view.getWidth(); u++) {
                int rgb = view.getRGB(u, v) & 0xFFFFFF;
                out.setRGB(u, v, rgb == bg ? back : rgb);
            }
        }
        return out;
    }

    /** От первого лица: рука ванили в (0,56; −0,52; −0,72) блока от глаз, поле зрения 70°. */
    static BufferedImage firstPerson(Look look, int W, int H) {
        VIEW = displays().get("firstperson_righthand").view(1 / 16.0, 0.56, -0.52, -0.72);
        EYE = true;
        BufferedImage img = render(look, 0, 0, H / 2.0 / Math.tan(Math.toRadians(35)), W, H);
        EYE = false;
        VIEW = null;
        img = onto(img, 0x7FA0C8);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(W / 2 - 6, H / 2 - 1, 12, 2);
        g.fillRect(W / 2 - 1, H / 2 - 6, 2, 12);
        g.dispose();
        return img;
    }

    static BufferedImage useSheet() {
        List<Shot> shots = List.of(new Shot("Прототип", PROTO), new Shot("Переход", Look.of(2, 2, false)), new Shot("Финал", FULL));
        int cw = 500;
        BufferedImage out = new BufferedImage(cw * 3, 34 + 281 + 200, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas(out, "Рельса: от первого лица (16:9, поле зрения 70°) и в слоте (32×32 точки, как в игре, рядом ×5)");
        for (int i = 0; i < 3; i++) {
            Look look = shots.get(i).look();
            g.drawImage(firstPerson(look, cw - 4, 279), i * cw, 34, null);
            BufferedImage s = slot(look, 32);
            g.drawImage(s, i * cw + 20, 335, null);
            g.drawImage(s, i * cw + 70, 335, 160, 160, null);
            g.drawImage(slot(look, 160), i * cw + 250, 335, null);
            g.setColor(INK);
            g.drawString(shots.get(i).label(), i * cw + 8, 330);
        }
        g.dispose();
        return out;
    }

    static void setup() {
        NAME = "rail_gun";
        SEGMENTS = RAIL_SEGMENTS;
        LIGHT = true;
        STEEL_BRIGHT = true;
        FRONT_TONE = 2;
        // Свечение сдержаннее, чем у гаусса: MakeUp сильно выбеливает слой eyes, большая часть цвета — в основе.
        GLOW_BASE = 0.6;
        buildRail();
        pack();
    }

    /** Центры сегментов для камеры мастерской: середина габарита по всем обликам, координаты файла (X в игре отражён). */
    static void centers() {
        for (String s : SEGMENTS) {
            double[] e = {1e9, 1e9, 1e9, -1e9, -1e9, -1e9};
            for (Cube q : CUBES) {
                if (q.bone.startsWith(s + "_")) {
                    double[] b = bounds(q);
                    for (int a = 0; a < 3; a++) {
                        e[a] = Math.min(e[a], b[a]);
                        e[a + 3] = Math.max(e[a + 3], b[a + 3]);
                    }
                }
            }
            System.out.printf(Locale.ROOT, "  %s: центр %.0f %.0f %.0f, размер %.0f×%.0f×%.0f%n", s, (e[0] + e[3]) / 2, (e[1] + e[4]) / 2, (e[2] + e[5]) / 2,
                    e[3] - e[0], e[4] - e[1], e[5] - e[2]);
        }
    }

    public static void main(String[] args) throws IOException {
        Path assets = Path.of(args.length > 0 ? args[0] : "core/src/main/resources/assets/adept_core");
        setup();
        paintTextures();
        checkCoplanar();
        Files.writeString(assets.resolve("geo/item/rail_gun.geo.json"), geoJson(), StandardCharsets.UTF_8);
        ImageIO.write(texture, "png", assets.resolve("textures/artifact/rail_gun.png").toFile());
        ImageIO.write(glowmask, "png", assets.resolve("textures/artifact/rail_gun_glowmask.png").toFile());
        List<String> lines = new ArrayList<>();
        displays().forEach((name, d) -> lines.add(d.json(name)));
        Files.writeString(assets.resolve("models/item/rail_gun.json"), "{\n  \"parent\": \"minecraft:builtin/entity\",\n  \"gui_light\": \"front\",\n  \"display\": {\n"
                + String.join(",\n", lines) + "\n  }\n}\n", StandardCharsets.UTF_8);
        System.out.println("Кубов: " + CUBES.size() + ", костей: " + BONES.size() + ", текстура " + texW + "×" + texH);
        centers();
        if (args.length > 1) {
            Path preview = Path.of(args[1]);
            ImageIO.write(railSheet("Рельса: облик по ступеням (все сегменты разом), слева — от дула, справа — сбоку", List.of(
                    new Shot("Прототип", PROTO),
                    new Shot("Оба пути I — переход", Look.of(1, 1, false)),
                    new Shot("Оба пути II — переход", Look.of(2, 2, false)),
                    new Shot("Оба пути III и вершины — финал", FULL))), "png", preview.resolve("rail-stages.png").toFile());
            ImageIO.write(railSheet("Рельса: пути по отдельности", List.of(
                    new Shot("Только основа III", Look.of(3, 0, false)),
                    new Shot("Только детали III (основа прототипа)", Look.of(0, 3, false)),
                    new Shot("Прототип с вершинами", Look.of(0, 0, true)),
                    new Shot("Вразнобой: ствол III/I с вершиной, конденсатор I/III, казённик II/II",
                            PROTO.with(0, 3, 1, true).with(1, 1, 3, false).with(3, 2, 2, false)))), "png", preview.resolve("rail-mix.png").toFile());
            ImageIO.write(useSheet(), "png", preview.resolve("rail-use.png").toFile());
        }
    }
}
