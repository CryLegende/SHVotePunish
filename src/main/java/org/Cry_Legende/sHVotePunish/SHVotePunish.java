package org.Cry_Legende.sHVotePunish;

import org.Cry_Legende.sHVotePunish.commands.AdminCommand;
import org.Cry_Legende.sHVotePunish.commands.VotePunishCommand;
import org.Cry_Legende.sHVotePunish.data.Storage;
import org.Cry_Legende.sHVotePunish.listeners.InventoryListener;
import org.Cry_Legende.sHVotePunish.listeners.PlayerListener;
import org.Cry_Legende.sHVotePunish.managers.ConfigManager;
import org.Cry_Legende.sHVotePunish.managers.VoteManager;
import net.milkbowl.vault.permission.Permission;
import org.Cry_Legende.socle.FichierConfig;
import org.Cry_Legende.socle.Socle;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;

/**
 * Classe principale du plugin SHVotePunish.
 * Gère l'initialisation et la désactivation des modules, le hook avec Vault et le logger de vote.
 */
public final class SHVotePunish extends JavaPlugin {

    private static SHVotePunish instance;
    /** config.yml lu par FichierConfig (rendu par getConfig()). */
    private volatile YamlConfiguration settings;
    private ConfigManager configManager;
    private VoteManager voteManager;
    private org.Cry_Legende.sHVotePunish.managers.Protections protections;
    private Storage storage;
    private PlayerListener playerListener;

    private static Permission perms = null;

    @Override
    public void onEnable() {
        Socle.demarrer(this);
        instance = this;

        // 1. Initialiser les gestionnaires
        this.configManager = new ConfigManager(this);
        configManager.loadConfig();
        this.storage = new Storage(this);
        this.voteManager = new VoteManager(this);
        this.protections = new org.Cry_Legende.sHVotePunish.managers.Protections(this);
        this.playerListener = new PlayerListener(this);

        // 2. Essayer de s'accrocher à l'API de permissions de Vault
        if (!setupPermissions()) {
            getLogger().severe("Vault non trouvé ! Le plugin ne peut pas démarrer sans Vault pour gérer les permissions.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // 3. Enregistrer les commandes et les listeners
        try {
            AdminCommand admin = new AdminCommand(this);
            getCommand("votepunish").setExecutor(new VotePunishCommand(this, admin));
            getCommand("shvotepunish").setExecutor(admin);
            getCommand("shvotepunish").setTabCompleter(admin);
        } catch (NullPointerException e) {
            getLogger().log(Level.SEVERE, "La commande 'votepunish' n'a pas pu être chargée. Vérifiez votre fichier plugin.yml.", e);
        }
        getServer().getPluginManager().registerEvents(new InventoryListener(this), this);
        getServer().getPluginManager().registerEvents(this.playerListener, this);
    }

    @Override
    public void onDisable() {
        if (this.voteManager != null) {
            this.voteManager.cancelAllVotes();
        }
        if (this.storage != null) {
            this.storage.flush();
        }
    }

    @Override
    public FileConfiguration getConfig() {
        return settings != null ? settings : super.getConfig();
    }

    /** Relit config.yml : les options nouvelles du jar y sont ajoutées, les valeurs du serveur ne changent pas. */
    public FileConfiguration loadSettings() {
        return useSettings(loadYaml("config.yml"));
    }

    /** Le config.yml rendu par getConfig() à partir de maintenant. */
    public FileConfiguration useSettings(YamlConfiguration loaded) {
        settings = loaded;
        return loaded;
    }

    /**
     * Lit un fichier YAML du dossier du plugin et y ajoute les options nouvelles du jar. Un fichier illisible donne une
     * configuration vide dont les valeurs viennent du jar ; /shvotepunish reload vérifie les fichiers avant d'en arriver là.
     */
    public YamlConfiguration loadYaml(String name, String... contents) {
        try {
            return FichierConfig.charger(this, name, contents);
        } catch (IOException | InvalidConfigurationException e) {
            getLogger().severe(name + " illisible, valeurs du jar utilisées : " + e.getMessage());
            YamlConfiguration empty = new YamlConfiguration();
            InputStream jar = getResource(name);
            if (jar != null) {
                empty.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(jar, StandardCharsets.UTF_8)));
            }
            return empty;
        }
    }

    /**
     * /shvotepunish reload : relit config.yml et messages.yml. Un fichier illisible ne change rien. Les votes en cours,
     * les listes et la base ne sont pas touchés.
     *
     * @return null si tout est rechargé, sinon {fichier, erreur}
     */
    public String[] reloadAll() {
        String[] error = configManager.reload();
        if (error == null) {
            playerListener.refreshLimit();
        }
        return error;
    }

    private boolean setupPermissions() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) {
            return false;
        }
        RegisteredServiceProvider<Permission> rsp = getServer().getServicesManager().getRegistration(Permission.class);
        if (rsp == null) {
            return false;
        }
        perms = rsp.getProvider();
        return perms != null;
    }

    /**
     * Vérifie si un joueur a une permission en utilisant Vault.
     *
     * @param player         Le joueur à vérifier.
     * @param permissionNode La permission à vérifier.
     * @return true si le joueur a la permission.
     */
    public boolean hasPermission(Player player, String permissionNode) {
        if (perms == null) {
            getLogger().warning("Le hook avec Vault a été perdu. Vérification des permissions via Bukkit en fallback.");
            return player.hasPermission(permissionNode);
        }
        return perms.has(player, permissionNode);
    }

    // --- Getters ---

    public static SHVotePunish getInstance() {
        return instance;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public VoteManager getVoteManager() {
        return voteManager;
    }

    public org.Cry_Legende.sHVotePunish.managers.Protections getProtections() {
        return protections;
    }

    public Storage getStorage() {
        return storage;
    }

    public PlayerListener getPlayerListener() {
        return playerListener;
    }
}
