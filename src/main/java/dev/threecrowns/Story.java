package dev.threecrowns;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** The whole saga: peace, tension, the split, your coronation, two wars, and the surrender. */
final class Story {
    enum Phase { IDLE, PEACE, TENSION, SPLIT, CORONATION, WAR_NETHER, WAR_END, SURRENDER, DONE }

    // ---------- easy settings (20 ticks = 1 second) ----------
    static final int PEACE_T = 12000;     // 10 minutes of normal life
    static final int TENSION_T = 6000;    // 5 minutes of arguments
    static final int SPLIT_T = 3600;      // 3 minutes to reach your sides
    static final int CAP = 48;            // most bots really in the world at once (the rest are tracked in the background)
    static final int DEATH_WEIGHT = 4;    // each fallen battle bot counts as this many soldiers
    static final int OW_FLOOR = 40;       // your side never runs out: reinforcements arrive

    private record Spec(Faction f, String[] kits, int count, double radius, String tag, double dx) {}
    private record Leader(String name, String kit, Faction f) {}
    private record Active(Faction f, String tag, long born, boolean leader) {}
    private record Tp(String name, String dim, double x, double y, double z, long next, int tries) {}

    private static final class Scene {
        final String key, dim; final double cx, cy, cz; final boolean surface; boolean battle;
        final List<Spec> specs = new ArrayList<>(); final List<Leader> leaders = new ArrayList<>();
        Scene(String key, String dim, double cx, double cy, double cz, boolean surface) {
            this.key = key; this.dim = dim; this.cx = cx; this.cy = cy; this.cz = cz; this.surface = surface;
        }
    }

    private static final Leader ZAM_L   = new Leader("PrinceZam", "PrinceZam", Faction.OVERWORLD);
    private static final Leader CLOWN_L = new Leader("ClownPierce", "ClownPierce", Faction.NETHER);
    private static final Leader SPOKE_L = new Leader("Spoke", "NullSpoke", Faction.END);

    private Phase phase = Phase.IDLE;
    private long tick, phaseStart, lastStep, lastSave;
    private int step;
    private boolean loaded;
    private String sceneKey = "";
    private final Map<String, Active> active = new LinkedHashMap<>();
    private final Set<String> dead = new HashSet<>();
    private final Set<String> leaderDown = new HashSet<>();
    private final List<Tp> pending = new ArrayList<>();
    private final Random rnd = new Random();

    // ---------- lines ----------
    private static final String[] PEACE_LINES = {
        "Anyone got spare iron? I'll trade for bread.", "Found diamonds near the old mine!", "Nice weather for building today.",
        "Who wants to go to the market?", "I'm bored, anyone up for a duel? Just for fun.", "The farms are doing great this season." };
    private static final String[] TENSION_LINES = {
        "Hey, that was MY chest!", "The Nether lot keep raiding our supplies.", "I'm tired of the Overworld bossing everyone around.",
        "Nobody is in charge here and it shows.", "The End has the best loot and they won't share.", "If this goes on, we split. I mean it.",
        "Pick a side, everyone. It's coming." };
    private static final String[] SPLIT_LINES = {
        "That's it. I'm going with the Nether.", "The End will take care of its own.", "The Overworld stays together. Follow me.",
        "No more sharing. Each dimension for itself." };
    private static final String[] CORONATION_LINES = {
        "We need someone to lead us. Someone fair.", "You kept the peace when the rest of us fought.", "Every one of us has seen what you did.",
        "The Overworld has chosen. Kneel, everyone!", "Long live the king of the Overworld!" };
    private static final String[] WAR_LINES = {
        "FOR THE KING!", "Hold the line!", "They're breaking through!", "Spears up, maces ready!", "Don't let them reach the castle!",
        "Is that all you have?", "Push them back!" };
    private static final String[] BOW_LINES = {
        "...You win. We bow to the king of the Overworld.", "The Nether yields. Your crown stands above all.",
        "The End kneels. There is no one left to fight you.", "All three dimensions are yours, my king." };

    // ---------- commands ----------
    void start(MinecraftServer s) {
        if (!Bots.ok) { narrate(s, "§cVexBot was not found. Install it first."); return; }
        dead.clear(); leaderDown.clear(); step = 0;
        enter(s, Phase.PEACE);
    }

    void stop(MinecraftServer s) { despawnAll(s); phase = Phase.IDLE; save(s); narrate(s, "The saga is paused."); }

    boolean jump(MinecraftServer s, String name) {
        try { Phase p = Phase.valueOf(name.toUpperCase(Locale.ROOT)); step = 0; enter(s, p); return true; }
        catch (IllegalArgumentException e) { return false; }
    }

