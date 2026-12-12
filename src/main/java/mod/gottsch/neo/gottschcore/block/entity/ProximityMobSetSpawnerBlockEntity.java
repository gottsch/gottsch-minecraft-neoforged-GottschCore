/*
 * This file is part of Treasure2.
 * Copyright (c) 2025 Mark Gottschling (gottsch)
 *
 * Treasure2 is free software: you can redistribute it and/or modify
 * it under the terms of the Open Software Licence 3.0.
 *
 * Treasure2 is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * Open Software Licence 3.0 for more details.
 *
 * You should have received a copy of the Open Software Licence
 * along with Treasure2. If not, see <https://www.tldrlegal.com/license/open-software-licence-3-0>.
 */
package mod.gottsch.neo.gottschcore.block.entity;

import mod.gottsch.neo.gottschcore.GottschCore;
import mod.gottsch.neo.gottschcore.mobset.MobSetDataRegistry;
import mod.gottsch.neo.gottschcore.random.RandomHelper;
import mod.gottsch.neo.gottschcore.random.WeightedCollection;
import mod.gottsch.neo.gottschcore.size.IntegerRange;
import mod.gottsch.neo.gottschcore.spatial.Coords;
import mod.gottsch.neo.gottschcore.spatial.ICoords;
import mod.gottsch.neo.gottschcore.util.SpawnUtil;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

public class ProximityMobSetSpawnerBlockEntity extends AbstractProximityBlockEntity {
    public static final String MOBSET_NAME = "mobSetName";
    public static final String MOBSET_NAMES = "mobSetNames";
    public static final String MIN_MOBS = "minMobs";
    public static final String MAX_MOBS = "maxMobs";

    private static final Identifier DEFAULT_MOB = Identifier.parse("minecraft:zombie");

    private Identifier mobSetName;
    private List<Identifier> mobSetNames;
    private IntegerRange mobSizeRange;

    public ProximityMobSetSpawnerBlockEntity(Supplier<BlockEntityType<?>> type, BlockPos pos, BlockState state) {
        super(type.get(), pos, state);
    }

