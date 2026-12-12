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
package mod.gottsch.neo.gottschcore.bst;

import mod.gottsch.neo.gottschcore.spatial.Coords;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.common.util.ValueIOSerializable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link CoordsIntervalTree.NBTSerializer} keeps the tree's shape, dimensions and each node's own payload.
 *
 * @author Mark Gottschling on 12/12/2026
 */
class CoordsIntervalTreeSaveTest {
    static class Payload implements ValueIOSerializable {
        String name = "";

        static Payload of(String name) {
            Payload payload = new Payload();
            payload.name = name;
            return payload;
        }

        @Override
        public void serialize(ValueOutput output) {
            output.putString("name", name);
        }

        @Override
        public void deserialize(ValueInput input) {
            name = input.getStringOr("name", "missing");
        }
    }

    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static CoordsInterval<Payload> interval(int x, String name, String dimension) {
        return new CoordsInterval<>(new Coords(x, 60, 0), new Coords(x + 5, 70, 5), Payload.of(name), dimension);
    }

    @Test
    void roundTrip() {
        RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        CoordsIntervalTree<Payload> tree = new CoordsIntervalTree<>();
        tree.insert(interval(50, "root", "minecraft:the_nether"));
        tree.insert(interval(10, "left", null));   // null is the overworld, which sorts before the nether
        tree.insert(interval(90, "right", "minecraft:the_nether"));

        CoordsIntervalTree.NBTSerializer<Payload> serializer = new CoordsIntervalTree.NBTSerializer<>(Payload::new);
        CompoundTag tag = new CompoundTag();
        serializer.save(tree, tag, "tree", registries);
        CoordsInterval<Payload> root = (CoordsInterval<Payload>) serializer.load(tag, "tree", registries).getRoot();

        assertEquals("root", root.getData().name);
        assertEquals("minecraft:the_nether", root.getDimension());
        assertEquals(new Coords(50, 60, 0), root.getCoords1());
        assertEquals(tree.getRoot().getMin(), root.getMin());
        assertEquals(tree.getRoot().getMax(), root.getMax());
        assertEquals("left", root.getLeft().getData().name);
        assertEquals("right", root.getRight().getData().name);
        assertNull(((CoordsInterval<Payload>) root.getLeft()).getDimension());
    }
}