    String status() {
        return "Phase: " + phase + " | bots here: " + active.size() + " | Overworld " + strength(Faction.OVERWORLD)
            + ", Nether " + strength(Faction.NETHER) + ", End " + strength(Faction.END) + " soldiers left";
    }

    void tpPlayer(MinecraftServer s, ServerPlayer p, Places.Spot spot) {
        double y = surface(s, spot.dim(), spot.x(), spot.z(), spot.y()) + 1;
        Cmd.run(s, "execute in " + spot.dim() + " run tp " + p.getName().getString() + " " + (int) spot.x() + " " + (int) y + " " + (int) spot.z());
    }

    // ---------- main loop ----------
    void tick(MinecraftServer s) {
        if (!loaded) { loaded = true; Bots.init(); load(s); }
        tick++;
        runPending(s);
        if (phase == Phase.IDLE) return;
        if (tick % 20 == 0) reap(s);
        if (tick % 40 == 0) manageScene(s);
        if (tick % 100 == 0) action(s);
        if (tick - lastSave > 1200) save(s);
        advance(s);
    }

    private void advance(MinecraftServer s) {
        long t = tick - phaseStart;
        switch (phase) {
            case PEACE -> { if (t > PEACE_T) enter(s, Phase.TENSION); }
            case TENSION -> { if (t > TENSION_T) enter(s, Phase.SPLIT); }
            case SPLIT -> { if (t > SPLIT_T) enter(s, Phase.CORONATION); }
            case WAR_NETHER -> {
                if (strength(Faction.NETHER) <= 0) { narrate(s, "§aThe Nether army is broken! Clown Pierce's castle falls."); enter(s, Phase.WAR_END); }
            }
            case WAR_END -> {
                if (strength(Faction.END) <= 0) { narrate(s, "§aThe End army is broken! Spoke has no one left."); enter(s, Phase.SURRENDER); }
            }
            default -> {}
        }
        if (tick % 1200 == 0 && (phase == Phase.WAR_NETHER || phase == Phase.WAR_END)) offscreenWar(s);
    }

    private void enter(MinecraftServer s, Phase p) {
        despawnAll(s);
        phase = p; phaseStart = tick; step = 0; lastStep = tick; sceneKey = "";
        switch (p) {
            case PEACE -> narrate(s, "Day one. Everyone lives together. Explore, trade, and enjoy the peace while it lasts.");
            case TENSION -> narrate(s, "Tempers are rising. Listen to what the bots are saying...");
            case SPLIT -> {
                narrate(s, "§cTHE SPLIT! The server breaks into three: Overworld, Nether and End.");
                narrate(s, "Head to §bZam empire§e to take your side. Use §f/crown tp zam§e if you want a ride.");
            }
            case CORONATION -> narrate(s, "The Overworld wants a king. Go to §bZam empire§e (/crown tp zam) and let them speak.");
            case WAR_NETHER -> narrate(s, "§cWAR! §eThe Nether, led by Clown Pierce, has declared war. March to his castle (/crown tp clown).");
            case WAR_END -> narrate(s, "§cThe second war! §eSpoke leads the End. Go to the End base (/crown tp end).");
            case SURRENDER -> narrate(s, "Both enemies ask for peace. Come to the §bNorthern Council HQ§e (/crown tp council).");
            case DONE -> narrate(s, "§6The saga is complete. All three dimensions bow to the King of the Overworld.");
            default -> {}
        }
        save(s);
    }

    // ---------- scenes ----------
    private void manageScene(MinecraftServer s) {
        ServerPlayer p = firstPlayer(s);
        if (p == null || !Bots.ok) return;
        Scene sc = pick(s, p);
        if (sc == null) { if (!active.isEmpty()) despawnAll(s); sceneKey = ""; return; }
        if (!sc.key.equals(sceneKey)) { despawnAll(s); sceneKey = sc.key; }
        int made = 0;
        for (Leader l : sc.leaders) {
            if (active.containsKey(l.name()) || leaderDown.contains(l.name()) || active.size() >= CAP) continue;
            spawn(s, sc, l.name(), l.kit(), l.f(), "leader", true, 0, 3);
        }
        for (Spec sp : sc.specs) {
            long have = active.values().stream().filter(a -> a.tag().equals(sp.tag())).count();
            while (have < sp.count() && made < 5 && active.size() < CAP) {
                String name = nextName(sp.f());
                if (name == null) break;
                String kit = sp.kits()[rnd.nextInt(sp.kits().length)];
                spawn(s, sc, name, kit, sp.f(), sp.tag(), false, sp.dx(), sp.radius());
                have++; made++;
            }
        }
        // away from the player: drop bots that are too far to matter
    }

