import com.flipperx.assist.AssistState.Hand;
import com.flipperx.assist.AssistState.Step;
import com.flipperx.assist.game.Commands;
import com.flipperx.assist.net.Hosts;
import com.flipperx.assist.ui.Blocks;
import com.flipperx.assist.ui.Style;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class LookCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static boolean opens(String url) {
        return Hosts.opens(Hosts.parse(url));
    }

    public static void main(String[] args) {
        check(opens("https://bazaarassist.com/s/abc") && opens("https://flipperx.digital/dashboard")
                && opens("https://discord.gg/x"), "Our own pages open");
        check(!opens("http://bazaarassist.com/") && !opens("https://bazaarassist.com.evil.net/")
                && !opens("https://bazaarassist.com@evil.net/") && !opens("https://bazaarassist.com:8443/")
                && !opens("https://evil.net/mod.jar") && !opens("file:///etc/passwd") && !opens("not a url") && !opens(null),
                "Nothing else opens");
        check(Hosts.login(Hosts.parse("https://bazaarassist.com/assist/link?code=1"))
                && !Hosts.login(Hosts.parse("https://bazaarassist.com/other")), "Only the link page signs in");
        check(!Hosts.picture(Hosts.parse("https://evil.net/a.png"))
                && Hosts.picture(Hosts.parse("https://api.bazaarassist.com/assist/icons/A.png?v=1")), "Pictures come from the API");
        for (String c : new String[]{"bz Enchanted Raw Fish", "warp forge", "managebazaarorders", "viewauction 1", "ahs Hyperion",
                "trades", "gfs ENCHANTED_COAL 64", "somethingnew"})
            check(Commands.sends(c), "Sends /" + c);
        for (String c : new String[]{"pay Someone 1b", "trade Someone", "coopadd Someone", "msg Someone hi", "p join x", "", "bz\nop",
                "PAY Someone 1b", "minecraft:msg Someone hi", " pay Someone 1b", "minecraft:",
                "flipperx start", "assist start"}) check(!Commands.sends(c), "Does not send /" + c);
        check(Commands.clicks("/assist coop") && Commands.clicks("/flipperx coop") && Commands.clicks("/bz x") && !Commands.clicks("/pay x 1"), "Chat buttons follow the same rule");

        Style.apply(json("""
                {"colors":{"good":"#00AA00","bad":"red","nope":"#123456"},
                 "sizes":{"panel_width":9000,"panel_alpha":-5,"big":"x","nope":3},
                 "texts":{"page.back":"Return"},"panel":["goal","money"],
                 "tabs":[{"id":"one","label":"One","rows":["sign"]},{"id":"empty","label":"Empty","rows":[]}]}
                """));
        check(Style.color("good") == 0x00AA00 && Style.color("bad") == 0xFF8078, "Colours are hex or stay");
        check(Style.size("panel_width") == 220 && Style.size("panel_alpha") == 30 && Style.size("big") == 5, "Sizes stay in their limits");
        check("Return".equals(Style.text("page.back", "Back")) && "x".equals(Style.text("other", "x")), "Texts replace the jar's");
        check(Style.tabs().size() == 1 && Style.panel().getFirst().equals("goal"), "Order and tabs follow the server");
        Style.apply(json("{\"site\":\"bazaarassist.com\"}"));
        check(Hosts.home().equals("bazaarassist.com"), "The server says which address the site is on");
        Style.apply(json("{\"site\":\"evil.example\"}"));
        check(Hosts.home().equals("flipperx.digital"), "Only one of our own two");
        Style.apply(new JsonObject());
        check(Style.color("good") == 0x55FF55 && Style.tabs().size() == 5 && Style.panel().size() == 5, "An empty look is the jar's own");

        Hand hand = Step.from(json("""
                {"kind":"npc","hand":{"slots":{"1":"Treefrog Shard","12":"Coal"},"to":0,"text":"Switch to slot 1"}}""")).hand();
        check(hand.holds(1, "Treefrog Shard") && !hand.holds(1, "Coal") && !hand.holds(2, "Treefrog Shard") && hand.to() == 0
                && hand.slots().size() == 1, "Only that item in that hotbar slot counts as held");
        check(Step.from(json("{\"kind\":\"npc\",\"hand\":{\"slots\":7,\"to\":99}}")).hand() == Hand.NONE, "A broken hand is none");

        Blocks b = Blocks.from(JsonParser.parseString("""
                [{"type":"row","left":["Hi",{"coins":5000000,"sign":true,"color":"good"}],"scale":99},
                 {"type":"run","command":"x"},{"type":"chart","points":[[1]]},7,
                 {"type":"buttons","items":[{"label":"A","action":"close"},{"label":"B","action":"exec"}]}]
                """));
        check(b.entries().size() == 2, "Unknown and broken blocks are left out");
        check(((Blocks.Row) b.entries().get(0).block()).scale() == 6, "A row has a largest size");
        check(((Blocks.Buttons) b.entries().get(1).block()).items().size() == 1, "A button does only what the jar knows");
    }
}
