package me.ichiban.servertour;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import me.ichiban.servertour.command.TourCommand;
import me.ichiban.servertour.config.Messages;
import me.ichiban.servertour.config.Settings;
import me.ichiban.servertour.listen.TourListener;
import me.ichiban.servertour.reward.RewardRunner;
import me.ichiban.servertour.tour.TourFile;
import me.ichiban.servertour.tour.Tours;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public class ServerTour extends JavaPlugin { // cant be final, MockBukkit extends it in the tests

    private Settings settings;
    private Messages messages;
    private TourFile tourFile;
    private Tours tours;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        for (String file : new String[]{"tours.yml", "messages.yml"}) {
            if (!new File(getDataFolder(), file).exists()) saveResource(file, false);
        }
        loadSettings();
        tourFile = new TourFile(new File(getDataFolder(), "tours.yml"), getSLF4JLogger());
        tourFile.load();
        getSLF4JLogger().info("Tours loaded: {}", tourFile.getTours().size());
        checkFirstJoinTour();

        tours = new Tours(this, new RewardRunner(messages, getSLF4JLogger())::run);
        Bukkit.getPluginManager().registerEvents(new TourListener(this), this);
        getServer().getScheduler().runTaskTimer(this, tours::tick, 1L, 1L);

        TourCommand command = new TourCommand(this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> command.register(event.registrar()));

        for (Player player : Bukkit.getOnlinePlayers())
            tours.restoreLeftover(player); // after a /reload
    }

    @Override
    public void onDisable() {
        getServer().getScheduler().cancelTasks(this);
        if (tours != null) tours.stopAll(); // dont leave anyone stuck in spectator
    }

    public int reload() {
        tours.stopAll();
        loadSettings();
        tours.setRewards(new RewardRunner(messages, getSLF4JLogger())::run);
        tourFile.load();
        checkFirstJoinTour();
        return tourFile.getTours().size();
    }

    private void loadSettings() {
        reloadConfig();
        settings = Settings.load(getConfig(), getSLF4JLogger());
        messages = new Messages(new File(getDataFolder(), "messages.yml"), getTextResource("messages.yml"));
    }

    private void checkFirstJoinTour() {
        String id = settings.firstJoinTour();
        if (!id.isEmpty() && tourFile.get(id) == null) {
            getSLF4JLogger().warn("first-join.tour '{}' is not in tours.yml, new players get no tour", id);
        }
    }

    public Settings getSettings() { return settings; }

    public Messages getMessages() { return messages; }

    public TourFile getTourFile() { return tourFile; }

    public Tours getTours() { return tours; }
}