    private Scene pick(MinecraftServer s, ServerPlayer p) {
        String dim = dimOf(p); Vec3 pos = p.position();
        if (phase == Phase.PEACE || phase == Phase.TENSION) {
            Scene sc = new Scene("town:" + dim + ":" + phase, dim, pos.x, pos.y, pos.z, false);
            for (Faction f : Faction.values()) sc.specs.add(new Spec(f, f.soldiers, 8, 22, "town-" + f.name(), 0));
            return sc;
        }
        if (phase == Phase.SPLIT) {
            Scene sc = new Scene("split:" + dim, dim, pos.x, pos.y, pos.z, false);
            Faction[] fs = Faction.values();
            for (int i = 0; i < 3; i++) sc.specs.add(new Spec(fs[i], fs[i].soldiers, 9, 6, "split-" + fs[i].name(), (i - 1) * 30));
            return sc;
        }
        Places.Spot near = nearest(dim, pos, 170);
        if (near == null) return null;
        Scene sc = new Scene(near.id() + ":" + phase, near.dim(), near.x(), near.y(), near.z(), true);
        Faction ow = Faction.OVERWORLD;
        switch (near.id()) {
            case "zam" -> {
                sc.specs.add(new Spec(ow, ow.soldiers, phase == Phase.CORONATION ? 18 : 10, 16, "zam", 0));
                sc.specs.add(new Spec(ow, ow.elite, 10, 9, "guard", 0));
                sc.leaders.add(ZAM_L);
            }
            case "cinder" -> sc.specs.add(new Spec(ow, Faction.CINDER_KITS, 14, 14, "cinder", 0));
            case "council" -> {
                sc.leaders.add(ZAM_L); sc.leaders.add(CLOWN_L); sc.leaders.add(SPOKE_L);
                if (phase == Phase.SURRENDER || phase == Phase.DONE) {
                    sc.specs.add(new Spec(Faction.NETHER, Faction.NETHER.soldiers, 10, 11, "bow-n", 0));
                    sc.specs.add(new Spec(Faction.END, Faction.END.soldiers, 10, 11, "bow-e", 0));
                    sc.specs.add(new Spec(ow, ow.elite, 8, 7, "guard", 0));
                }
            }
            case "clown" -> {
                sc.specs.add(new Spec(Faction.NETHER, Faction.NETHER.soldiers, 24, 16, "enemy", 0));
                sc.leaders.add(CLOWN_L);
                if (phase == Phase.WAR_NETHER) addAllies(sc);
            }
            case "end" -> {
                sc.specs.add(new Spec(Faction.END, Faction.END.soldiers, 24, 16, "enemy", 0));
                sc.leaders.add(SPOKE_L);
                if (phase == Phase.WAR_END) addAllies(sc);
            }
            default -> {}
        }
        return sc;
    }

    private void addAllies(Scene sc) {
        Faction ow = Faction.OVERWORLD;
        sc.battle = true;
        sc.specs.add(new Spec(ow, ow.soldiers, 12, 10, "ally", -35));
        sc.specs.add(new Spec(ow, ow.elite, 10, 6, "ally", -35));   // spear-mace guards
    }

    private void spawn(MinecraftServer s, Scene sc, String name, String kit, Faction f, String tag, boolean leader, double dx, double radius) {
        double ang = rnd.nextDouble() * Math.PI * 2, r = 3 + rnd.nextDouble() * radius;
        double x = sc.cx + dx + Math.cos(ang) * r, z = sc.cz + Math.sin(ang) * r;
        double y = sc.surface ? surface(s, sc.dim, x, z, sc.cy) : sc.cy;
        if (Bots.spawn(s, name, kit, sc.dim, x, y + 0.2, z)) {
            active.put(name, new Active(f, tag, tick, leader));
            pending.add(new Tp(name, sc.dim, x, y + 0.2, z, tick + 10, 0));
        }
    }

