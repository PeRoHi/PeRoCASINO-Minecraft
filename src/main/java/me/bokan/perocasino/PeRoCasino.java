package me.bokan.perocasino;

import me.bokan.perocasino.commands.BalanceCommand;
import me.bokan.perocasino.commands.CasinoCommand;
import me.bokan.perocasino.commands.DepositCommand;
import me.bokan.perocasino.commands.PerocasinoCommand;
import me.bokan.perocasino.data.PlayerDataStore;
import me.bokan.perocasino.economy.EconomyManager;
import me.bokan.perocasino.games.slot.SlotMachineService;
import me.bokan.perocasino.listeners.CasinoMenuListener;
import me.bokan.perocasino.listeners.GameMenuListener;
import me.bokan.perocasino.listeners.LoanMenuListener;
import me.bokan.perocasino.listeners.QuarryRespawnListener;
import me.bokan.perocasino.listeners.RouletteBetMenuListener;
import me.bokan.perocasino.listeners.RouletteInteractListener;
import me.bokan.perocasino.listeners.SlotInteractListener;
import me.bokan.perocasino.listeners.SlotMenuListener;
import me.bokan.perocasino.listeners.SlotSessionCleanupListener;
import me.bokan.perocasino.listeners.WalletListener;
import me.bokan.perocasino.roulette.RouletteHubService;
import me.bokan.perocasino.tasks.HudTask;
import me.bokan.perocasino.tasks.LoanTask;
import org.bukkit.plugin.java.JavaPlugin;

public class PeRoCasino extends JavaPlugin {

    private EconomyManager economyManager;
    private RouletteHubService rouletteHubService;
    private SlotMachineService slotMachineService;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        economyManager = new EconomyManager();
        PlayerDataStore store = new PlayerDataStore(getDataFolder().toPath().resolve("players"), getLogger());
        economyManager.attachStore(store);
        economyManager.loadAll();
        if (economyManager.isListingFailed()) {
            getLogger().severe("players ディレクトリを列挙できませんでした。起動時の一括読込はスキップします（空店扱いしません）。個別アクセスはディスクを見ます。");
        }
        if (!economyManager.loadFailedIds().isEmpty()) {
            getLogger().severe("壊れたプレイヤー経済ファイルがあります。該当UUIDは残高操作を拒否し、ファイルを上書きしません。");
        }

        getCommand("balance").setExecutor(new BalanceCommand(economyManager));
        getCommand("deposit").setExecutor(new DepositCommand(economyManager));
        getCommand("casino").setExecutor(new CasinoCommand());

        slotMachineService = new SlotMachineService(this, economyManager);

        // LOAN / ルーレットベット → カジノメインへ渡す
        LoanMenuListener loanListener = new LoanMenuListener(economyManager, this);
        getServer().getPluginManager().registerEvents(loanListener, this);

        // 財布システム（スロット8: 引き出し口 / スロット35: 専用バンドル）
        getServer().getPluginManager().registerEvents(new WalletListener(economyManager, this), this);

        // ルーレットのリスナーを登録（メインメニュー ROULETTE ボタンからも開く）
        RouletteBetMenuListener betListener = new RouletteBetMenuListener(this, economyManager);
        getServer().getPluginManager().registerEvents(betListener, this);
        getServer().getPluginManager().registerEvents(new RouletteInteractListener(this, betListener), this);
        getServer().getPluginManager().registerEvents(
                new CasinoMenuListener(loanListener, betListener, this, slotMachineService), this);

        rouletteHubService = new RouletteHubService(this, economyManager, betListener);
        rouletteHubService.runTaskTimer(this, 0L, 1L);

        org.bukkit.command.PluginCommand pc = getCommand("perocasino");
        if (pc != null) {
            PerocasinoCommand adminCmd = new PerocasinoCommand(this, () -> {
                if (rouletteHubService != null) rouletteHubService.reloadFromConfig();
                if (slotMachineService != null) slotMachineService.reloadFromConfig();
            });
            pc.setExecutor(adminCmd);
            pc.setTabCompleter(adminCmd);
        }

        getServer().getPluginManager().registerEvents(new QuarryRespawnListener(this), this);
        getServer().getPluginManager().registerEvents(new SlotInteractListener(slotMachineService), this);
        getServer().getPluginManager().registerEvents(new SlotMenuListener(slotMachineService), this);
        getServer().getPluginManager().registerEvents(new SlotSessionCleanupListener(slotMachineService), this);
        getServer().getPluginManager().registerEvents(new GameMenuListener(), this);

        // HUD 表示（1秒ごと）
        new HudTask(economyManager).runTaskTimer(this, 0L, 20L);

        // 利息タスク（1秒ごとにオンラインプレイヤーの借金をチェック）
        new LoanTask(economyManager).runTaskTimer(this, 20L, 20L);

        getLogger().info("PeRoCasino が有効化されました！");
    }

    @Override
    public void onDisable() {
        if (slotMachineService != null) {
            slotMachineService.shutdown();
        }
        if (rouletteHubService != null) {
            rouletteHubService.shutdown();
        }
        if (economyManager != null) {
            economyManager.saveAll();
        }
        getLogger().info("PeRoCasino が無効化されました。");
    }

    public EconomyManager getEconomyManager() {
        return economyManager;
    }
}