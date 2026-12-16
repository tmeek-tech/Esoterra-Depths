package com.explorationremix.client.dh;

import com.seibel.distanthorizons.api.interfaces.block.IDhApiBlockStateWrapper;
import com.seibel.distanthorizons.core.dataObjects.fullData.FullDataPointIdMap;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;

import java.util.IdentityHashMap;

/**
 * What the blocks of a far column are, for ColumnSimplifier (0.39.3): read from the data source's own mapping of ids to
 * blocks, which Distant Horizons' API does not offer, so this names its classes (the same from 3.3.0 to 3.4.1). Called
 * only from client.dh.DhColumns on Distant Horizons' builder threads, which catches anything this throws and stops
 * using it.
 */
final class DhBlocks {
    /** One thread's last mapping and what each of its ids is. */
    private static final class Kinds {
        FullDataPointIdMap mapping;
        int filled;
        byte[] kind = new byte[0];
        int[] group = new int[0];
        final IdentityHashMap<Object, Integer> groups = new IdentityHashMap<>();
    }

    private static final ThreadLocal<Kinds> KINDS = ThreadLocal.withInitial(Kinds::new);

    private DhBlocks() {}

    /** The most drawn points a column of this source keeps, or 0 if it is not a data source this knows. */
    static int budget(Object source, int[] byDetail) {
        if (!(source instanceof FullDataSourceV2 s) || byDetail.length == 0) return 0;
        int d = Math.max(0, Math.min(byDetail.length - 1, s.getDataDetailLevel()));
        return byDetail[d];
    }

    /**
     * Fills in each point's kind and block group. Points of the same block in different biomes share a group.
     *
     * @return false when a point's id is not in the source's mapping (the column is then left as it is)
     */
    static boolean classify(Object source, long[] pts, int n, byte[] kinds, int[] groups) {
        FullDataPointIdMap mapping = ((FullDataSourceV2) source).mapping;
        Kinds k = KINDS.get();
        int max = mapping.getMaxValidId();
        if (k.mapping != mapping) {
            k.mapping = mapping;
            k.filled = 0;
            k.groups.clear();
        }
        if (max + 1 > k.filled) {
            if (k.kind.length < max + 1) {
                k.kind = java.util.Arrays.copyOf(k.kind, Math.max(max + 1, Math.max(64, k.kind.length * 2)));
                k.group = java.util.Arrays.copyOf(k.group, k.kind.length);
            }
            java.util.Arrays.fill(k.kind, k.filled, max + 1, (byte) -1);
            k.filled = max + 1;
        }
        try {
            for (int i = 0; i < n; i++) {
                int id = DhColumns.id(pts[i]);
                if (id < 0 || id > max) return false;
                byte kind = k.kind[id];
                if (kind < 0) {
                    Object block = mapping.getBlockStateWrapper(id);
                    kind = kindOf(block);
                    k.kind[id] = kind;
                    Integer g = k.groups.get(block);
                    if (g == null) {
                        g = k.groups.size();
                        k.groups.put(block, g);
                    }
                    k.group[id] = g;
                }
                kinds[i] = kind;
                groups[i] = k.group[id];
            }
        } catch (IndexOutOfBoundsException e) {
            return false;
        }
        return true;
    }

    /** As Distant Horizons draws it: open if it leaves it out (air, plants and other open blocks), else solid or liquid. */
    private static byte kindOf(Object block) {
        if (!(block instanceof IDhApiBlockStateWrapper b) || b.isAir()) return ColumnSimplifier.OPEN;
        if (b.isLiquid()) return ColumnSimplifier.LIQUID;
        if (b.isSolid() || b.getOpacity() >= 16) return ColumnSimplifier.SOLID;
        return ColumnSimplifier.OPEN;
    }
}