    // ---------- actions: chat, battles, bows ----------
    private void action(MinecraftServer s) {
        ServerPlayer p = firstPlayer(s);
        if (p == null || active.isEmpty()) return;
        String pn = p.getName().getString();
        String[] names = active.keySet().toArray(new String[0]);
        String speaker = names[rnd.nextInt(names.length)];
        switch (phase) {
            case PEACE -> { if (rnd.nextInt(3) == 0) say(s, speaker, PEACE_LINES[rnd.nextInt(PEACE_LINES.length)]); }
            case TENSION -> { if (rnd.nextInt(2) == 0) say(s, speaker, TENSION_LINES[rnd.nextInt(TENSION_LINES.length)]); }
            case SPLIT -> { if (rnd.nextInt(2) == 0) say(s, speaker, SPLIT_LINES[rnd.nextInt(SPLIT_LINES.length)]); }
            case CORONATION -> {
                if (sceneKey.startsWith("zam") && active.size() >= 10 && tick - lastStep > 100) {
                    lastStep = tick;
                    for (String n : names) Bots.lookAt(n, pn);
                    say(s, speaker, CORONATION_LINES[Math.min(step, CORONATION_LINES.length - 1)]);
                    if (++step >= CORONATION_LINES.length) crown(s, p);
                }
            }
            case WAR_NETHER, WAR_END -> fight(s, pn, names, speaker);
            case SURRENDER, DONE -> {
                for (String n : names) Bots.lookAt(n, pn);
                if (phase == Phase.SURRENDER && sceneKey.startsWith("council") && tick - lastStep > 100) {
                    lastStep = tick;
                    String who = step == 1 ? "ClownPierce" : step == 2 ? "Spoke" : speaker;
                    say(s, active.containsKey(who) ? who : speaker, BOW_LINES[Math.min(step, BOW_LINES.length - 1)]);
                    if (++step >= BOW_LINES.length) enter(s, Phase.DONE);
                }
            }
            default -> {}
        }
    }

    private void fight(MinecraftServer s, String playerName, String[] names, String speaker) {
        List<String> allies = new ArrayList<>(), enemies = new ArrayList<>();
        for (String n : names) {
            Active a = active.get(n);
            if (a.f() == Faction.OVERWORLD) allies.add(n); else enemies.add(n);
        }
        if (enemies.isEmpty()) return;
        for (String a : allies) Bots.hunt(a, enemies.get(rnd.nextInt(enemies.size())));
        for (String e : enemies) {
            if (!allies.isEmpty() && rnd.nextInt(4) != 0) Bots.hunt(e, allies.get(rnd.nextInt(allies.size())));
            else Bots.hunt(e, playerName);
        }
        if (rnd.nextInt(2) == 0) say(s, speaker, WAR_LINES[rnd.nextInt(WAR_LINES.length)]);
    }

    private void crown(MinecraftServer s, ServerPlayer p) {
        String pn = p.getName().getString();
        narrate(s, "§6§l" + pn + " is crowned KING OF THE OVERWORLD!");
        if (!Cmd.run(s, "give " + pn + " minecraft:golden_helmet[custom_name={text:\"Crown of the Overworld\",italic:false}]"))
            Cmd.run(s, "give " + pn + " minecraft:golden_helmet");
        Cmd.run(s, "title " + pn + " title {\"text\":\"King of the Overworld\",\"color\":\"gold\"}");
        enter(s, Phase.WAR_NETHER);
    }

    private void offscreenWar(MinecraftServer s) {
        ServerPlayer p = firstPlayer(s);
        Faction target = phase == Phase.WAR_NETHER ? Faction.NETHER : Faction.END;
        Places.Spot spot = phase == Phase.WAR_NETHER ? Places.CLOWN : Places.ENDBASE;
        boolean there = p != null && nearest(dimOf(p), p.position(), 170) == spot;
        if (!there) kill(target, 3);
    }

    // ---------- deaths and strength ----------
    private void reap(MinecraftServer s) {
        boolean war = phase == Phase.WAR_NETHER || phase == Phase.WAR_END;
        for (Iterator<Map.Entry<String, Active>> it = active.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Active> e = it.next();
            ServerPlayer bot = Bots.get(s, e.getKey());
            boolean gone = (bot == null && tick - e.getValue().born() > 200) || (bot != null && !bot.isAlive());
            if (!gone) continue;
            it.remove();
            Bots.despawn(s, e.getKey());
            if (e.getValue().leader()) { if (war) leaderDown.add(e.getKey()); continue; }
            if (war) { dead.add(e.getKey()); kill(e.getValue().f(), DEATH_WEIGHT - 1); }
        }
        if (strength(Faction.OVERWORLD) < OW_FLOOR) {
            dead.removeIf(n -> n.startsWith(Faction.OVERWORLD.prefix));
            narrate(s, "§bReinforcements arrive from Cindercrest and the Overworld!");
        }
    }

    private void kill(Faction f, int n) {
        for (int i = 1; i <= f.size && n > 0; i++) {
            String name = f.prefix + String.format("%03d", i);
            if (!dead.contains(name) && !active.containsKey(name)) { dead.add(name); n--; }
        }
    }

