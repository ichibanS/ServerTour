package me.ichiban.servertour.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.ichiban.servertour.ServerTour;
import me.ichiban.servertour.config.Messages;
import me.ichiban.servertour.tour.Tour;
import me.ichiban.servertour.tour.TourFile;
import me.ichiban.servertour.tour.Tours;
import me.ichiban.servertour.util.Durations;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

public final class TourCommand {

    private static final String ADMIN = "servertour.admin";
    private static final String USE = "servertour.use";

    private final ServerTour plugin;

    public TourCommand(ServerTour plugin) {
        this.plugin = plugin;
    }

    private Messages m() {
        return plugin.getMessages();
    }

    public void register(Commands commands) {
        var admin = Commands.literal("admin").requires(src -> src.getSender().hasPermission(ADMIN))
                .executes(ctx -> help(ctx.getSource().getSender()))
                .then(Commands.literal("create")
                        .then(Commands.argument("tour", StringArgumentType.word())
                                .executes(ctx -> create(ctx.getSource().getSender(), tourArg(ctx)))))
                .then(onTour("delete", ctx -> delete(ctx.getSource().getSender(), tourArg(ctx))))
                .then(onTour("info", ctx -> info(ctx.getSource().getSender(), tourArg(ctx))))
                .then(onTour("addpoint", ctx -> addPoint(ctx.getSource(), tourArg(ctx))))
                .then(Commands.literal("setpoint")
                        .then(tour().then(point().executes(ctx -> setPoint(ctx.getSource(), tourArg(ctx), n(ctx))))))
                .then(Commands.literal("removepoint")
                        .then(tour().then(point()
                                .executes(ctx -> removePoint(ctx.getSource().getSender(), tourArg(ctx), n(ctx))))))
                .then(Commands.literal("edit").then(tour().then(editPoint())))
                .then(Commands.literal("preview")
                        .then(tour().executes(ctx -> preview(ctx.getSource(), tourArg(ctx), 1))
                                .then(point().executes(ctx -> preview(ctx.getSource(), tourArg(ctx), n(ctx))))))
                .then(Commands.literal("start")
                        .then(tour().then(online().executes(ctx -> startFor(ctx.getSource().getSender(), tourArg(ctx),
                                StringArgumentType.getString(ctx, "player"))))))
                .then(Commands.literal("reset").then(online().executes(
                        ctx -> reset(ctx.getSource().getSender(), StringArgumentType.getString(ctx, "player")))))
                .then(Commands.literal("reload").executes(ctx -> reload(ctx.getSource().getSender())));

        commands.register(
                Commands.literal("tour")
                        .requires(src -> src.getSender().hasPermission(USE) || src.getSender().hasPermission(ADMIN))
                        .executes(ctx -> watch(ctx.getSource()))
                        .then(Commands.literal("help").executes(ctx -> help(ctx.getSource().getSender())))
                        .then(Commands.literal("skip").executes(ctx -> skip(ctx.getSource())))
                        .then(onTour("play", ctx -> play(ctx.getSource(), tourArg(ctx)))).then(admin).build(),
                "Guided tours of the server", List.of("servertour"));
    }

    private LiteralArgumentBuilder<CommandSourceStack> onTour(String name, Command<CommandSourceStack> run) {
        return Commands.literal(name).then(tour().executes(run));
    }

