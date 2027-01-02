package com.kirill.carworkbench.block;

import com.kirill.carworkbench.menu.CarWorkbenchMenu;
import com.kirill.carworkbench.menu.WorkbenchLayout;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class CarWorkbenchBlock extends Block {
	private final WorkbenchLayout layout;

	public CarWorkbenchBlock(WorkbenchLayout layout, Properties properties) {
		super(properties);
		this.layout = layout;
	}

	@SuppressWarnings("deprecation")
	@Override
	public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (level.isClientSide) {
			return InteractionResult.SUCCESS;
		}
		player.openMenu(state.getMenuProvider(level, pos));
		return InteractionResult.CONSUME;
	}

	@SuppressWarnings("deprecation")
	@Override
	public MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
		return new SimpleMenuProvider((id, inventory, player) ->
				new CarWorkbenchMenu(layout, id, inventory, ContainerLevelAccess.create(level, pos)), getName());
	}
}