    int strength(Faction f) {
        int d = 0;
        for (String n : dead) if (n.startsWith(f.prefix)) d++;
        return Math.max(0, f.size - d);
    }

    private String nextName(Faction f) {
        for (int i = 1; i <= f.size; i++) {
            String name = f.prefix + String.format("%03d", i);
            if (!dead.contains(name) && !active.containsKey(name)) return name;
        }
        return null;
    }

    private void despawnAll(MinecraftServer s) {
        for (String n : active.keySet()) Bots.despawn(s, n);
        active.clear(); pending.clear();
    }

    // ---------- placing bots in the right dimension ----------
    private void runPending(MinecraftServer s) {
        if (pending.isEmpty()) return;
        List<Tp> keep = new ArrayList<>();
        for (Tp t : pending) {
            if (t.next() > tick) { keep.add(t); continue; }
            ServerPlayer bot = Bots.get(s, t.name());
            if (bot == null) { if (t.tries() < 40) keep.add(new Tp(t.name(), t.dim(), t.x(), t.y(), t.z(), tick + 5, t.tries() + 1)); continue; }
            boolean rightDim = dimOf(bot).equals(t.dim());
            double d = Math.hypot(bot.getX() - t.x(), bot.getZ() - t.z());
            if (!rightDim || d > 12) {
                Cmd.run(s, "execute in " + t.dim() + " run tp " + t.name() + " " + t.x() + " " + t.y() + " " + t.z());
            }
        }
        pending.clear(); pending.addAll(keep);
    }

    // ---------- helpers ----------
    private Places.Spot nearest(String dim, Vec3 pos, double r) {
        Places.Spot best = null; double bd = r;
        for (Places.Spot sp : Places.ALL) {
            if (!sp.dim().equals(dim)) continue;
            double d = Math.hypot(pos.x - sp.x(), pos.z - sp.z());
            if (d <= bd) { bd = d; best = sp; }
        }
        return best;
    }

    private static ServerPlayer firstPlayer(MinecraftServer s) {
        List<ServerPlayer> l = s.getPlayerList().getPlayers();
        return l.isEmpty() ? null : l.get(0);
    }

    static String dimOf(ServerPlayer p) {
        Object k = p.level().dimension();
        if (k == Level.NETHER) return Places.NE;
        if (k == Level.END) return Places.EN;
        return Places.OW;
    }

    private static ServerLevel level(MinecraftServer s, String dim) {
        return s.getLevel(dim.equals(Places.NE) ? Level.NETHER : dim.equals(Places.EN) ? Level.END : Level.OVERWORLD);
    }

    private double surface(MinecraftServer s, String dim, double x, double z, double fallback) {
        if (dim.equals(Places.NE)) return fallback;
        ServerLevel lv = level(s, dim);
        if (lv == null) return fallback;
        try {
            int h = lv.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
            return h > 5 ? h : fallback;
        } catch (Throwable t) { return fallback; }
    }

    private static void narrate(MinecraftServer s, String msg) {
        s.getPlayerList().broadcastSystemMessage(Component.literal("§6§l[Unstable Saga] §r§e" + msg), false);
    }

    private static void say(MinecraftServer s, String who, String msg) {
        s.getPlayerList().broadcastSystemMessage(Component.literal("<" + who + "> " + msg), false);
    }

    // ---------- saving (so the story survives closing the game) ----------
    private Path file(MinecraftServer s) { return s.getWorldPath(LevelResource.ROOT).resolve("threecrowns.properties"); }

    private void save(MinecraftServer s) {
        lastSave = tick;
        try (OutputStream o = Files.newOutputStream(file(s))) {
            Properties p = new Properties();
            p.setProperty("phase", phase.name());
            p.setProperty("dead", String.join(",", dead));
            p.store(o, "Three Crowns");
        } catch (Exception e) { ThreeCrowns.LOG.warn("save failed: {}", e.toString()); }
    }

    private void load(MinecraftServer s) {
        Path f = file(s);
        if (!Files.exists(f)) return;
        try (InputStream i = Files.newInputStream(f)) {
            Properties p = new Properties(); p.load(i);
            phase = Phase.valueOf(p.getProperty("phase", "IDLE"));
            String d = p.getProperty("dead", "");
            if (!d.isEmpty()) dead.addAll(Arrays.asList(d.split(",")));
            phaseStart = tick; lastStep = tick;
        } catch (Exception e) { ThreeCrowns.LOG.warn("load failed: {}", e.toString()); }
    }
}
