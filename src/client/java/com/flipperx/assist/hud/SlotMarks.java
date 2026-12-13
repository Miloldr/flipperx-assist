package com.flipperx.assist.hud;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.AssistState;
import com.flipperx.assist.game.GameUtil;
import com.flipperx.assist.game.Location;
import com.flipperx.assist.game.Locks;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class SlotMarks {
    private SlotMarks() {}

    public static AssistState.Mark markOf(Slot slot) {
        if (slot == null || slot.container instanceof Inventory || !Location.skyBlock()) return null;
        ItemStack stack = slot.getItem();
        if (stack == null || stack.isEmpty()) return null;
        return AssistClient.state().mark(slot.index, GameUtil.rawName(stack));
    }

    public static List<Component> lore(AbstractContainerScreen<?> screen, Slot slot, List<Component> lines) {
        if (slot == null) return lines;
        if (Location.skyBlock()) {
            List<String> lock = Locks.lore(screen, slot);
            if (!lock.isEmpty()) {
                lines = new ArrayList<>(lines);
                for (String line : lock) lines.add(Component.literal(line).withColor(0xFF5555));
            }
        }
        AssistState.Mark mark = markOf(slot);
        if (mark == null || mark.lore().isEmpty()) return lines;
        lines = new ArrayList<>(lines);
        for (String line : mark.lore().split("\n", -1)) {
            lines.add(Component.literal(line).withColor(mark.loreColor()));
        }
        return lines;
    }
}
