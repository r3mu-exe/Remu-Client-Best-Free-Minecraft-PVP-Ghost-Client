package dev.renderbridge.feature.attack.quell.modules.impl.combat;

import dev.renderbridge.util.ProtectedText;

import dev.renderbridge.feature.attack.quell.settings.RegistryListSetting;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EmptyBlockView;

final class RivePassBlocks extends RegistryListSetting<Block> {
    RivePassBlocks(CharSequence label, Supplier<Registry<Block>> registry) {
        super(label, registry);
        setEntrySelected(Blocks.COBWEB, true);
    }

    @Override
    public Function<Block, String> getEntryLabel() {
        return block -> new ItemStack(block.asItem()).getName().getString();
    }

    @Override
    public Predicate<Block> getEntryFilter() {
        return block -> block.getDefaultState().getCollisionShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN).isEmpty();
    }

    @Override
    public boolean isVisible() {
        return RivePassModule.interact.getValue();
    }
}
