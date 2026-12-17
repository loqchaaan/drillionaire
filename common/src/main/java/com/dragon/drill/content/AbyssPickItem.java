package com.dragon.drill.content;

import com.dragon.drill.Drillionaire;
import com.dragon.drill.game.AbyssGame;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Right-click: go to the abyss / back. Sneak + right-click: the upgrade screen. */
public class AbyssPickItem extends Item {
    public AbyssPickItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (level.isClientSide) Drillionaire.client.openUpgradeScreen();
        } else if (player instanceof ServerPlayer sp) {
            AbyssGame.travel(sp);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.drillionaire.abyss_pick.tip1").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.drillionaire.abyss_pick.tip2").withStyle(ChatFormatting.GRAY));
    }
}
