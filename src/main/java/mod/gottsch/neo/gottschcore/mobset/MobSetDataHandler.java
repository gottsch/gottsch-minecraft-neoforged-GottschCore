package mod.gottsch.neo.gottschcore.mobset;

import mod.gottsch.neo.gottschcore.GottschCore;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;


import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Data pack reload listener that loads mob set definitions into the {@link MobSetDataRegistry}.
 * <p>
 * Mob set JSON files are read from {@code data/<namespace>/mob_sets/} (parsed via {@link MobSetData#CODEC}).
 * <p>
 * GottschCore does not register this listener itself; a consuming mod must register it with the
 * data pack manager, e.g. from a NeoForge event handler
 * ({@code net.neoforged.neoforge.event.AddServerReloadListenersEvent}):
 * <pre>{@code
 * @SubscribeEvent
 * public static void onAddReloadListeners(AddServerReloadListenersEvent event) {
 *     event.addListener(Identifier.fromNamespaceAndPath(MODID, "mob_sets"), new MobSetDataHandler());
 * }
 * }</pre>
 *
 * @author by Mark Gottschling on 9/18/2025
 */
public class MobSetDataHandler extends SimpleJsonResourceReloadListener<MobSetData> {

    private static final String DATA_DIRECTORY = "mob_sets";

    public MobSetDataHandler() {
        super(MobSetData.CODEC, FileToIdConverter.json(DATA_DIRECTORY));
    }

    /**
     *
     * @param mobSets         The decoded mob sets by file id. A file that doesn't decode is logged and left out by
     *                        the superclass.
     * @param resourceManager The resource manager.
     * @param profilerFiller  The profiler.
     */
    @Override
    protected void apply(Map<Identifier, MobSetData> mobSets, ResourceManager resourceManager, ProfilerFiller profilerFiller) {
        GottschCore.LOGGER.info("loading mob_sets from data packs...");

        // clear the registry so removed/edited data packs don't leave stale entries behind on reload
        MobSetDataRegistry.clear();

        mobSets.forEach((location, newData) -> {
            try {
                // fetch existing data and decide whether to replace, merge, or register new
                MobSetDataRegistry.get(newData.getId())
                        .ifPresentOrElse(
                                existingData -> {
                                    // the incoming data declares whether it replaces or merges with existing data
                                    MobSetData finalData = newData.isReplace()
                                            ? newData
                                            : mergeMobSetData(existingData, newData); // delegate merging to a helper method
                                    // replace existing data with final data
                                    MobSetDataRegistry.register(finalData);
                                },
                                // register net new mob set
                                () -> MobSetDataRegistry.register(newData)
                        );
                if (GottschCore.LOGGER.isDebugEnabled()) {
                    GottschCore.LOGGER.debug("registered mob_set data -> {}", newData.getId());
                }
            } catch (Exception e) {
                GottschCore.LOGGER.error("failed to register mob_set data for {}: {}", location, e.getMessage());
            }
        });
    }

    /**
     * merges new MobSetData into an existing MobSetData object.
     * this is where the core logic from the original TODOs is implemented.
     * assumes MobSetData has appropriate setters or a builder for creating a new instance.
     */
    private MobSetData mergeMobSetData(MobSetData existingData, MobSetData newData) {
        // 1. update/replace Count
        MobSetData result = existingData.withCount(newData.getCount());

        // 2. merge mobs: use a Map for efficient lookups and updates
        Map<Identifier, WeightedMob> mergedMobs = result.getMobs().stream()
                .collect(Collectors.toMap(
                        WeightedMob::id,
                        Function.identity(),
                        (oldMob, newMob) -> oldMob // should not happen with distinct IDs
                ));

        // for each new mob, either update the existing one or add it
        newData.getMobs().forEach(newMob -> {
            mergedMobs.compute(newMob.id(), (mobId, existingMob) -> {
                if (existingMob != null) {
                    // mob found: update the existing mob with properties from the new mob.
                    return existingMob.withWeight(newMob.weight()); // Example update
                } else {
                    // Mob not found: Add the new mob.
                    return newMob;
                }
            });
        });

        // create the final MobSetData with the merged list of Mobs
        return result.withMobs(mergedMobs.values().stream().toList());
    }
}