package ru.adept.story.test;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ru.adept.core.api.WorldProgress;
import ru.adept.core.api.event.ArtifactEvent;
import ru.adept.core.api.event.ResonanceEvent;
import ru.adept.story.AdeptStory;
import ru.adept.story.journal.Journal;
import ru.adept.story.journal.JournalData;
import ru.adept.story.journal.JournalDef;
import ru.adept.story.journal.JournalDefs;
import ru.adept.story.net.EntryView;
import ru.adept.story.trader.TraderTalk;

import java.util.List;
import java.util.Map;

/**
 * Автотесты журнала и реплик торговца (CI, servertest). Каждый тест сбрасывает журнал и
 * проверяет всё за один тик, поэтому общее состояние мира не мешает соседним тестам.
 */
@GameTestHolder(AdeptStory.MOD_ID)
@PrefixGameTestTemplate(false)
public final class JournalGameTests {
    private JournalGameTests() {
    }

    private static MinecraftServer reset(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        JournalData.get(server).reset();
        return server;
    }

    private static com.google.gson.JsonObject lang(GameTestHelper helper) {
        try (java.io.InputStream in = AdeptStory.class.getResourceAsStream("/assets/adept_story/lang/ru_ru.json")) {
            helper.assertTrue(in != null, "Нет lang-файла сюжета");
            return com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = "empty")
    public static void definitionsLoaded(GameTestHelper helper) {
        helper.assertTrue(JournalDefs.all().size() >= 42, "Записей журнала меньше 42: " + JournalDefs.all().size());
        for (String id : List.of("prologue/first_night", "nodes/first", "nodes/level_1_repeat", "ritual/first", "trader/level_3")) {
            helper.assertTrue(JournalDefs.get(id) != null, "Нет записи " + id);
        }
        for (JournalDef def : JournalDefs.all()) {
            helper.assertTrue(!def.keysFor("public").isEmpty() && !def.keysFor("streamer").isEmpty(),
                    "У записи " + def.id() + " нет текста для одной из веток");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void onceEntryOnlyOnce(GameTestHelper helper) {
        MinecraftServer server = reset(helper);
        List<EntryView> first = Journal.fire(server, "artifact_table_built");
        List<EntryView> second = Journal.fire(server, "artifact_table_built");
        helper.assertTrue(first.size() == 1 && second.isEmpty(), "Запись «стол собран» должна появиться один раз");
        helper.assertTrue(first.get(0).keys().equals(List.of("adept_story.journal.prologue.artifact_table.public")),
                "Ожидался текст публичной ветки: " + first.get(0).keys());
        helper.assertTrue(JournalData.get(server).entries.size() == 1, "В журнале должна быть одна запись");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void nodeAbsorptionOrder(GameTestHelper helper) {
        MinecraftServer server = reset(helper);
        expectIds(helper, Journal.nodeAbsorbed(server, 1), "nodes/first");
        expectIds(helper, Journal.nodeAbsorbed(server, 1), "nodes/level_1_repeat");
        expectIds(helper, Journal.nodeAbsorbed(server, 2), "nodes/level_2_first");
        expectIds(helper, Journal.nodeAbsorbed(server, 2), "nodes/level_2_repeat");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void poolWithoutRepeats(GameTestHelper helper) {
        MinecraftServer server = reset(helper);
        Journal.nodeAbsorbed(server, 1);
        int pool = JournalDefs.get("nodes/level_1_repeat").keysFor("public").size();
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (int i = 0; i < pool; i++) {
            List<EntryView> added = Journal.nodeAbsorbed(server, 1);
            helper.assertTrue(added.size() == 1, "Набор кончился раньше времени");
            keys.add(added.get(0).keys().get(0));
        }
        helper.assertTrue(keys.size() == pool, "Варианты набора повторились");
        helper.assertTrue(Journal.nodeAbsorbed(server, 1).isEmpty(), "После исчерпания набора записей быть не должно");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void traderRitualAndMilestone(GameTestHelper helper) {
        MinecraftServer server = reset(helper);
        WorldProgress progress = WorldProgress.get(server);
        int oldTier = progress.nodeTier();
        try {
            progress.setNodeTier(server, 1);
            List<String> ritual = TraderTalk.arrivalLines(server, true);
            helper.assertTrue(ritual.size() == 3 && ritual.get(0).endsWith("first_ritual.public.1"),
                    "Реплики первого ритуала: " + ritual);
            helper.assertTrue(JournalData.get(server).ritualPending, "Запись о ритуале должна ждать ухода торговца");
            expectIds(helper, Journal.fire(server, "ritual_done", Map.of("first", "game")), "ritual/first");

            List<String> greet = TraderTalk.arrivalLines(server, false);
            helper.assertTrue(greet.size() == 1 && greet.get(0).contains(".greet."), "Ожидалось приветствие: " + greet);

            progress.setNodeTier(server, 3);
            List<String> milestone = TraderTalk.arrivalLines(server, false);
            helper.assertTrue(milestone.equals(List.of(AdeptStory.MOD_ID + ".trader.level_3")), "Веха 3: " + milestone);
            helper.assertTrue(JournalData.get(server).entries.stream().anyMatch(e -> e.id().equals("trader/level_3")
                    && e.page().equals(JournalDef.PAGE_TRADER)), "Условия вехи 3 не попали на страницу торговца");
            helper.assertTrue(TraderTalk.arrivalLines(server, false).get(0).contains(".greet."), "Веха не должна повторяться");
        } finally {
            progress.setNodeTier(server, oldTier);
        }
        helper.succeed();
    }

    /** Срез 3: котёл собран, первая душа, первое ядро души — по одной записи, повтор пустой. */
    @GameTest(template = "empty")
    public static void soulCauldronEntries(GameTestHelper helper) {
        MinecraftServer server = reset(helper);
        List<EntryView> cauldron = Journal.fire(server, "artifact_prototype_crafted", Map.of("artifact", "cauldron"));
        helper.assertTrue(cauldron.stream().anyMatch(e -> e.id().equals("firsts/cauldron")),
                "Нет записи о котле: " + cauldron.stream().map(EntryView::id).toList());
        helper.assertTrue(Journal.fire(server, "artifact_prototype_crafted", Map.of("artifact", "gauss")).stream()
                .noneMatch(e -> e.id().equals("firsts/cauldron")), "Запись о котле сработала на другой прототип");

        expectIds(helper, Journal.fire(server, "soul_burned", Map.of("strength", "normal")), "firsts/first_soul");
        helper.assertTrue(Journal.fire(server, "soul_burned", Map.of("strength", "strong")).isEmpty(),
                "Запись о первой душе повторилась");
        expectIds(helper, Journal.fire(server, "soul_core_obtained", Map.of("strength", "normal")), "firsts/first_soul_core");
        helper.assertTrue(Journal.fire(server, "soul_core_obtained", Map.of("strength", "guardian")).isEmpty(),
                "Запись о первом ядре повторилась");
        helper.succeed();
    }

    /** Торговец: первая сделка ядрами — реплика и условие на его странице; сгустки и повтор — без них. */
    @GameTest(template = "empty")
    public static void traderSoulCores(GameTestHelper helper) {
        MinecraftServer server = reset(helper);
        helper.assertTrue(TraderTalk.dealLines(server, "purchase", "node_cluster").isEmpty(),
                "Сделка сгустками не должна давать реплику");
        List<String> first = TraderTalk.dealLines(server, "purchase", "soul_core");
        helper.assertTrue(first.equals(List.of(AdeptStory.MOD_ID + ".trader.soul_core")), "Первая сделка ядрами: " + first);
        helper.assertTrue(JournalData.get(server).entries.stream().anyMatch(e -> e.id().equals("trader/soul_cores")
                && e.page().equals(JournalDef.PAGE_TRADER)), "Условие о ядрах не попало на страницу торговца");
        helper.assertTrue(TraderTalk.dealLines(server, "purchase", "soul_core").isEmpty(), "Реплика о ядрах повторилась");
        helper.assertTrue(TraderTalk.dealLines(server, "trophy", "soul_core").equals(List.of(AdeptStory.MOD_ID + ".trader.trophy")),
                "Трофей за ядра: должна остаться только реплика о трофее");
        helper.succeed();
    }

    /** Торговец вспоминает котёл в первое появление после первой сожжённой души, один раз. */
    @GameTest(template = "empty")
    public static void traderCauldronLine(GameTestHelper helper) {
        MinecraftServer server = reset(helper);
        WorldProgress progress = WorldProgress.get(server);
        int oldTier = progress.nodeTier();
        try {
            progress.setNodeTier(server, 1);
            helper.assertTrue(TraderTalk.arrivalLines(server, false).get(0).contains(".greet."), "До котла — приветствие");
            Journal.fire(server, "soul_burned", Map.of("strength", "normal"));
            List<String> lines = TraderTalk.arrivalLines(server, false);
            helper.assertTrue(lines.equals(List.of(AdeptStory.MOD_ID + ".trader.cauldron")), "Реплика о котле: " + lines);
            helper.assertTrue(TraderTalk.arrivalLines(server, false).get(0).contains(".greet."), "Реплика о котле повторилась");
        } finally {
            progress.setNodeTier(server, oldTier);
        }
        helper.succeed();
    }

    /** Срез 3, часть 2: первая руна, первое слово, стёртая руна, первый фокус, трещина, щит — по одному разу. */
    @GameTest(template = "empty")
    public static void runeFocusShieldEntries(GameTestHelper helper) {
        MinecraftServer server = reset(helper);
        Map<String, String> plain = Map.of("material", "copper", "item", "needle", "has_word", "false");
        Map<String, String> word = Map.of("material", "iron", "item", "bolt", "has_word", "true");
        expectIds(helper, Journal.fire(server, "rune_engraved", plain), "firsts/first_rune");
        helper.assertTrue(Journal.fire(server, "rune_engraved", plain).isEmpty(), "Запись о первой руне повторилась");
        expectIds(helper, Journal.fire(server, "rune_engraved", word), "firsts/first_word");
        helper.assertTrue(Journal.fire(server, "rune_engraved", word).isEmpty(), "Запись о первом слове повторилась");
        expectIds(helper, Journal.fire(server, "rune_erased", Map.of("material", "copper", "item", "bolt")), "firsts/rune_erased");
        expectIds(helper, Journal.fire(server, "focus_cut", Map.of("cut", "flash", "crystal", "quartz")), "firsts/first_focus");
        expectIds(helper, Journal.fire(server, "focus_cracked", Map.of("cut", "flash", "crystal", "quartz", "segment", "light/chest")),
                "firsts/first_cracked_focus");
        expectIds(helper, Journal.fire(server, "shield_broken"), "firsts/first_shield_broken");
        helper.assertTrue(Journal.fire(server, "shield_broken").isEmpty(), "Запись о щите повторилась");
        helper.succeed();
    }

    /** Пометка на полях: ключ своей ветки попадает в запись и переживает сохранение мира. */
    @GameTest(template = "empty")
    public static void marginNotes(GameTestHelper helper) {
        MinecraftServer server = reset(helper);
        List<EntryView> added = Journal.fire(server, "shield_broken");
        helper.assertTrue(added.size() == 1 && added.get(0).note().equals("adept_story.journal.firsts.first_shield_broken.note.public"),
                "Пометка публичной ветки: " + added);
        EntryView plain = Journal.fire(server, "focus_cut", Map.of("cut", "flash", "crystal", "quartz")).get(0);
        helper.assertTrue(!plain.hasNote(), "У записи без пометки появилась пометка");
        for (JournalDef def : JournalDefs.all()) {
            String note = def.noteFor("streamer");
            helper.assertTrue(note.isEmpty() || !def.noteFor("public").isEmpty(), "У " + def.id() + " пометка только в одной ветке");
        }
        net.minecraft.nbt.CompoundTag saved = JournalData.get(server).save(new net.minecraft.nbt.CompoundTag(), server.registryAccess());
        helper.assertTrue(saved.getList("entries", net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0).getString("note")
                .equals(added.get(0).note()), "Пометка не сохранилась в данных мира");
        helper.succeed();
    }

    /** У записей с рабочими триггерами все ключи текста и пометок есть в lang-файле. */
    @GameTest(template = "empty")
    public static void journalKeysInLang(GameTestHelper helper) {
        com.google.gson.JsonObject lang = lang(helper);
        for (JournalDef def : JournalDefs.all()) {
            if (!JournalDefs.SUPPORTED.contains(def.type())) {
                continue;
            }
            for (String branch : List.of("public", "streamer")) {
                for (String key : def.keysFor(branch)) {
                    helper.assertTrue(lang.has(key), "Нет строки " + key);
                }
                String note = def.noteFor(branch);
                helper.assertTrue(note.isEmpty() || lang.has(note), "Нет пометки " + note);
            }
        }
        helper.succeed();
    }

    /** Зачаток в инвентаре — запись пролога с пометкой своей ветки, один раз. */
    @GameTest(template = "empty")
    public static void seedEntry(GameTestHelper helper) {
        MinecraftServer server = reset(helper);
        List<EntryView> added = Journal.fire(server, "item_obtained", Map.of("item", "adept_core:seed"));
        expectIds(helper, added, "prologue/seed");
        helper.assertTrue(added.get(0).keys().equals(List.of("adept_story.journal.prologue.seed.public"))
                && added.get(0).note().equals("adept_story.journal.prologue.seed.note.public"), "Текст зачатка: " + added.get(0));
        helper.assertTrue(Journal.fire(server, "item_obtained", Map.of("item", "adept_core:seed")).isEmpty(), "Запись о зачатке повторилась");
        helper.succeed();
    }

    /**
     * Первая вершина сегмента по настоящим событиям: ядро получает StepUnlocked и само шлёт ApexUnlocked,
     * сюжет слушает второе. Обычная ступень записи не даёт, вторая вершина её не повторяет.
     */
    @GameTest(template = "empty")
    public static void firstApexEntry(GameTestHelper helper) {
        MinecraftServer server = reset(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        NeoForge.EVENT_BUS.post(new ArtifactEvent.StepUnlocked(player, "gauss/barrel/0", 1));
        helper.assertTrue(JournalData.get(server).entries.isEmpty(), "Обычная ступень дала запись");
        NeoForge.EVENT_BUS.post(new ArtifactEvent.StepUnlocked(player, "gauss/barrel/apex", 1));
        expectIds(helper, List.copyOf(JournalData.get(server).entries), TraderTalk.FIRST_APEX);
        helper.assertTrue(JournalData.get(server).entries.get(0).keys()
                .equals(List.of("adept_story.journal.firsts.first_apex.public")), "Текст первой вершины");
        NeoForge.EVENT_BUS.post(new ArtifactEvent.StepUnlocked(player, "blade/field/apex", 1));
        helper.assertTrue(JournalData.get(server).entries.size() == 1, "Запись о первой вершине повторилась");
        helper.succeed();
    }

    /** Торговец говорит о первой вершине один раз, после реплики о котле; в стримерской ветке — ещё и о владыке. */
    @GameTest(template = "empty")
    public static void traderApexLine(GameTestHelper helper) {
        MinecraftServer server = reset(helper);
        WorldProgress progress = WorldProgress.get(server);
        int oldTier = progress.nodeTier();
        String key = AdeptStory.MOD_ID + ".trader.apex";
        try {
            progress.setNodeTier(server, 1);
            Journal.fire(server, "artifact_segment_apex", Map.of("artifact", "gauss", "segment", "barrel", "first", "game"));
            Journal.fire(server, "soul_burned", Map.of("strength", "normal"));
            helper.assertTrue(TraderTalk.arrivalLines(server, false).equals(List.of(AdeptStory.MOD_ID + ".trader.cauldron")),
                    "Сначала реплика о котле");
            List<String> lines = TraderTalk.arrivalLines(server, false);
            helper.assertTrue(lines.equals(List.of(key)), "Реплика о вершине: " + lines);
            helper.assertTrue(TraderTalk.arrivalLines(server, false).get(0).contains(".greet."), "Реплика о вершине повторилась");
        } finally {
            progress.setNodeTier(server, oldTier);
        }
        helper.assertTrue(TraderTalk.apexLines("streamer").equals(List.of(key, key + ".lord")), "Стримерская ветка");
        com.google.gson.JsonObject lang = lang(helper);
        helper.assertTrue(lang.has(key) && lang.has(key + ".lord"), "Нет строк торговца о вершине в lang");
        helper.succeed();
    }

    /** Первый резонанс по событию ядра: одна запись с пометкой, второй резонанс и второй игрок её не повторяют. */
    @GameTest(template = "empty")
    public static void firstResonanceEntry(GameTestHelper helper) {
        MinecraftServer server = reset(helper);
        String key = "adept_story.journal.firsts.first_resonance.";
        NeoForge.EVENT_BUS.post(new ResonanceEvent(helper.makeMockPlayer(GameType.SURVIVAL), "verdict", true));
        List<EntryView> entries = List.copyOf(JournalData.get(server).entries);
        expectIds(helper, entries, "firsts/first_resonance");
        helper.assertTrue(entries.get(0).keys().equals(List.of(key + "public"))
                && entries.get(0).note().equals(key + "note.public"), "Текст первого резонанса: " + entries.get(0));
        NeoForge.EVENT_BUS.post(new ResonanceEvent(helper.makeMockPlayer(GameType.SURVIVAL), "leech", false));
        NeoForge.EVENT_BUS.post(new ResonanceEvent(helper.makeMockPlayer(GameType.SURVIVAL), "verdict", true));
        helper.assertTrue(JournalData.get(server).entries.size() == 1, "Запись о первом резонансе повторилась");
        JournalDef def = JournalDefs.get("firsts/first_resonance");
        helper.assertTrue(def.keysFor("streamer").equals(List.of(key + "streamer"))
                && def.noteFor("streamer").equals(key + "note.streamer"), "Стримерская ветка первого резонанса");
        helper.succeed();
    }

    private static void expectIds(GameTestHelper helper, List<EntryView> added, String... ids) {
        List<String> got = added.stream().map(EntryView::id).toList();
        helper.assertTrue(got.equals(List.of(ids)), "Ожидались записи " + List.of(ids) + ", получены " + got);
    }
}
