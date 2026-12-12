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
import mod.gottsch.neo.gottschcore.util.ModUtil;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * this class is meant to be used in Structure NBTs only as a marker
 * where a block extending StructureMobSetBlock block will be placed.
 * @author by Mark Gottschling on 8/14/2025
 */
public abstract class StructureMobSetBlockEntity extends BlockEntity {
    public static final String MOBSET = "mobSet";
    public static final String MOBSETS = "mobSets";
    public static final String PROXIMITY = "proximity";
    public static final String TARGET_BLOCK = "targetBlock";

    private Identifier mobSet;
    private List<Identifier> mobSets;
    private int proximity;
    private Identifier targetBlock;

    public StructureMobSetBlockEntity(BlockEntityType<?> entityType, BlockPos pos, BlockState state) {
        super(entityType, pos, state);
    }

    @Override
    public void loadAdditional(ValueInput input) {
        try {
            super.loadAdditional(input);
            try {
                // read the custom name
                input.getString(MOBSET).flatMap(ModUtil::asLocation).ifPresent(this::setMobSet);
                input.listOrEmpty(MOBSETS, Codec.STRING).stream()
                        .filter(str -> !str.isEmpty())
                        .map(ModUtil::asLocation)
                        .forEach(location -> location.ifPresent(this.getMobSets()::add));
                this.proximity = input.getIntOr(PROXIMITY, this.proximity);
                input.getString(TARGET_BLOCK).flatMap(ModUtil::asLocation).ifPresent(this::setTargetBlock);
            } catch (Exception e) {
                GottschCore.LOGGER.error("error reading StructureMobSetBlockEntity properties from tag:", e);
            }
        } catch(Exception e) {
            GottschCore.LOGGER.error(e);
            throw e;
        }
    }

    /**
     *
     */
    @Override
    public void saveAdditional(ValueOutput output) {
        try {
            super.saveAdditional(output);

            Optional.ofNullable(getMobSet())
                    .ifPresent(mobSet -> output.putString(MOBSET, getMobSet().toString()));

            if (getMobSets() != null && !getMobSets().isEmpty()) {
                ValueOutput.TypedOutputList<String> list = output.list(MOBSETS, Codec.STRING);
                getMobSets().forEach(name -> list.add(name.toString()));
            }

            output.putInt(PROXIMITY, this.proximity);

            Optional.ofNullable(getTargetBlock())
                    .ifPresent(block -> output.putString(TARGET_BLOCK, block.toString()));

        } catch(Exception e) {
            GottschCore.LOGGER.error(e);
            throw e;
        }
    }

    public Identifier getMobSet() {
        return mobSet;
    }

    public void setMobSet(Identifier mobSet) {
        this.mobSet = mobSet;
    }

    public List<Identifier> getMobSets() {
        return mobSets != null ? mobSets : (mobSets = new ArrayList<>());
    }

    public void setMobSets(List<Identifier> mobSets) {
        this.mobSets = mobSets;
    }

    public int getProximity() {
        return proximity;
    }

    public void setProximity(int proximity) {
        this.proximity = proximity;
    }

    public Identifier getTargetBlock() {
        return targetBlock;
    }

    public void setTargetBlock(Identifier targetBlock) {
        this.targetBlock = targetBlock;
    }
}
