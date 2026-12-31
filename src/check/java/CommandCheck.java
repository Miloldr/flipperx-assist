import com.flipperx.assist.commands.AssistCommand;
import com.mojang.brigadier.CommandDispatcher;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

import java.util.Arrays;
import java.util.List;

public class CommandCheck {
    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        CommandDispatcher<FabricClientCommandSource> d = new CommandDispatcher<>();
        AssistCommand.register(d);
        var root = d.getRoot();
        List<String> now = Arrays.asList(d.getAllUsage(root.getChild(AssistCommand.NAME), null, false));
        List<String> old = Arrays.asList(d.getAllUsage(root.getChild(AssistCommand.OLD), null, false));
        check(now.size() > 30 && now.equals(old), "Both names have every subcommand");
        for (String name : List.of(AssistCommand.NAME, AssistCommand.OLD)) {
            for (String rest : List.of("", " passive", " ah on", " goal +100m", " help", " angle npc", " setup signs prefill")) {
                var parsed = d.parse(name + rest, null);
                check(parsed.getExceptions().isEmpty() && !parsed.getReader().canRead()
                        && parsed.getContext().getCommand() != null, "/" + name + rest + " runs");
            }
            check(d.parse(name + " ah on", null).getContext().getNodes().getLast().getNode().getName().equals("args"),
                    "/" + name + " ah on goes to the server");
        }
        System.out.println("CommandCheck passed, " + now.size() + " forms each");
    }
}
