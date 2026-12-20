package justfatlard.lets_cook.mixin;

import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A furnace's fire and progress, which its own menu reads and a Pandorical screen has to ask for. */
@Mixin(AbstractFurnaceBlockEntity.class)
public interface FurnaceDataAccessor {
	@Accessor("dataAccess")
	ContainerData letsCook$data();
}
