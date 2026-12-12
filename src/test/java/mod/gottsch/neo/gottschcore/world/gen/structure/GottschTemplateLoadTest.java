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
package mod.gottsch.neo.gottschcore.world.gen.structure;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link GottschTemplate} reads a structure file's size, palette, positions and block data.
 *
 * @author Mark Gottschling on 12/12/2026
 */
class GottschTemplateLoadTest {
    private static final int DATA_VERSION_1_21_1 = 3955;

    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void loadsBlocksAndCollectsMarkers() throws CommandSyntaxException {
        check(TagParser.parseCompoundFully("""
                {size:[2,3,4],
                 palette:[{id:"minecraft:stone"},{id:"minecraft:chest",properties:{facing:"east"}}],
                 blocks:[{pos:[0,0,0],state:0},{pos:[1,2,3],state:1,nbt:{id:"minecraft:chest",custom:"x"}}],
                 entities:[]}"""));
    }

    /** A 1.21.1 file names its palette entries "Name"/"Properties"; unfixed, every one of them reads as air. */
    @Test
    void a1211FileLoadsOnceDataFixed() throws CommandSyntaxException {
        CompoundTag old = TagParser.parseCompoundFully("""
                {size:[2,3,4],
                 palette:[{Name:"minecraft:stone"},{Name:"minecraft:chest",Properties:{facing:"east"}}],
                 blocks:[{pos:[0,0,0],state:0},{pos:[1,2,3],state:1,nbt:{id:"minecraft:chest",custom:"x"}}],
                 entities:[]}""");
        check(DataFixTypes.STRUCTURE.updateToCurrentVersion(DataFixers.getDataFixer(), old, DATA_VERSION_1_21_1));
    }

    private static void check(CompoundTag tag) {
        GottschTemplate template = new GottschTemplate();
        template.load(BuiltInRegistries.BLOCK, tag, List.of(Blocks.CHEST), new HashMap<>());

        assertEquals(new BlockPos(2, 3, 4), template.getSize());
        List<GottschTemplate.BlockInfo> chests =
                template.filterBlocks(BlockPos.ZERO, new PlacementSettings(), Blocks.CHEST, false);
        assertEquals(1, chests.size());
        assertEquals(new BlockPos(1, 2, 3), chests.getFirst().pos);
        assertEquals(Direction.EAST, chests.getFirst().state.getValue(ChestBlock.FACING));
        assertEquals("x", chests.getFirst().nbt.getStringOr("custom", ""));
        assertEquals(1, template.filterBlocks(BlockPos.ZERO, new PlacementSettings(), Blocks.STONE, false).size());
        assertEquals(1, template.getTagBlockMap().get(Blocks.CHEST).size());
    }
}
