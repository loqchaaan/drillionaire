package com.dragon.drill.content;

import com.dragon.drill.game.Tool;
import com.dragon.drill.game.ToolSkills;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * A tool (v0.5): left-click digs like the pick, right-click is its skill (ToolSkills). The hammer and the sword are
 * held to charge and fire on release.
 */
public class AbyssToolItem extends Item {
    public final Tool tool;

    public AbyssToolItem(Tool tool, Properties props) {
        super(props);
        this.tool = tool;
    }

    private boolean charged() {
        return tool == Tool.HAMMER || tool == Tool.SWORD;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (charged()) {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        if (player instanceof ServerPlayer sp) ToolSkills.use(sp, tool, 0);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return charged() ? 72000 : 0;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return charged() ? UseAnim.SPEAR : UseAnim.NONE;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (entity instanceof ServerPlayer sp) ToolSkills.use(sp, tool, getUseDuration(stack) - timeLeft);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("drillionaire.tool." + tool.id + ".skill").withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("drillionaire.tool." + tool.id + ".desc").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("drillionaire.tool.tip_cd", tool.cooldownSeconds).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable("drillionaire.tool.tip_dig").withStyle(ChatFormatting.DARK_GRAY));
    }
}
