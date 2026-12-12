/*
 * This file is part of  GottschCore.
 * Copyright (c) 2026 Mark Gottschling (gottsch)
 *
 * GottschCore is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * GottschCore is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with GottschCore.  If not, see <http://www.gnu.org/licenses/lgpl>.
 */
package mod.gottsch.neo.gottschcore.block.entity;

import mod.gottsch.neo.gottschcore.size.DoubleRange;
import mod.gottsch.neo.gottschcore.size.IntegerRange;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.storage.TagValueInput;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Block entity data survives a save and load through {@code ValueOutput}/{@code ValueInput}, and the layout on disk is
 * still the one the 1.21.1 build wrote, so upgraded worlds and authored structures keep their spawners.
 *
 * @author Mark Gottschling on 12/12/2026
 */
class BlockEntitySaveTest {
    private static final BlockPos POS = new BlockPos(1, 64, 2);
    private static final Identifier ZOMBIES = Identifier.parse("test:zombies");
    private static final Identifier SPIDERS = Identifier.parse("test:spiders");
    private static HolderLookup.Provider registries;

    /** the chest type only stands in for a consuming mod's registered type */
    private static class Marker extends StructureMobSetBlockEntity {
        Marker() {
            super(BlockEntityTypes.CHEST, POS, Blocks.CHEST.defaultBlockState());
        }
    }

    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    private static ProximityMobSetSpawnerBlockEntity mobSetSpawner() {
        return new ProximityMobSetSpawnerBlockEntity(BlockEntityTypes.CHEST, POS, Blocks.CHEST.defaultBlockState());
    }

    private static void load(BlockEntity entity, CompoundTag tag) {
        entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, tag));
    }

    private static ListTag strings(String... values) {
        ListTag list = new ListTag();
        for (String value : values) {
            list.add(StringTag.valueOf(value));
        }
        return list;
    }

    @Test
    void mobSetSpawnerRoundTrip() {
        ProximityMobSetSpawnerBlockEntity saved = mobSetSpawner();
        saved.setProximity(7.5D);
        saved.setDead(true);
        saved.setMobSetName(ZOMBIES);
        saved.setMobSetNames(List.of(ZOMBIES, SPIDERS));
        saved.setMobSizeRange(new IntegerRange(2, 4));

        ProximityMobSetSpawnerBlockEntity loaded = mobSetSpawner();
        load(loaded, saved.saveWithoutMetadata(registries));

        assertEquals(7.5D, loaded.getProximity());
        assertTrue(loaded.isDead());
        assertEquals(ZOMBIES, loaded.getMobSetName());
        assertEquals(List.of(ZOMBIES, SPIDERS), loaded.getMobSetNames());
        assertEquals(2, loaded.getMobSizeRange().getMin());
        assertEquals(4, loaded.getMobSizeRange().getMax());
    }

    @Test
    void mobSetSpawnerReadsThe1211Layout() {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("proximity", 9.0D);
        tag.put("mobSetNames", strings("test:zombies", "test:spiders"));
        tag.putInt("minMobs", 1);
        tag.putInt("maxMobs", 3);

        ProximityMobSetSpawnerBlockEntity loaded = mobSetSpawner();
        load(loaded, tag);

        assertEquals(9.0D, loaded.getProximity());
        assertEquals(List.of(ZOMBIES, SPIDERS), loaded.getMobSetNames());
        assertEquals(3, loaded.getMobSizeRange().getMax());
    }

    @Test
    void absentValuesUseTheDefaults() {
        ProximityMobSetSpawnerBlockEntity loaded = mobSetSpawner();
        load(loaded, new CompoundTag());
        assertEquals(5.0D, loaded.getProximity());
        assertEquals(1, loaded.getMobSizeRange().getMin());
        assertEquals(1, loaded.getMobSizeRange().getMax());
    }

    @Test
    void spawnerRoundTrip() {
        ProximitySpawnerBlockEntity saved =
                new ProximitySpawnerBlockEntity(BlockEntityTypes.CHEST, POS, Blocks.CHEST.defaultBlockState(), 6.0D);
        saved.setMobName(Identifier.parse("minecraft:husk"));
        saved.setMobNum(new DoubleRange(2, 5));

        ProximitySpawnerBlockEntity loaded =
                new ProximitySpawnerBlockEntity(BlockEntityTypes.CHEST, POS, Blocks.CHEST.defaultBlockState());
        load(loaded, saved.saveWithoutMetadata(registries));

        assertEquals(6.0D, loaded.getProximity());
        assertEquals(Identifier.parse("minecraft:husk"), loaded.getMobName());
        assertEquals(2, loaded.getMobNum().getMinInt());
        assertEquals(5, loaded.getMobNum().getMaxInt());
    }

    @Test
    void structureMarkerRoundTripAndLayout() {
        Marker saved = new Marker();
        saved.setMobSet(ZOMBIES);
        saved.setMobSets(List.of(SPIDERS));
        saved.setProximity(8);
        saved.setTargetBlock(Identifier.parse("test:spawner"));

        CompoundTag tag = saved.saveWithoutMetadata(registries);
        assertEquals(strings("test:spiders"), tag.get("mobSets"));

        Marker loaded = new Marker();
        load(loaded, tag);
        assertEquals(ZOMBIES, loaded.getMobSet());
        assertEquals(List.of(SPIDERS), loaded.getMobSets());
        assertEquals(8, loaded.getProximity());
        assertEquals(Identifier.parse("test:spawner"), loaded.getTargetBlock());
    }
}
