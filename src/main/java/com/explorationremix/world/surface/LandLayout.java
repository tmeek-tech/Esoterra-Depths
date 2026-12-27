package com.explorationremix.world.surface;

import com.explorationremix.world.terrain.Perlin;
import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.biome.Biome;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Which land lies where (0.46.0; Taran, 27 Dec 2026: "Can you lay out biomes so that they look good with the ones next to
 * them?"). The game's own table goes by the climate alone: it puts snow on every mountain of a temperate climate, however
 * warm the land at its foot, jungle beside desert, and the same grey cliffs on every coast. Here the table only says what
 * kind of place a column is ({@link Place}: a lowland, a slope, a peak, a shore), and the land on it is read from a chart of
 * a few measures ({@link Air}), all of which change slowly over the ground:
 * <ul>
 *     <li>{@code warm}: the climate's temperature;</li>
 *     <li>{@code cold}: the same less the ground's height, so that the way up a mountain is the way north: woods, then firs
 *     or moor, then firs under snow, then bare snow;</li>
 *     <li>{@code rain}: the climate's humidity;</li>
 *     <li>{@code wet}: the same, less the nearer the climate comes to the desert's, so that dry grass and scrub lie all round
 *     a desert and never a jungle.</li>
 * </ul>
 * The chart is a list of {@link Rule}s, the first that fits wins. Its lands lie in steps, each beside lands that suit it, so
 * they lie that way in the world too, whatever the climate does there. Tectonic's terrain is left as it is.
 *
 * <p>The land it names is the column's parent: {@link SubBiomes} splits it further as it splits the game's own. A land that
 * only the chart places is a sub-biome of the kind {@link SubBiome.Kind#ZONE}. Read from the datapacks by
 * {@link LandLayoutCodec}; written, with the check that every two lands of it that can meet suit each other, by
 * tools/surface_layout.py.
 *
 * @param covers the biomes the chart takes the place of: the game's own on the surface. Any other (another mod's, a cave's)
 *               stays where the pack puts it
 */
public record LandLayout(HolderSet<Biome> covers, Climb climb, Drying drying, Ragged ragged, List<Rule> rules) {
    /**
     * What a column's height takes off its warmth: {@code perBlock} for each block of the pack's ground over {@code from}
     * blocks above the sea, and less of it where the climate is warmer than {@code easeFrom}, the more the warmer: a savanna
     * climbs its hills a good way before they turn green, and a hot land's peaks stay clear of snow.
     */
    public record Climb(double from, double perBlock, double easeFrom, double ease) {
        double cold(double warm, double level) {
            return warm - Math.max(0, level - from) * perBlock / (1 + ease * Math.max(0, warm - easeFrom));
        }
    }

    /**
     * How a hot climate dries: not at all up to {@code from}; from {@code to} on it loses {@code most} of its humidity and
     * the share {@code fade} of what sets a wet land apart from a dry one, so that the land beside a desert is dry everywhere.
     */
    public record Drying(double from, double to, double most, double fade) {
        double wet(double warm, double rain) {
            double t = Math.max(0, Math.min(1, (warm - from) / (to - from))), s = t * t * (3 - 2 * t);
            return rain * (1 - fade * s) - most * s;
        }
    }

    /** How ragged the lines between two lands run: how far the warmth and the wetness stray, over about {@code size} blocks. */
    public record Ragged(double size, double warm, double wet) {}

    /** The measures a column's land is read from (see the class). */
    public record Air(double warm, double cold, double wet, double rain) {}

    /** One of them by its name: what changes little by little within a land, on the way to the next, goes by one. */
    public enum Measure implements StringRepresentable {
        WARM, COLD, WET, RAIN;

        public static final Codec<Measure> CODEC = StringRepresentable.fromEnum(Measure::values);

        public double of(Air a) {
            return switch (this) {
                case WARM -> a.warm;
                case COLD -> a.cold;
                case WET -> a.wet;
                case RAIN -> a.rain;
            };
        }

        /** How far this measure has come from one value to another, 0 to 1, easing in and out; {@code from} may be the greater. */
        public double way(Air a, double from, double to) {
            double t = Math.max(0, Math.min(1, (of(a) - from) / (to - from)));
            return t * t * (3 - 2 * t);
        }

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /** From {@code from} up to {@code to}, that not included. */
    public record Span(double from, double to) {
        public static final Span ANY = new Span(-9, 9);

        boolean holds(double v) { return v >= from && v < to; }
    }

    /** Which side of the rivers a rule holds for: the game's table has two lands for many a climate, one on either side. */
    public enum Side implements StringRepresentable {
        ANY, LOW, HIGH;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /** One line of the chart: the land of the given places wherever the air is within its spans. */
    public record Rule(Set<Place> places, Span warm, Span cold, Span wet, Span rain, Side side, Holder<Biome> land) {
        boolean fits(Air a, boolean low) {
            return warm.holds(a.warm) && cold.holds(a.cold) && wet.holds(a.wet) && rain.holds(a.rain) && (side == Side.ANY || low == (side == Side.LOW));
        }
    }

    /**
     * The kinds of place the game's biome table tells apart by everything but the climate: how far inland a column lies, how
     * worn its ground is, and how far it is from the rivers to the ridges between them.
     */
    public enum Place implements StringRepresentable {
        MUSHROOMS('m'), DEEP_SEA('D'), SEA('s'), CLIFFS('C'), BEACH('B'), RIVER('R'),
        /** Flat wet ground: the game's swamps, and the rivers through them. */
        FLATS('F'), RIVER_FLATS('r'),
        LOWLAND('L'),
        /** Lowland that is windswept in a savanna's climate. */
        WINDY('w'),
        /** Land farther in, badlands in a desert's climate. */
        MESA('M'),
        /** The foot of a mountain, under snow in a cold climate. */
        FOOT('T'), SLOPE('S'), PLATEAU('P'), CRAGS('G'), PEAK('^');

        private final char sign;

        Place(char sign) { this.sign = sign; }

        /**
         * The game's table (OverworldBiomeBuilder, 1.20.1), without its climates: from the valleys up to the peaks, each at the
         * coast, a little, farther and far inland, from the steepest ground to the most worn. {@code b} and {@code d}: beach on
         * the rivers' low side, windy or plain lowland on the other.
         */
        private static final String[][] TABLE = {
                {"RRRRRRR", "RRRRRRr", "MMRRRRr", "MMRRRRr"},
                {"CCCBBbB", "MMLLLwF", "TTMMLLF", "TTMMLLF"},
                {"CCCLdbd", "STLLLwF", "STMMLGF", "SPPMLGF"},
                {"LLLLLwL", "STLLLwL", "^SPMLGL", "^SPPLGL"},
                {"^TLLLGL", "^TLLLGL", "^^PMLGL", "^^PPLGL"}};
        private static final double[] INLAND = {-1.05, -0.455, -0.19, -0.11, 0.03, 0.3}, WORN = {-0.78, -0.375, -0.2225, 0.05, 0.45, 0.55};
        private static final Place[] BY_SIGN = new Place[128];

        static { for (Place p : values()) BY_SIGN[p.sign] = p; }

        /** The place for a continentalness, an erosion and a weirdness, as the game reads them. */
        public static Place of(double inland, double worn, double weird) {
            int c = band(INLAND, inland);
            if (c < 3) return c == 0 ? MUSHROOMS : c == 1 ? DEEP_SEA : SEA;
            char at = TABLE[slice(Math.abs(weird))][c - 3].charAt(band(WORN, worn));
            boolean low = weird < 0;
            return at == 'b' ? low ? BEACH : WINDY : at == 'd' ? low ? BEACH : LOWLAND : BY_SIGN[at];
        }

        private static int band(double[] edges, double v) {
            int i = 0;
            while (i < edges.length && v >= edges[i]) i++;
            return i;
        }

        /** Valley, low, middle, high or peak: the ridges fall away again past their crests. */
        private static int slice(double a) {
            return a < 0.05 ? 0 : a < 0.26666668 ? 1 : a < 0.4 ? 2 : a < 0.56666666 ? 3 : a < 0.7666667 ? 4 : a < 0.93333334 ? 3 : 2;
        }

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /** Whether the weirdness lies on the rivers' low side. A valley's own lands are the high side's, as in the game's table. */
    public static boolean low(double weird) { return weird <= -0.05; }

    /** The chart laid over one world: its rules by place, and the raggedness of its lines from the world's seed. */
    public static final class Chart {
        private final LandLayout layout;
        private final Rule[][] byPlace = new Rule[Place.values().length][];
        private final Perlin warmth, wetness;

        public Chart(LandLayout layout, long seed) {
            this.layout = layout;
            warmth = new Perlin(seed ^ 0x1A_70_07_01L);
            wetness = new Perlin(seed ^ 0x1A_70_07_02L);
            for (Place p : Place.values()) {
                List<Rule> own = new ArrayList<>();
                for (Rule r : layout.rules) if (r.places.contains(p)) own.add(r);
                byPlace[p.ordinal()] = own.toArray(Rule[]::new);
            }
        }

        /** Whether the chart says what lies where the pack puts this biome. */
        public boolean covers(Holder<Biome> b) { return layout.covers.contains(b); }

        /**
         * The measures over a column.
         *
         * @param temperature the climate's own, and its {@code humidity}
         * @param level       how high over the sea the pack puts its ground there
         */
        public Air air(int x, int z, double temperature, double humidity, double level) {
            double s = layout.ragged.size, warm = temperature + layout.ragged.warm * warmth.fbm2(x / s, z / s, 3);
            double rain = humidity + layout.ragged.wet * wetness.fbm2(x / s, z / s, 3);
            return new Air(warm, layout.climb.cold(warm, level), layout.drying.wet(warm, rain), rain);
        }

        /** The land of a place under such air, or null where no rule fits (the check that writes the chart leaves no such gap). */
        public Holder<Biome> land(Place place, boolean low, Air air) {
            for (Rule r : byPlace[place.ordinal()]) if (r.fits(air, low)) return r.land;
            return null;
        }
    }
}
