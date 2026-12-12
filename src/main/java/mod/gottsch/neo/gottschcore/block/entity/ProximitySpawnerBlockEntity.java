package mod.gottsch.neo.gottschcore.block.entity;

import mod.gottsch.neo.gottschcore.GottschCore;
import mod.gottsch.neo.gottschcore.random.RandomHelper;
import mod.gottsch.neo.gottschcore.size.DoubleRange;
import mod.gottsch.neo.gottschcore.spatial.Coords;
import mod.gottsch.neo.gottschcore.spatial.ICoords;
import mod.gottsch.neo.gottschcore.world.WorldInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.common.MonsterRoomHooks;
import org.apache.commons.lang3.StringUtils;

import java.util.Optional;

/**
 * @author Mark Gottschling on Jul 12, 2019
 *
 */
public class ProximitySpawnerBlockEntity extends AbstractProximityBlockEntity {
	private static final String MOB_NAME = "mobName";
	private static final String MIN_MOBS = "mobNumMin";
	private static final String MAX_MOBS = "mobNumMax";

	private Identifier mobName;
	private DoubleRange mobNum;

	/**
	 * 
	 */
	public ProximitySpawnerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	/**
	 * @param proximity
	 */
	public ProximitySpawnerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, double proximity) {
		super(type, pos, state, proximity);
	}

	/**
	 * 
	 */
	@Override
	public void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		try {
			// read the custom name
			Optional<String> savedName = input.getString(MOB_NAME);
			if (savedName.isPresent()) {
				this.mobName = Identifier.parse(savedName.get());
			} else {
				// select a random mob
				EntityType<?> entityType = MonsterRoomHooks.getRandomMonsterRoomMob(level.getRandom());

				this.mobName = EntityType.getKey(entityType);
			}
			if (getMobName() == null || StringUtils.isBlank(getMobName().toString())) {
				defaultMobSpawnerSettings();
				return;
			}

			int min = input.getIntOr(MIN_MOBS, 1);
			int max = input.getIntOr(MAX_MOBS, 1);
			this.mobNum = new DoubleRange(min, max);
		} catch (Exception e) {
			GottschCore.LOGGER.error("error reading ProximitySpanwerBlockEntity properties from tag:", e);
		}
	}

	/**
	 * 
	 */
	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (getMobName() == null || StringUtils.isBlank(getMobName().toString())) {        	
			defaultMobSpawnerSettings();
		}
		output.putString(MOB_NAME, getMobName().toString());
		output.putInt(MIN_MOBS, getMobNum().getMinInt());
		output.putInt(MAX_MOBS, getMobNum().getMaxInt());
	}

	/**
	 * 
	 */
	private void defaultMobSpawnerSettings() {
		setMobName(Identifier.fromNamespaceAndPath("minecraft", "zombie"));
		setMobNum(new DoubleRange(1, 1));
		setProximity(5.0D);
	}

	/**
	 * NOTE this was not working when calling the super.update()
	 */
	public void tickServer() {
		// this is copied fromt he abstract
		if (this.level.isClientSide()) {
			return;
		}

		boolean isTriggered = false;
		double proximitySq = getProximity() * getProximity();
		if (proximitySq < 1) {
			proximitySq = 1;
		}

		// for each player
		for (Player player : getLevel().players()) {
			// get the distance
			double distanceSq = player.distanceToSqr(this.getBlockPos().getX(), getBlockPos().getY(), getBlockPos().getZ());
			if (!isTriggered && !this.isDead() && (distanceSq < proximitySq)) {
				GottschCore.LOGGER.debug("proximity @ -> {} was met.", new Coords(getBlockPos()).toShortString());
				isTriggered = true;
				// exectute action
				GottschCore.LOGGER.debug("proximity pos -> {}", this.getBlockPos());
				execute(level, level.getRandom(), new Coords(this.getBlockPos()), new Coords(player.blockPosition()));
				// NOTE: does not self-destruct that is up to the execute action to perform
			}
			if (this.isDead()) {
				break;
			}
		}
	}
	
	/**
	 * 
	 */
	@Override
	public void execute(Level world, RandomSource random, ICoords blockCoords, ICoords playerCoords) {
		if (world.isClientSide()) {
			return;
		}
		ServerLevel level = (ServerLevel)world;

		Optional<EntityType<?>> entityType = BuiltInRegistries.ENTITY_TYPE.getOptional(getMobName());
		if (!entityType.isPresent()) {
			GottschCore.LOGGER.debug("unable to get entityType -> {}", getMobName());
			selfDestruct();
			return;
		}
		GottschCore.LOGGER.debug("got entityType -> {}", getMobName());

		int count = 0;
		int numberOfMobs = RandomHelper.randomInt(random, getMobNum().getMinInt(), getMobNum().getMaxInt());
		for (int x = 0; x < numberOfMobs; x++) {
			for (int i = 0; i < 20; i++) { // 20 tries
				// TODO these should be doubles so they can be anywhere on a block
				// TODO see base spawner for positioning code
				int spawnX = blockCoords.getX() + Mth.nextInt(level.getRandom(), 1, 2) * Mth.nextInt(level.getRandom(), -1, 1);
				int spawnY = blockCoords.getY() + Mth.nextInt(level.getRandom(), 1, 2) * Mth.nextInt(level.getRandom(), -1, 1);
				int spawnZ = blockCoords.getZ() + Mth.nextInt(level.getRandom(), 1, 2) * Mth.nextInt(level.getRandom(), -1, 1);

				ICoords spawnCoords = new Coords(spawnX, spawnY, spawnZ);

				boolean isSpawned = false;
				if (!WorldInfo.isClientSide(level)) {
					SpawnPlacementType placement = SpawnPlacements.getPlacementType(entityType.get());
					BlockState state = level.getBlockState(spawnCoords.toPos());
					if (NaturalSpawner.isValidEmptySpawnBlock(level, spawnCoords.toPos(), state, state.getFluidState(), entityType.get())) {
						Entity mob = entityType.get().create(level, EntitySpawnReason.TRIGGERED);
						if (mob == null) {
							// since 1.21.2 create() returns null when the mob can't exist here, e.g. a monster in Peaceful
							continue;
						}
						mob.setPos((double)spawnX, (double)spawnY, (double)spawnZ);
						level.addFreshEntityWithPassengers(mob);
						isSpawned = true;
					}

					if (isSpawned) {
						for (int p = 0; p < 20; p++) {
							double xSpeed = random.nextGaussian() * 0.02D;
							double ySpeed = random.nextGaussian() * 0.02D;
							double zSpeed = random.nextGaussian() * 0.02D;
							level.sendParticles(ParticleTypes.POOF, spawnCoords.getX() + 0.5D, spawnCoords.getY(), spawnCoords.getZ() + 0.5D, 1, xSpeed, ySpeed, zSpeed, (double)0.15F);
						}
						count++;
						// if the desired count is met within this try block then break
						if (count >= numberOfMobs) {
							break;
						}
					}
				}
			}
			// if the desired count is already met then break else do any 20x tries
			if (count >= numberOfMobs) {
				break;
			}
		}
		selfDestruct();
	}

	/**
	 * 
	 */
	private void selfDestruct() {
		GottschCore.LOGGER.debug("self-destructing @ {}", getBlockPos()); 
		this.setDead(true);
		this.getLevel().setBlock(getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
		this.getLevel().removeBlockEntity(getBlockPos());
	}

	/**
	 * @return the mobName
	 */
	public Identifier getMobName() {
		return mobName;
	}

	/**
	 * @param mobName the mobName to set
	 */
	public void setMobName(Identifier mobName) {
		this.mobName = mobName;
	}

	/**
	 * @return the mobNum
	 */
	public DoubleRange getMobNum() {
		return mobNum;
	}

	/**
	 * @param mobNum the mobNum to set
	 */
	public void setMobNum(DoubleRange mobNum) {
		this.mobNum = mobNum;
	}
}