    /**
     * @param pos
     * @param state
     */
    public ProximityMobSetSpawnerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public ProximityMobSetSpawnerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, double proximity) {
        super(type, pos, state, proximity);
    }

    @Override
    public void loadAdditional(ValueInput input) {
        super.loadAdditional(input);

        try {
            input.getString(MOBSET_NAME)
                    .filter(str -> !str.isEmpty())
                    .map(Identifier::parse)
                    .ifPresent(this::setMobSetName);

            input.listOrEmpty(MOBSET_NAMES, Codec.STRING).stream()
                    .filter(str -> !str.isEmpty())
                    .map(Identifier::parse)
                    .forEach(this.getMobSetNames()::add);

            int min = input.getIntOr(MIN_MOBS, 1);
            int max = input.getIntOr(MAX_MOBS, 1);
            this.mobSizeRange = new IntegerRange(min, max);
        } catch (Exception e) {
            GottschCore.LOGGER.error("error reading ProximityMobSetSpawnerBlockEntity properties:", e);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        try {
            if (getMobSetName() != null) {
                output.putString(MOBSET_NAME, getMobSetName().toString());
            }
            if (getMobSetNames() != null && !getMobSetNames().isEmpty()) {
                ValueOutput.TypedOutputList<String> list = output.list(MOBSET_NAMES, Codec.STRING);
                getMobSetNames().forEach(name -> list.add(name.toString()));
            }
            output.putInt(MIN_MOBS, this.getMobSizeRange().getMin());
            output.putInt(MAX_MOBS, this.getMobSizeRange().getMax());


        } catch (Exception e) {
            GottschCore.LOGGER.error(e);
            throw e;
        }
    }

    private void defaultMobSpawnerSettings() {
        setMobSetName(Identifier.fromNamespaceAndPath("minecraft", "small_zombie_group"));
        this.setMobSizeRange(new IntegerRange(1, 1));
        this.setProximity(5.0);
    }

    /**
     *
     */
    public void tickServer() {
        if (!this.level.isClientSide()) {
            boolean isTriggered = false;
            double proximitySq = this.getProximity() * this.getProximity();
            if (proximitySq < 1.0) {
                proximitySq = 1.0;
            }

            Iterator players = this.getLevel().players().iterator();

            while (players.hasNext()) {
                Player player = (Player) players.next();
                double distanceSq = player.distanceToSqr((double) this.getBlockPos().getX(), (double) this.getBlockPos().getY(), (double) this.getBlockPos().getZ());
                if (!isTriggered && !this.isDead() && distanceSq < proximitySq) {
                    GottschCore.LOGGER.debug("proximity @ -> {} was met.", (new Coords(this.getBlockPos())).toShortString());
                    isTriggered = true;
                    GottschCore.LOGGER.debug("proximity pos -> {}", this.getBlockPos());
                    this.execute(this.level, this.level.getRandom(), new Coords(this.getBlockPos()), new Coords(player.blockPosition()));
                }

                if (this.isDead()) {
                    break;
                }
            }

        }
    }

    public void execute(Level world, RandomSource random, ICoords blockCoords, ICoords playerCoords) {
        if (world.isClientSide()) {
            return;
        }

        ServerLevel level = (ServerLevel) world;
        int numberOfMobs = RandomHelper.randomInt(random, this.getMobSizeRange().getMin(), this.getMobSizeRange().getMax());

        // resolve which mob set to use: an explicit single set, else a random pick from the list (deferred to trigger time)
        Identifier selectedMobSet = selectMobSetName(random);

        MobSetDataRegistry.get(selectedMobSet).ifPresent(data -> {
            WeightedCollection<Integer, Identifier> collection = new WeightedCollection<>();
            data.getMobs().forEach(weightedMob -> collection.add(weightedMob.weight(), weightedMob.id()));

            // for the number of mobs
            for (int i = 0; i < numberOfMobs; i++) {
                Identifier mobName = Optional.ofNullable(collection.next()).orElse(DEFAULT_MOB);

                BuiltInRegistries.ENTITY_TYPE.getOptional(mobName).ifPresentOrElse(entityType ->
                                // spawnMob() creates, positions and finalizes the mob; spawnAndAddMob() adds it to the world.
                                SpawnUtil.spawnAndAddMob(level, random, (EntityType<? extends LivingEntity>) entityType, blockCoords),
                        () -> {
                            GottschCore.LOGGER.debug("unable to get entityType -> {}", mobName);
                            collection.remove(mobName);
                        });
            }
        });
        // TODO this doesn't account for a wrong mobSet ID - do we ignore or use a default list?
        this.selfDestruct();
    }

    /**
     * Resolves the mob set to spawn from. Prefers the explicit single {@link #getMobSetName()};
     * otherwise selects one at random from {@link #getMobSetNames()}, deferring the choice to
     * trigger time so a regenerated/revisited structure can spawn a different set. Returns null
     * if none is configured.
     */
    private Identifier selectMobSetName(RandomSource random) {
        if (getMobSetName() != null) {
            return getMobSetName();
        }
        List<Identifier> names = getMobSetNames();
        if (names != null && !names.isEmpty()) {
            return names.get(random.nextInt(names.size()));
        }
        return null;
    }

    private void selfDestruct() {
        GottschCore.LOGGER.debug("self-destructing @ {}", this.getBlockPos());
        this.setDead(true);
        this.getLevel().setBlock(this.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
        this.getLevel().removeBlockEntity(this.getBlockPos());
    }

    public Identifier getMobSetName() {
        return mobSetName;
    }

    public void setMobSetName(Identifier mobSetName) {
        this.mobSetName = mobSetName;
    }

    public List<Identifier> getMobSetNames() {
        return mobSetNames != null ? mobSetNames : (mobSetNames = new ArrayList<>());
    }

    public void setMobSetNames(List<Identifier> mobSetNames) {
        this.mobSetNames = mobSetNames;
    }

    public IntegerRange getMobSizeRange() {
        return mobSizeRange;
    }

    public void setMobSizeRange(IntegerRange mobSizeRange) {
        this.mobSizeRange = mobSizeRange;
    }
}
