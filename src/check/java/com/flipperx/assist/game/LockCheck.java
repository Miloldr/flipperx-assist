package com.flipperx.assist.game;

import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

public class LockCheck {
    public static final String RULES = "[{\"in\": \"inventory\", \"title\": \"bazaar|auction|\\\\u279c|^order options$|at what price|how many|how much do you want to pay|^confirm.*(instant|buy order|sell offer)\", \"need\": \"item\"}, {\"title\": \"bazaar orders$\", \"need\": \"order\"}, {\"title\": \"\\\\u279c\", \"name\": \"^(create sell offer|sell instantly)$\", \"need\": \"product\", \"product\": 13}, {\"name\": \"^sell inventory now$\", \"need\": \"holding\", \"mark\": false}]";

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static ItemStack item(String name, String... lore) {
        ItemStack st = new ItemStack(Items.PAPER);
        st.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        List<Component> lines = new ArrayList<>();
        for (String l : lore) lines.add(Component.literal(l));
        st.set(DataComponents.LORE, new ItemLore(lines));
        return st;
    }

    private static List<Slot> menu(Object... at) {
        SimpleContainer top = new SimpleContainer(54);
        Inventory inv = new Inventory(null, null);
        for (int i = 0; i < at.length; i += 2) {
            int slot = (Integer) at[i];
            if (slot >= 100) inv.setItem(slot - 100, (ItemStack) at[i + 1]);
            else top.setItem(slot, (ItemStack) at[i + 1]);
        }
        List<Slot> out = new ArrayList<>();
        for (int i = 0; i < 54; i++) out.add(new Slot(top, i, 0, 0));
        for (int i = 0; i < 36; i++) out.add(new Slot(inv, i, 0, 0));
        for (int i = 0; i < out.size(); i++) out.get(i).index = i;
        return out;
    }

    private static void receive(String items, String rules) {
        Locks.receive(JsonParser.parseString("{\"items\":" + items + ",\"orders\":[{\"name\":\"Plasma\",\"side\":\"buy\","
                + "\"price\":290432.5}],\"blocked\":\"No\"" + (rules == null ? "" : ",\"rules\":" + rules) + "}").getAsJsonObject());
    }

    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createLookup()).forEach(c -> c.apply());
        String page = "Forge \u279c Plasma", mine = "i:plasma";
        List<Slot> plasma = menu(10, item("\u00a7aBuy Instantly"), 11, item("\u00a76Sell Instantly"), 13, item("\u00a7aPlasma"),
                15, item("\u00a7aCreate Buy Order"), 16, item("\u00a76Create Sell Offer"), 109, item("\u00a7aPlasma"), 110, item("Sorrow"));
        receive("[\"Plasma\"]", RULES);
        check(mine.equals(Locks.lockedBy(page, plasma, plasma.get(16))), "Create Sell Offer on a locked item's page");
        check(mine.equals(Locks.lockedBy(page, plasma, plasma.get(11))), "Sell Instantly on a locked item's page");
        check(Locks.lockedBy(page, plasma, plasma.get(10)) == null && Locks.lockedBy(page, plasma, plasma.get(15)) == null, "Buying stays open");
        check(mine.equals(Locks.lockedBy(page, plasma, plasma.get(63))) && Locks.lockedBy(page, plasma, plasma.get(64)) == null,
                "Only the input's own stack");
        check(Locks.lockedBy(page, plasma, plasma.get(0)) == null && Locks.lockedBy(page, plasma, null) == null, "Empty slots");
        check(Locks.lockedBy("Craft Item", plasma, plasma.get(63)) == null, "Free in the crafting grid");

        List<Slot> sorrow = menu(13, item("Sorrow"), 16, item("Create Sell Offer"));
        check(Locks.lockedBy("Dwarven Mines \u279c Sorrow", sorrow, sorrow.get(16)) == null, "Another item's page is free");
        check(Locks.lockedBy(page, menu(16, item("Create Sell Offer")), menu(16, item("Create Sell Offer")).get(16)) == null,
                "A page still loading locks nothing");

        List<Slot> bazaar = menu(47, item("Sell Inventory Now"), 109, item("Plasma"), 110, item("Sorrow"));
        check(Locks.lockedBy("Bazaar \u279c Oddities", bazaar, bazaar.get(47)) != null, "Selling all with an input held");
        List<Slot> orders = menu(19, item("\u00a7a\u00a7lBUY \u00a7aPlasma", "\u00a77Price per unit: \u00a76290,432.5 coins"),
                20, item("BUY Plasma", "Price per unit: 250,000 coins"), 21, item("SELL Plasma", "Price per unit: 290,432.5 coins"));
        check(Locks.lockedBy("Your Bazaar Orders", orders, orders.get(19)) != null, "Our own order");
        check(Locks.lockedBy("Your Bazaar Orders", orders, orders.get(20)) == null
                && Locks.lockedBy("Your Bazaar Orders", orders, orders.get(21)) == null, "Not one at another price or side");

        check(Locks.unlock("Bazaar \u279c Oddities", bazaar, bazaar.get(47)), "The key opens it");
        check(Locks.lockedBy("Bazaar \u279c Oddities", bazaar, bazaar.get(47)) == null
                && Locks.lockedBy(page, plasma, plasma.get(16)) == null, "For a minute, the page too");
        check(!Locks.unlock(page, plasma, plasma.get(15)), "Nothing to open on a free button");

        receive("[\"Sorrow\"]", "[{\"title\":\"^Storage$\",\"slots\":[4]}]");
        List<Slot> storage = menu(4, item("Ender Chest"), 5, item("Backpack"));
        check(Locks.lockedBy("Storage", storage, storage.get(4)) != null && Locks.lockedBy("Storage", storage, storage.get(5)) == null,
                "A slot the server picked");
        check(Locks.lockedBy("Dwarven Mines \u279c Sorrow", sorrow, sorrow.get(16)) == null, "New rules replace the old");
        receive("[\"Sorrow\"]", null);
        check(Locks.lockedBy("Storage", storage, storage.get(4)) == null, "No rules, nothing locked");

        receive("[\"Plasma\"]", RULES);
        check(Locks.unlock(page, plasma, plasma.get(16)), "Opened with the key");
        Locks.clear();
        check(Locks.lockedBy("Bazaar \u279c Oddities", bazaar, bazaar.get(47)) == null
                && Locks.lockedBy("Your Bazaar Orders", orders, orders.get(19)) == null, "Nothing locked once the link ends");
        receive("[\"Plasma\"]", RULES);
        check(mine.equals(Locks.lockedBy(page, plasma, plasma.get(16))), "The key's minute ends with the link");
        System.out.println("LockCheck passed");
    }
}
