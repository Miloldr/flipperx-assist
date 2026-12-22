import com.flipperx.assist.AssistState.Step;
import com.flipperx.assist.game.Compat;
import com.flipperx.assist.game.LockCheck;
import com.flipperx.assist.game.LockRules;
import com.flipperx.assist.game.Misclick;
import com.google.gson.JsonParser;

import java.util.List;

public class GuardCheck {
    static LockRules.Need need(List<LockRules.Rule> rules, String title, boolean inventory, int slot, String name) {
        for (LockRules.Rule r : rules) if (r.on(title) && r.covers(inventory, slot, name)) return r.need();
        return null;
    }

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static Step step(String json) {
        return Step.from(JsonParser.parseString(json).getAsJsonObject());
    }

    public static void main(String[] args) {
        Step sell = step("{\"kind\":\"click\",\"slot\":16,\"click\":\"right\",\"label\":\"Right click Create Sell Offer\","
                + "\"guard\":{\"block\":[15],\"button\":\"right\"}}");
        check(sell.guard().block().contains(15) && "right".equals(sell.guard().button()), "The guard is read");
        check(Misclick.wrong(sell, 15, 0), "Create Buy Order beside it is refused");
        check(Misclick.wrong(sell, 16, 0), "A left click on a right click step is refused");
        check(!Misclick.wrong(sell, 16, 1), "The right click goes through");
        check(!Misclick.wrong(sell, 13, 0), "A slot the server did not name goes through");

        check(Compat.button(0, 0, 1, 2) == 0 && Compat.button(1, 0, 1, 2) == 1 && Compat.button(3, 0, 1, 2) == 3,
                "Buttons before 26.3");
        check(Compat.button(1, 1, 3, 2) == 0 && Compat.button(3, 1, 3, 2) == 1 && Compat.button(2, 1, 3, 2) == 2
                && Compat.button(4, 1, 3, 2) == 3, "Buttons from 26.3");
        for (int b = 0; b < 5; b++) check(Compat.button(Compat.rawButton(b)) == b, "Button " + b + " there and back");

        check(sell.above(0).isEmpty(), "A right click without server text has no label");
        Step timed = step("""
                {"kind":"click","click":"left","cooldown_ms":1500,
                 "cue":{"wait":"Hold {time}s","detail":"Two items"}}
                """).ahead(16, sell);
        check(timed.above(timed.coolEnd() - 1451).equals("Hold 1.5s"), "Time follows the server template");
        check(timed.above(timed.coolEnd()).isEmpty(), "No extra prompt on a ready left click");
        check(timed.cue().detail().equals("Two items"), "Prediction kept the quantity");
        Step custom = step("""
                {"kind":"click","click":"left","cue":{"above":"Special action"}}
                """);
        check(custom.above(0).equals("Special action"), "The server chooses the exact label");

        Step ahead = step("{\"kind\":\"click\",\"label\":\"Click Best Offer -0.1\",\"guard\":{\"block\":[10,12,14,16]}}");
        Step placed = ahead.ahead(12, Step.NONE);
        check(placed.guard().block().size() == 4, "A step sent ahead keeps its guard where it lands");
        check(!Misclick.wrong(placed, 12, 0), "Its own slot is never refused by the block list");
        check(Misclick.wrong(placed, 14, 1), "The other price options are");

        Step flip = step("{\"kind\":\"click\",\"slot\":10,\"click\":\"right\",\"guard\":{\"button\":\"right\",\"swap\":true}}");
        check(Misclick.swaps(flip, 10, 0) && !Misclick.swaps(flip, 10, 1), "Only the wrong button is changed");
        check(!Misclick.swaps(flip, 11, 0), "Another slot keeps its button");
        check(!Misclick.swaps(sell, 16, 0), "Nothing is changed unless the server says so");
        Step soft = step("{\"kind\":\"click\",\"slot\":10,\"guard\":{\"button\":\"left\",\"soft\":true}}");
        check(soft.guard().soft() && !Misclick.swaps(soft, 10, 1), "A soft guard only tells the server");
        check(step("{\"kind\":\"command\",\"text\":\"viewauction x\",\"fill\":true}").fill()
                && !step("{\"kind\":\"command\",\"text\":\"ah\"}").fill(), "Tab fills what the server marks");

        Step craft = step("{\"kind\":\"click\",\"slot\":32,\"guard\":{\"clicks\":2,\"id\":\"a\"}}");
        check(!Misclick.extra(craft, 32, 1000) && !Misclick.extra(craft, 32, 1100), "The clicks asked for go through");
        check(Misclick.extra(craft, 32, 1200) && Misclick.extra(craft, 32, 1300), "One more is refused, however often");
        check(!Misclick.extra(craft, 13, 1300), "Another slot is not counted");
        check(!Misclick.extra(craft, 32, 4200) && Misclick.extra(craft, 32, 4300), "Let through later, once");
        Step next = step("{\"kind\":\"click\",\"slot\":32,\"guard\":{\"clicks\":1,\"id\":\"b\"}}");
        check(!Misclick.extra(next, 32, 4400) && Misclick.extra(next, 32, 4500), "A new craft has its own count");
        Step after = step("{\"kind\":\"close\",\"guard\":{\"block\":[32],\"ms\":2000}}");
        long now = System.currentTimeMillis();
        check(Misclick.extra(after, 32, now) && !Misclick.extra(after, 32, now + 5000), "Held for a moment after");
        check(!Misclick.extra(after, 31, now), "Close still works");

        Step bare = step("{\"kind\":\"click\",\"slot\":16}");
        check(bare.guard().empty() && !Misclick.wrong(bare, 15, 0), "No guard, nothing refused");
        check(step("{\"kind\":\"click\",\"slot\":3,\"guard\":{\"button\":\"middle\",\"block\":[\"x\"]}}").guard().empty(),
                "Anything unknown in a guard is dropped");
        check(!Misclick.wrong(step("{\"kind\":\"wait\",\"guard\":{\"block\":[1]}}"), 1, 0), "Only click steps");

        List<LockRules.Rule> rules = LockRules.parse(JsonParser.parseString(LockCheck.RULES));
        check(rules.size() == 4, "Every rule of the server is read");
        for (String title : new String[]{"Co-op Bazaar Orders", "Bazaar \u279c Oddities", "Order options",
                "Gold \u279c Enchanted Gold Block", "Confirm Instant Buy", "Confirm Buy Order", "Confirm Sell Offer",
                "How many do you want?", "How much do you want to pay?", "At what price are you selling?",
                "Co-op Auction House", "Confirm BIN Auction", "BIN Auction View"}) {
            check(need(rules, title, true, 5, "Plasma") == LockRules.Need.ITEM, "Craft inputs stay locked in " + title);
        }
        for (String title : new String[]{"Hephaestus Anvil", "\"Hephaestus Anvil\" Recipes", "Craft Item",
                "Large Chest", "Crafting", "The Forge", "Kat", "Confirm"}) {
            check(need(rules, title, true, 5, "Plasma") == null, "Craft inputs are free in " + title);
        }
        for (String button : new String[]{"Create Sell Offer", "Sell Instantly"}) {
            check(need(rules, "Forge \u279c Plasma", false, 16, button) == LockRules.Need.PRODUCT, button + " asks what the page sells");
            check(need(rules, "Craft Item", false, 16, button) == null, button + " is only locked on a product page");
        }
        check(need(rules, "Forge \u279c Plasma", false, 15, "Create Buy Order") == null, "Buying it stays open");
        check(need(rules, "Bazaar \u279c Oddities", false, 47, "Sell Inventory Now") == LockRules.Need.HOLDING, "Selling all asks what is held");
        check(need(rules, "Your Bazaar Orders", false, 20, "BUY Plasma") == LockRules.Need.ORDER, "Order rows ask for our orders");
        List<LockRules.Rule> odd = LockRules.parse(JsonParser.parseString("[{\"title\":\"(\"},{\"need\":\"later\"},"
                + "{\"in\":\"hotbar\"},7,{\"title\":\"^Storage$\",\"slots\":[4,8],\"items\":[\"\\u00a7aPlasma\"]}]"));
        check(odd.size() == 1 && need(odd, "Storage", false, 8, "x") == LockRules.Need.ALWAYS
                && need(odd, "Storage", false, 9, "x") == null, "Unknown rules are left out, single slots can be locked");
        check(LockRules.parse(null).isEmpty(), "No rules, nothing locked");
        System.out.println("GuardCheck passed");
    }
}
