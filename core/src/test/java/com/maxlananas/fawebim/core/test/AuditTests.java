package com.maxlananas.fawebim.core.test;

import com.maxlananas.fawebim.core.command.CommandManager;
import com.maxlananas.fawebim.core.command.Ctx;
import com.maxlananas.fawebim.core.command.Parsers;
import com.maxlananas.fawebim.core.mask.Mask;
import com.maxlananas.fawebim.core.mask.Masks;
import com.maxlananas.fawebim.core.math.BlockVector3;

import static com.maxlananas.fawebim.core.test.SelfTestMain.check;
import static com.maxlananas.fawebim.core.test.SelfTestMain.checkEquals;
import static com.maxlananas.fawebim.core.test.SelfTestMain.section;

/**
 * The defects of the audit, one check each, so that a fix that is undone is
 * caught by the run rather than by a player.
 *
 * <p>Each of these failed before its fix: the biome walk of
 * {@code //setbiome} stopped short of the top of the selection, and
 * the angle masks of {@code #angle} and {@code #surfaceangle} dropped the sign
 * of a negative limit, so {@code #angle[-45d][45d]} selected what
 * {@code #angle[45d][45d]} selects.</p>
 */
final class AuditTests {

    private AuditTests() {
    }

    static void run() {
        section("audit: biomes and angles");
        CommandManager.get().initialise();
        everyBiomeOfASelectionIsWrittenAndNoOther();
        aNegativeAngleLimitKeepsItsSign();
        aRangeWrittenWithADashIsTwoLimits();
        aSurfaceAngleIsInDegrees();
    }

    private static String answer(TestActor actor, String line) {
        actor.clearMessages();
        CommandManager.get().dispatch(actor, line);
        return String.join("\n", actor.messages()).replaceAll("\u00a7.", "");
    }

    /**
     * The game keeps one biome per block since 26.4. The walk of
     * {@code //setbiome} went by cells of four, which stopped short of the top
     * of a selection that started off the grid; now that a block has a biome of
     * its own it also has to leave the blocks around the selection alone.
     */
    private static void everyBiomeOfASelectionIsWrittenAndNoOther() {
        TestWorld world = new TestWorld("audit-biome");
        world.fillFlat(64);
        TestActor actor = new TestActor("AuditBiome", world, new BlockVector3(0, 70, 0));
        int desert = com.maxlananas.fawebim.core.world.BlockState.registry().biome("minecraft:desert");
        answer(actor, "//pos1 1,70,0");
        answer(actor, "//pos2 3,80,2");
        String report = answer(actor, "//setbiome minecraft:desert");
        check("//setbiome counts the blocks of the selection, said: " + report, report.contains("99 blocks"));
        int wrong = 0;
        for (int y = 68; y <= 84; y++) {
            for (int z = -2; z <= 4; z++) {
                for (int x = -2; x <= 6; x++) {
                    boolean inside = x >= 1 && x <= 3 && y >= 70 && y <= 80 && z >= 0 && z <= 2;
                    if (world.getBiome(x, y, z) == desert != inside) {
                        wrong++;
                    }
                }
            }
        }
        checkEquals("and writes those and no other", 0, wrong);
        answer(actor, "//undo");
        checkEquals("//undo gives the top of the selection its biome back", 1, world.getBiome(3, 80, 2));
    }

    /** {@code #angle[-45d][45d]} is a tangent of -1 to 1, not 45 to 45. */
    private static void aNegativeAngleLimitKeepsItsSign() {
        TestWorld world = new TestWorld("audit-angle");
        world.fillFlat(64);
        TestActor actor = new TestActor("AuditAngle", world, new BlockVector3(0, 70, 0));
        Ctx ctx = CommandManager.get().registry().context(actor, "/gmask");
        double[] limits = limits(Parsers.mask("#angle[-45d][45d]", ctx));
        check("a negative degree limit is a negative tangent, got " + limits[0],
                Math.abs(limits[0] + 1.0) < 1e-9);
        check("a positive degree limit is a positive tangent, got " + limits[1],
                Math.abs(limits[1] - 1.0) < 1e-9);
    }

    /** {@code #angle[0d-90d]} is the older range form and is still two limits. */
    private static void aRangeWrittenWithADashIsTwoLimits() {
        TestWorld world = new TestWorld("audit-range");
        world.fillFlat(64);
        TestActor actor = new TestActor("AuditRange", world, new BlockVector3(0, 70, 0));
        Ctx ctx = CommandManager.get().registry().context(actor, "/gmask");
        double[] limits = limits(Parsers.mask("#angle[0d-90d]", ctx));
        check("the range form starts at a tangent of 0, got " + limits[0], Math.abs(limits[0]) < 1e-9);
        check("the range form covers every slope, got " + limits[1], limits[1] > 1e15);
    }

    /** {@code #surfaceangle} counts in degrees and takes a negative limit. */
    private static void aSurfaceAngleIsInDegrees() {
        TestWorld world = new TestWorld("audit-surface");
        world.fillFlat(64);
        TestActor actor = new TestActor("AuditSurface", world, new BlockVector3(0, 70, 0));
        Ctx ctx = CommandManager.get().registry().context(actor, "/gmask");
        Mask mask = Parsers.mask("#surfaceangle[-30d][60d]", ctx);
        double[] limits = limitsSurface(mask);
        check("a surface angle keeps its degrees, got " + limits[0], Math.abs(limits[0] + 30) < 1e-9);
        check("a surface angle keeps its top, got " + limits[1], Math.abs(limits[1] - 60) < 1e-9);
    }

    private static double[] limits(Mask mask) {
        return read(mask, Masks.AngleMask.class, "min", "max");
    }

    private static double[] limitsSurface(Mask mask) {
        return read(mask, Masks.SurfaceAngleMask.class, "min", "max");
    }

    /** The two limits of a mask, which no command reports and the shape depends on. */
    private static double[] read(Mask mask, Class<?> type, String lower, String upper) {
        try {
            java.lang.reflect.Field min = type.getDeclaredField(lower);
            java.lang.reflect.Field max = type.getDeclaredField(upper);
            min.setAccessible(true);
            max.setAccessible(true);
            return new double[]{min.getDouble(mask), max.getDouble(mask)};
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(type.getSimpleName() + " has no " + lower + "/" + upper, failure);
        }
    }
}