    private RequiredArgumentBuilder<CommandSourceStack, String> tour() {
        return Commands.argument("tour", StringArgumentType.word()).suggests((ctx, b) -> {
            plugin.getTourFile().getTours().keySet().forEach(b::suggest);
            return b.buildFuture();
        });
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> online() {
        return Commands.argument("player", StringArgumentType.word()).suggests((ctx, b) -> {
            Bukkit.getOnlinePlayers().forEach(p -> b.suggest(p.getName()));
            return b.buildFuture();
        });
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> point() {
        return Commands.argument("n", IntegerArgumentType.integer(1));
    }

    private RequiredArgumentBuilder<CommandSourceStack, Integer> editPoint() {
        var point = point();
        for (String field : List.of("title", "subtitle", "travel", "stay")) {
            point.then(Commands.literal(field).then(
                    Commands.argument("value", StringArgumentType.greedyString()).executes(ctx -> edit(ctx, field))));
        }
        return point;
    }

    private static int n(CommandContext<CommandSourceStack> ctx) {
        return IntegerArgumentType.getInteger(ctx, "n");
    }

    private static String tourArg(CommandContext<CommandSourceStack> ctx) {
        return StringArgumentType.getString(ctx, "tour").toLowerCase(Locale.ROOT);
    }

    private int watch(CommandSourceStack source) {
        if (!(source.getExecutor() instanceof Player player)) return help(source.getSender());
        List<Tour> available = plugin.getTourFile().getTours().values().stream().filter(t -> !t.points().isEmpty())
                .filter(t -> t.allowReplay() || !plugin.getTours().hasSeen(player, t.id())
                        || player.hasPermission(ADMIN))
                .toList();
        if (available.isEmpty()) {
            m().send(player, "errors.no-tour");
            return 0;
        }
        if (available.size() == 1) return play(source, available.getFirst().id());
        m().send(player, "command.choose");
        for (Tour t : available) {
            m().send(player, "command.choose-entry", tourTag(t), Placeholder.unparsed("id", t.id()),
                    Placeholder.unparsed("count", String.valueOf(t.points().size())));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int play(CommandSourceStack source, String id) {
        Player player = playerOrComplain(source);
        if (player == null) return 0;
        Tour tour = tourOrComplain(player, id);
        if (tour == null) return 0;
        if (!tour.allowReplay() && plugin.getTours().hasSeen(player, tour.id()) && !player.hasPermission(ADMIN)) {
            m().send(player, "errors.no-replay", tourTag(tour));
            return 0;
        }
        return report(player, player.getName(), tour, plugin.getTours().start(player, tour, 0, false));
    }

    private int skip(CommandSourceStack source) {
        Player player = playerOrComplain(source);
        if (player == null) return 0;
        if (!plugin.getTours().watching(player)) {
            m().send(player, "errors.not-in-tour");
            return 0;
        }
        if (!plugin.getTours().skip(player)) {
            m().send(player, "errors.no-skip");
            return 0;
        }
        return Command.SINGLE_SUCCESS;
    }

    private int help(CommandSender sender) {
        m().send(sender, "command.help", Placeholder.unparsed("version", plugin.getPluginMeta().getVersion()));
        if (sender.hasPermission(ADMIN)) m().send(sender, "command.admin-help");
        return Command.SINGLE_SUCCESS;
    }

    private int create(CommandSender sender, String id) {
        if (!TourFile.ID.matcher(id).matches()) {
            m().send(sender, "errors.bad-id");
            return 0;
        }
        return saving(sender, () -> {
            if (!plugin.getTourFile().create(id)) {
                m().send(sender, "errors.exists", Placeholder.unparsed("id", id));
                return 0;
            }
            m().send(sender, "command.created", Placeholder.unparsed("id", id));
            return Command.SINGLE_SUCCESS;
        });
    }

    private int delete(CommandSender sender, String id) {
        if (tourOrComplain(sender, id) == null) return 0;
        return saving(sender, () -> {
            plugin.getTourFile().delete(id);
            m().send(sender, "command.deleted", Placeholder.unparsed("id", id));
            return Command.SINGLE_SUCCESS;
        });
    }

    private int addPoint(CommandSourceStack source, String id) {
        Player player = playerOrComplain(source);
        if (player == null) return 0;
        Tour tour = tourOrComplain(player, id);
        if (tour == null) return 0;
        return saving(player, () -> {
            int number = plugin.getTourFile().addPoint(id, player.getEyeLocation());
            m().send(player, "command.point-added", tourTag(tour),
                    Placeholder.unparsed("number", String.valueOf(number)));
            return Command.SINGLE_SUCCESS;
        });
    }

    private int setPoint(CommandSourceStack source, String id, int number) {
        Player player = playerOrComplain(source);
        if (player == null) return 0;
        Tour tour = tourOrComplain(player, id);
        if (tour == null) return 0;
        return saving(player, () -> {
            if (!plugin.getTourFile().setPoint(id, number, player.getEyeLocation()))
                return badPoint(player, tour, number);
            m().send(player, "command.point-set", tourTag(tour),
                    Placeholder.unparsed("number", String.valueOf(number)));
            return Command.SINGLE_SUCCESS;
        });
    }

    private int removePoint(CommandSender sender, String id, int number) {
        Tour tour = tourOrComplain(sender, id);
        if (tour == null) return 0;
        return saving(sender, () -> {
            if (!plugin.getTourFile().removePoint(id, number)) return badPoint(sender, tour, number);
            m().send(sender, "command.point-removed", tourTag(tour),
                    Placeholder.unparsed("number", String.valueOf(number)));
            return Command.SINGLE_SUCCESS;
        });
    }

    private int edit(CommandContext<CommandSourceStack> ctx, String field) {
        CommandSender sender = ctx.getSource().getSender();
        String id = tourArg(ctx);
        int number = n(ctx);
        String value = StringArgumentType.getString(ctx, "value");
        Tour tour = tourOrComplain(sender, id);
        if (tour == null) return 0;
        if (number > tour.points().size()) return badPoint(sender, tour, number);
        return saving(sender, () -> {
            if (!plugin.getTourFile().edit(id, number, field, value)) {
                m().send(sender, "errors.bad-value", Placeholder.unparsed("field", field));
                return 0;
            }
            m().send(sender, "command.point-edited", tourTag(tour),
                    Placeholder.unparsed("number", String.valueOf(number)), Placeholder.unparsed("field", field));
            return Command.SINGLE_SUCCESS;
        });
    }

    private int info(CommandSender sender, String id) {
        Tour tour = tourOrComplain(sender, id);
        if (tour == null) return 0;
        String end = switch (tour.endAt()) {
            case START -> "start";
            case LAST -> "last point";
            case SPOT -> tour.endSpot().format();
        };
        m().send(sender, "command.info-header", tourTag(tour), Placeholder.unparsed("id", tour.id()),
                Placeholder.unparsed("count", String.valueOf(tour.points().size())),
                Placeholder.unparsed("skip", tour.allowSkip() ? "yes" : "no"), Placeholder.unparsed("end", end));
        for (int i = 0; i < tour.points().size(); i++) {
            Tour.Point p = tour.points().get(i);
            String title = PlainTextComponentSerializer.plainText().serialize(m().parse(p.title()));
            m().send(sender, "command.info-entry", Placeholder.unparsed("number", String.valueOf(i + 1)),
                    Placeholder.unparsed("title", title.isBlank() ? "-" : title),
                    Placeholder.unparsed("at", p.at().format()),
                    Placeholder.unparsed("travel", i == 0 ? "-" : Durations.format(p.travel())),
                    Placeholder.unparsed("stay", Durations.format(p.stay())));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int preview(CommandSourceStack source, String id, int from) {
        Player player = playerOrComplain(source);
        if (player == null) return 0;
        Tour tour = tourOrComplain(player, id);
        if (tour == null) return 0;
        if (from > Math.max(1, tour.points().size())) return badPoint(player, tour, from);
        return report(player, player.getName(), tour, plugin.getTours().start(player, tour, from - 1, true));
    }

    private int startFor(CommandSender sender, String id, String name) {
        Tour tour = tourOrComplain(sender, id);
        if (tour == null) return 0;
        Player target = Bukkit.getPlayerExact(name);
        if (target == null) {
            m().send(sender, "errors.unknown-player", Placeholder.unparsed("player", name));
            return 0;
        }
        int result = report(sender, target.getName(), tour, plugin.getTours().start(target, tour, 0, false));
        if (result > 0 && sender != target) {
            m().send(sender, "command.started-for", tourTag(tour), Placeholder.unparsed("player", target.getName()));
        }
        return result;
    }

    private int reset(CommandSender sender, String name) {
        Player target = Bukkit.getPlayerExact(name);
        if (target == null) {
            m().send(sender, "errors.unknown-player", Placeholder.unparsed("player", name));
            return 0;
        }
        plugin.getTours().reset(target);
        m().send(sender, "command.reset", Placeholder.unparsed("player", target.getName()));
        return Command.SINGLE_SUCCESS;
    }

    private int reload(CommandSender sender) {
        int count = plugin.reload();
        m().send(sender, "command.reloaded", Placeholder.unparsed("count", String.valueOf(count)));
        return Command.SINGLE_SUCCESS;
    }

    private interface Save {
        int run() throws IOException;
    }

    private int saving(CommandSender sender, Save save) {
        try {
            return save.run();
        } catch (IOException e) {
            m().send(sender, "errors.save-failed", Placeholder.unparsed("error", String.valueOf(e.getMessage())));
            plugin.getSLF4JLogger().error("Could not save tours.yml", e);
            return 0;
        }
    }

    private int report(CommandSender to, String playerName, Tour tour, Tours.StartResult result) {
        TagResolver tags = TagResolver.resolver(tourTag(tour), Placeholder.unparsed("player", playerName));
        switch (result) {
            case STARTED -> {
                return Command.SINGLE_SUCCESS;
            }
            case ALREADY_WATCHING -> m().send(to, "errors.already", tags);
            case NO_POINTS -> m().send(to, "errors.no-points", tags);
            case WORLD_MISSING -> m().send(to, "errors.world-missing", tags);
        }
        return 0;
    }

    private int badPoint(CommandSender sender, Tour tour, int number) {
        m().send(sender, "errors.bad-point", tourTag(tour), Placeholder.unparsed("number", String.valueOf(number)));
        return 0;
    }

    private Player playerOrComplain(CommandSourceStack source) {
        if (source.getExecutor() instanceof Player player) return player;
        m().send(source.getSender(), "errors.players-only");
        return null;
    }

    private Tour tourOrComplain(CommandSender sender, String id) {
        Tour tour = plugin.getTourFile().get(id);
        if (tour == null) m().send(sender, "errors.unknown-tour", Placeholder.unparsed("id", id));
        return tour;
    }

    private TagResolver tourTag(Tour tour) {
        return Placeholder.component("tour", m().parse(tour.name()));
    }
}
