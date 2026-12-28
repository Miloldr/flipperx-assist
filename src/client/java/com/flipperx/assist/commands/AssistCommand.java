package com.flipperx.assist.commands;

import com.flipperx.assist.AssistClient;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;

import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

import java.util.Locale;

public final class AssistCommand {
    public static final String NAME = "assist";
    public static final String OLD = "flipperx";
    private static final String[] FINISH_SUGGESTIONS = {"45min", "1h", "2h", "25m", "100m", "off"};
    private static final String[] PASSIVE_SUGGESTIONS = {"stop", "notify"};
    private static final String[] GOAL_SUGGESTIONS = {"+100m", "1b Hyperion", "clear"};

    private AssistCommand() {}

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(ClientCommands.literal(OLD)
                .then(ClientCommands.argument("args", StringArgumentType.greedyString()).executes(ctx -> {
                    AssistClient.get().moved(StringArgumentType.getString(ctx, "args"));
                    return 1;
                }))
                .executes(ctx -> {
                    AssistClient.get().moved("");
                    return 1;
                }));
        dispatcher.register(ClientCommands.literal(NAME)
                .then(ClientCommands.literal("hud").then(ClientCommands.literal("reset").executes(ctx -> {
                    AssistClient.get().resetHud();
                    return 1;
                })))
                .then(ClientCommands.literal("login")
                        .executes(ctx -> {
                            AssistClient.get().requestLink(false);
                            return 1;
                        })
                        .then(ClientCommands.literal("open").executes(ctx -> {
                            AssistClient.get().requestLink(true);
                            return 1;
                        })))
                .then(ClientCommands.literal("helpers").executes(ctx -> {
                    AssistClient.get().helpersMenu();
                    return 1;
                }))
                .then(ClientCommands.literal("logout").executes(ctx -> {
                    AssistClient.get().logout();
                    return 1;
                }))
                .then(ClientCommands.literal("start").executes(ctx -> {
                    AssistClient.get().start();
                    return 1;
                }))
                .then(ClientCommands.literal("stop").executes(ctx -> {
                    AssistClient.get().stop();
                    return 1;
                }))
                .then(ClientCommands.literal("goal")
                        .executes(ctx -> {
                            AssistClient.get().goal("");
                            return 1;
                        })
                        .then(ClientCommands.argument("text", StringArgumentType.greedyString())
                                .suggests((ctx, builder) -> {
                                    for (String s : GOAL_SUGGESTIONS) {
                                        if (s.toLowerCase(Locale.ROOT).startsWith(builder.getRemainingLowerCase())) {
                                            builder.suggest(s);
                                        }
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    AssistClient.get().goal(StringArgumentType.getString(ctx, "text"));
                                    return 1;
                                })))
                .then(ClientCommands.literal("finish")
                        .executes(ctx -> {
                            AssistClient.get().finish("", false);
                            return 1;
                        })
                        .then(ClientCommands.argument("text", StringArgumentType.greedyString())
                                .suggests((ctx, builder) -> {
                                    for (String s : FINISH_SUGGESTIONS) {
                                        if (s.startsWith(builder.getRemainingLowerCase())) builder.suggest(s);
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    AssistClient.get().finish(StringArgumentType.getString(ctx, "text"), false);
                                    return 1;
                                })))
                .then(ClientCommands.literal("feedback")
                        .executes(ctx -> {
                            AssistClient.get().feedback("");
                            return 1;
                        })
                        .then(ClientCommands.argument("text", StringArgumentType.greedyString()).executes(ctx -> {
                            AssistClient.get().feedback(StringArgumentType.getString(ctx, "text"));
                            return 1;
                        })))
                .then(ClientCommands.literal("break").executes(ctx -> {
                    AssistClient.get().takeBreak();
                    return 1;
                }))
                .then(ClientCommands.literal("warmup").executes(ctx -> {
                    AssistClient.get().warmUp();
                    return 1;
                }))
                .then(ClientCommands.literal("passive")
                        .executes(ctx -> {
                            AssistClient.get().passive("");
                            return 1;
                        })
                        .then(ClientCommands.argument("choice", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    for (String s : PASSIVE_SUGGESTIONS) {
                                        if (s.startsWith(builder.getRemainingLowerCase())) builder.suggest(s);
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    AssistClient.get().passive(StringArgumentType.getString(ctx, "choice")
                                            .toLowerCase(Locale.ROOT));
                                    return 1;
                                })))
                .then(ClientCommands.literal("setup")
                        .then(ClientCommands.literal("signs")
                                .then(ClientCommands.argument("mode", StringArgumentType.word())
                                        .executes(ctx -> {
                                            String mode = StringArgumentType.getString(ctx, "mode").toLowerCase(Locale.ROOT);
                                            if (mode.equals("off") || mode.equals("prefill") || mode.equals("supersign")) {
                                                AssistClient.get().setup("signs", mode);
                                            }
                                            return 1;
                                        })))
                        .then(ClientCommands.literal("tab")
                                .then(ClientCommands.literal("on").executes(ctx -> {
                                    AssistClient.get().setup("tab", "on");
                                    return 1;
                                }))
                                .then(ClientCommands.literal("off").executes(ctx -> {
                                    AssistClient.get().setup("tab", "off");
                                    return 1;
                                })))
                        .then(ClientCommands.literal("route")
                                .then(ClientCommands.literal("npc").executes(ctx -> {
                                    AssistClient.get().setup("route", "npc");
                                    return 1;
                                }))
                                .then(ClientCommands.literal("commands").executes(ctx -> {
                                    AssistClient.get().setup("route", "commands");
                                    return 1;
                                }))))
                .then(ClientCommands.literal("forge")
                        .executes(ctx -> {
                            AssistClient.get().passive("forge");
                            return 1;
                        })
                        .then(ClientCommands.literal("on").executes(ctx -> {
                            AssistClient.get().passive("forge_on");
                            return 1;
                        }))
                        .then(ClientCommands.literal("off").executes(ctx -> {
                            AssistClient.get().passive("forge_off");
                            return 1;
                        })))
                .then(ClientCommands.literal("notify")
                        .then(ClientCommands.literal("off").executes(ctx -> {
                            AssistClient.get().comebackReminders(false, false);
                            return 1;
                        }))
                        .then(ClientCommands.literal("on").executes(ctx -> {
                            AssistClient.get().comebackReminders(true, false);
                            return 1;
                        })))
                .then(ClientCommands.literal("update").executes(ctx -> {
                    AssistClient.get().update();
                    return 1;
                }))
                .then(ClientCommands.literal("summary").executes(ctx -> {
                    AssistClient.get().showSummary();
                    return 1;
                }))
                .then(ClientCommands.literal("angle")
                        .executes(ctx -> {
                            AssistClient.get().angle(null);
                            return 1;
                        })
                        .then(ClientCommands.literal("player").executes(ctx -> {
                            AssistClient.get().angle("player");
                            return 1;
                        }))
                        .then(ClientCommands.literal("npc").executes(ctx -> {
                            AssistClient.get().angle("npc");
                            return 1;
                        })))
                .then(ClientCommands.literal("settings").executes(ctx -> {
                    AssistClient.get().settings();
                    return 1;
                }))
                .then(ClientCommands.literal("discord").executes(ctx -> {
                    AssistClient.get().discord();
                    return 1;
                }))
                .then(ClientCommands.literal("help").executes(ctx -> {
                    AssistClient.get().help();
                    return 1;
                }))
                .then(ClientCommands.literal("premium").executes(ctx -> {
                    AssistClient.get().premium(null);
                    return 1;
                }))
                .then(ClientCommands.literal("reminders")
                        .then(ClientCommands.literal("later").executes(ctx -> {
                            AssistClient.get().dismissLogin();
                            return 1;
                        }))
                        .then(ClientCommands.literal("off").executes(ctx -> {
                            AssistClient.get().loginReminders(false);
                            return 1;
                        }))
                        .then(ClientCommands.literal("on").executes(ctx -> {
                            AssistClient.get().loginReminders(true);
                            return 1;
                        })))
                .then(ClientCommands.argument("args", StringArgumentType.greedyString())
                        .suggests((ctx, builder) -> {
                            String typed = builder.getRemainingLowerCase();
                            for (String s : AssistClient.get().serverCommands()) {
                                if (s.toLowerCase(Locale.ROOT).startsWith(typed)) builder.suggest(s);
                            }
                            return builder.buildFuture();
                        })
                        .executes(ctx -> {
                            AssistClient.get().command(StringArgumentType.getString(ctx, "args"));
                            return 1;
                        }))
                .executes(ctx -> {
                    AssistClient.get().printHelp();
                    return 1;
                }));
    }
}
