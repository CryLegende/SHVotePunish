package org.Cry_Legende.sHVotePunish.managers;

import org.Cry_Legende.socle.FichierConfig;
import org.Cry_Legende.socle.NomsJeu;
import org.Cry_Legende.sHVotePunish.SHVotePunish;
import org.Cry_Legende.sHVotePunish.utils.Texte;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Gère le chargement et l'accès aux valeurs de config.yml et de messages.yml.
 * Met en cache les valeurs pour un accès performant ; /shvotepunish reload les remplace.
 */
public class ConfigManager {

    private final SHVotePunish plugin;
    private volatile FileConfiguration config;
    // messages.yml, avec les textes du jar pour les clés qu'il n'a pas
    private volatile FileConfiguration messages;

    // --- Cached Values ---

    // Vote
    private volatile String commandOnSuccess;
    private volatile int voteDuration;
    private volatile String requiredVotesType;
    private volatile int requiredVotesValue;
    private volatile List<String> blacklistedPlayers;

    // Confirmation Menu
    private volatile String confirmationMenuTitle;
    private volatile Material confirmItemMaterial;
    private volatile String confirmItemName;
    private volatile List<String> confirmItemLore;
    private volatile Material cancelItemMaterial;
    private volatile String cancelItemName;
    private volatile List<String> cancelItemLore;

    // Vote Menu
    private volatile String voteMenuTitle;
    private volatile List<String> voteMenuPlayerHeadLore;
    private volatile Material voteItemMaterial;
    private volatile Material votedItemMaterial;

    // Discord
    private volatile boolean webhookEnabled;
    private volatile String webhookUrl;
    private volatile String webhookUsername;
    private volatile String webhookAvatarUrl;
    private volatile String webhookEmbedTitle;
    private volatile int webhookEmbedColor;
    private volatile String webhookEmbedDescription;
    private volatile String fieldTitlePlayer;
    private volatile String fieldTitleFirstJoin;
    private volatile String fieldTitleLastMessages;
    private volatile String webhookEmbedFooter;

    // Messages
    private volatile String prefix;
    private volatile String playerNotFound;
    private volatile String noPermission;
    private volatile String cannotPunishSelf;
    private volatile String playerHasBypass;
    private volatile String voteStartConfirmation;
    private volatile String voteBroadcast;
    private volatile String voteSuccess;
    private volatile String voteFail;
    private volatile String adminIgnoreAdd;
    private volatile String adminIgnoreRemove;
    private volatile String playerAlreadyPunished;
    private volatile String adminUnpunish;

    // Logs
    private volatile String logVoteStart;
    private volatile String logPlayerVote;
    private volatile String logVoteEnd;
    private volatile String logVoteVoters;
    private volatile String logVoteSuccess;
    private volatile String logVoteFailure;

    // Permissions
    private volatile String permUse;
    private volatile String permBypass;
    private volatile String permAdmin;
    private volatile String permEligibilityBypass;


    public ConfigManager(SHVotePunish plugin) {
        this.plugin = plugin;
    }

    public void loadConfig() {
        this.config = plugin.loadSettings();
        this.messages = plugin.loadYaml("messages.yml");
        loadValues();
    }

    /**
     * Relit config.yml et messages.yml. Les deux sont lus avant tout remplacement : si l'un est illisible, rien ne change.
     *
     * @return null si tout est rechargé, sinon {fichier, erreur}
     */
    public String[] reload() {
        String name = "config.yml";
        YamlConfiguration newConfig;
        YamlConfiguration newMessages;
        try {
            newConfig = FichierConfig.charger(plugin, name);
            name = "messages.yml";
            newMessages = FichierConfig.charger(plugin, name);
        } catch (IOException | InvalidConfigurationException e) {
            Throwable clear = e instanceof InvalidConfigurationException && e.getCause() != null ? e.getCause() : e;
            return new String[]{name, String.valueOf(clear.getMessage())};
        }
        this.config = plugin.useSettings(newConfig);
        this.messages = newMessages;
        loadValues();
        return null;
    }

    /**
     * Message de messages.yml, préfixe ajouté, couleurs appliquées ; chaque paire de {@code values} remplace {nom} par
     * sa valeur (après les couleurs : une valeur n'est jamais lue comme un code couleur).
     */
    public String get(String key, String... values) {
        String text = prefix + translateColors(Objects.requireNonNullElse(messages.getString(key), key));
        for (int i = 0; i + 1 < values.length; i += 2) {
            text = text.replace("{" + values[i] + "}", values[i + 1]);
        }
        return text;
    }

    /** Texte de messages.yml sans préfixe, couleurs appliquées. */
    public String text(String key) {
        return translateColors(Objects.requireNonNullElse(messages.getString(key), key));
    }

    private void loadValues() {
        // Vote
        commandOnSuccess = config.getString("vote.command_on_success", "mute {player} 24h [VoteBan] Sanctionné par la communauté.");
        voteDuration = config.getInt("vote.duration", 120);
        requiredVotesType = config.getString("vote.required_votes.type", "PERCENTAGE").toUpperCase();
        requiredVotesValue = config.getInt("vote.required_votes.value", 50);
        blacklistedPlayers = config.getStringList("blacklisted_players");

        // Confirmation Menu
        confirmationMenuTitle = translateColors(config.getString("confirmation_menu.title", "&cConfirmer la sanction pour {player}"));
        confirmItemMaterial = material("confirmation_menu.confirm_item.material", Material.GREEN_STAINED_GLASS_PANE);
        confirmItemName = translateColors(config.getString("confirmation_menu.confirm_item.name", "&a&lVALIDER"));
        confirmItemLore = translateColors(config.getStringList("confirmation_menu.confirm_item.lore"));
        cancelItemMaterial = material("confirmation_menu.cancel_item.material", Material.RED_STAINED_GLASS_PANE);
        cancelItemName = translateColors(config.getString("confirmation_menu.cancel_item.name", "&c&lANNULER"));
        cancelItemLore = translateColors(config.getStringList("confirmation_menu.cancel_item.lore"));

        // Vote Menu
        voteMenuTitle = translateColors(config.getString("vote_menu.title", "&lVote pour sanctionner {player}"));
        voteMenuPlayerHeadLore = translateColors(config.getStringList("vote_menu.player_head_lore"));
        voteItemMaterial = material("vote_menu.vote_item.material", Material.GREEN_STAINED_GLASS_PANE);
        votedItemMaterial = material("vote_menu.voted_item.material", Material.LIME_DYE);
        checkSlots("confirmation_menu", 27, "head_slot", "confirm_item.slot", "cancel_item.slot");
        checkSlots("vote_menu", 36, "head_slot", "vote_slot");

        // Discord
        webhookEnabled = config.getBoolean("discord_webhook.enabled");
        String url = config.getString("discord_webhook.url", "").strip();
        webhookUrl = adresseReglee(url) ? url : null;
        if (webhookEnabled && webhookUrl == null) {
            plugin.getLogger().warning("config.yml, discord_webhook.url n'est pas réglée : aucun message ne part sur Discord.");
        }
        webhookUsername = config.getString("discord_webhook.content.username", "Alerte VotePunish");
        webhookAvatarUrl = config.getString("discord_webhook.content.avatar_url", "");
        Map<?, ?> embed = premierEmbed();
        webhookEmbedTitle = texteEmbed(embed, "title", "Sanction par Vote Appliquée");
        webhookEmbedColor = embed.get("color") instanceof Number n ? n.intValue() : 15158332;
        webhookEmbedDescription = texteEmbed(embed, "description", "");
        fieldTitlePlayer = texteEmbed(embed, "field_title_player", "Joueur sanctionné");
        fieldTitleFirstJoin = texteEmbed(embed, "field_title_first_join", "Première connexion");
        fieldTitleLastMessages = texteEmbed(embed, "field_title_last_messages", "Derniers messages");
        webhookEmbedFooter = embed.get("footer") instanceof Map<?, ?> pied ? texteEmbed(pied, "text", "SHVotePunish") : "SHVotePunish";

        // Messages
        prefix = translateColors(messages.getString("prefix"));
        playerNotFound = prefix + translateColors(messages.getString("player_not_found"));
        noPermission = prefix + translateColors(messages.getString("no_permission"));
        cannotPunishSelf = prefix + translateColors(messages.getString("cannot_punish_self"));
        playerHasBypass = prefix + translateColors(messages.getString("player_has_bypass"));
        voteStartConfirmation = prefix + translateColors(messages.getString("vote_start_confirmation"));
        voteBroadcast = prefix + translateColors(messages.getString("vote_broadcast"));
        voteSuccess = prefix + translateColors(messages.getString("vote_success"));
        voteFail = prefix + translateColors(messages.getString("vote_fail"));
        adminIgnoreAdd = prefix + translateColors(messages.getString("admin_ignore_add"));
        adminIgnoreRemove = prefix + translateColors(messages.getString("admin_ignore_remove"));
        playerAlreadyPunished = prefix + translateColors(messages.getString("player_already_punished"));
        adminUnpunish = prefix + translateColors(messages.getString("admin_unpunish"));

        // Logs
        logVoteStart = messages.getString("log_vote_start");
        logPlayerVote = messages.getString("log_player_vote");
        logVoteEnd = messages.getString("log_vote_end");
        logVoteVoters = messages.getString("log_vote_voters");
        logVoteSuccess = messages.getString("log_vote_success");
        logVoteFailure = messages.getString("log_vote_failure");

        // Permissions
        permUse = config.getString("permissions.use", "shvotepunish.use");
        permBypass = config.getString("permissions.bypass", "shvotepunish.bypass");
        permAdmin = config.getString("permissions.admin", "shvotepunish.admin");
        permEligibilityBypass = config.getString("permissions.eligibility_bypass", "thesearch.search.*");
    }

    /** Taille d'un menu lue dans config.yml : multiple de 9, de 9 à 54. */
    int menuSize(String path, int def) {
        return Math.max(9, Math.min(54, config.getInt(path, def) / 9 * 9));
    }

    /** Case d'un bouton lue dans config.yml ; une case hors du menu est ramenée dedans, et dite dans la console au chargement. */
    int menuSlot(String path, int def, int size) {
        int slot = config.getInt(path, def);
        return slot >= 0 && slot < size ? slot : Math.min(def, size - 1);
    }

    private void checkSlots(String menu, int defSize, String... paths) {
        int size = menuSize(menu + ".size", defSize);
        for (String path : paths) {
            int slot = config.getInt(menu + "." + path);
            if (slot < 0 || slot >= size) {
                plugin.getLogger().warning("config.yml, " + menu + "." + path + " : la case " + slot + " n'existe pas dans un menu de "
                    + size + " cases (0 à " + (size - 1) + ").");
            }
        }
    }

    /** Matériau lu dans config.yml (nom du jeu ou ancien nom), celui donné si l'option manque ou est inconnue. */
    private Material material(String path, Material fallback) {
        Material found = NomsJeu.materiau(config.getString(path), plugin.getLogger(), "config.yml, " + path);
        return found != null ? found : fallback;
    }

    /** Bouton de vote du menu de vote. */
    public Material getVoteItemMaterial() {
        return voteItemMaterial;
    }

    /** Bouton « vous avez voté » du menu de vote. */
    public Material getVotedItemMaterial() {
        return votedItemMaterial;
    }

    /** Texte de config.yml avec ses couleurs, {player} remplacé (menus). */
    public String menuText(String path, String def, String player) {
        String text = config.getString(path);
        return translateColors(text == null ? def : text).replace("{player}", player);
    }

    /** Lignes de config.yml avec leurs couleurs, {player} remplacé (menus). */
    public List<String> menuLines(String path, String player) {
        return translateColors(config.getStringList(path)).stream()
            .map(line -> line.replace("{player}", player))
            .collect(Collectors.toList());
    }

    private String translateColors(String text) {
        return Texte.couleurs(text);
    }

    /** Message du refus renvoyé par {@link Protections#refusCible} (self, bypass, blacklist, punished). */
    public String messageRefusCible(String refus) {
        return switch (refus) {
            case "self" -> cannotPunishSelf;
            case "bypass", "blacklist" -> playerHasBypass;
            case "punished" -> playerAlreadyPunished;
            default -> playerNotFound;
        };
    }

    private List<String> translateColors(List<String> list) {
        return list.stream()
            .map(this::translateColors)
            .collect(Collectors.toList());
    }

    // --- Getters ---

    // Vote
    public String getCommandOnSuccess() {
        return commandOnSuccess;
    }

    public int getVoteDuration() {
        return voteDuration;
    }

    public String getRequiredVotesType() {
        return requiredVotesType;
    }

    public int getRequiredVotesValue() {
        return requiredVotesValue;
    }

    public List<String> getBlacklistedPlayers() {
        return blacklistedPlayers;
    }

    // Confirmation Menu
    public String getConfirmationMenuTitle() {
        return confirmationMenuTitle;
    }

    public Material getConfirmItemMaterial() {
        return confirmItemMaterial;
    }

    public String getConfirmItemName() {
        return confirmItemName;
    }

    public List<String> getConfirmItemLore() {
        return confirmItemLore;
    }

    public Material getCancelItemMaterial() {
        return cancelItemMaterial;
    }

    public String getCancelItemName() {
        return cancelItemName;
    }

    public List<String> getCancelItemLore() {
        return cancelItemLore;
    }

    // Vote Menu
    public String getVoteMenuTitle() {
        return voteMenuTitle;
    }

    public List<String> getVoteMenuPlayerHeadLore() {
        return voteMenuPlayerHeadLore;
    }

    // Discord
    /** Les envois sur Discord sont voulus et leur adresse est réglée. */
    public boolean isWebhookEnabled() {
        return webhookEnabled && webhookUrl != null;
    }

    /** L'adresse du webhook, null tant qu'elle n'est pas réglée. */
    public String getWebhookUrl() {
        return webhookUrl;
    }

    /** Une vraie adresse de webhook, pas l'exemple du fichier livré. */
    static boolean adresseReglee(String url) {
        return url.startsWith("https://") && !url.contains("CHANGE_ME") && !url.contains("VOTRE_URL");
    }

    public String getWebhookUsername() {
        return webhookUsername;
    }

    public String getWebhookAvatarUrl() {
        return webhookAvatarUrl;
    }

    public String getWebhookEmbedTitle() {
        return webhookEmbedTitle;
    }

    public int getWebhookEmbedColor() {
        return webhookEmbedColor;
    }

    public String getWebhookEmbedDescription() {
        return webhookEmbedDescription;
    }

    public String getFieldTitlePlayer() {
        return fieldTitlePlayer;
    }

    public String getFieldTitleFirstJoin() {
        return fieldTitleFirstJoin;
    }

    public String getFieldTitleLastMessages() {
        return fieldTitleLastMessages;
    }

    public String getWebhookEmbedFooter() {
        return webhookEmbedFooter;
    }

    // Messages
    public String getPlayerNotFoundMessage() {
        return playerNotFound;
    }

    public String getNoPermissionMessage() {
        return noPermission;
    }

    public String getVoteStartConfirmationMessage() {
        return voteStartConfirmation;
    }

    public String getVoteBroadcastMessage() {
        return voteBroadcast;
    }

    public String getVoteSuccessMessage() {
        return voteSuccess;
    }

    public String getVoteFailMessage() {
        return voteFail;
    }

    public String getAdminIgnoreAddMessage() {
        return adminIgnoreAdd;
    }

    public String getAdminIgnoreRemoveMessage() {
        return adminIgnoreRemove;
    }

    public String getAdminUnpunishMessage() {
        return adminUnpunish;
    }

    // Logs
    public String getLogVoteStart() {
        return logVoteStart;
    }

    public String getLogPlayerVote() {
        return logPlayerVote;
    }

    /** La ligne de journal d'un vote terminé, {outcome} et la liste des votants compris. */
    public String getLogVoteEnd(boolean success, String voters) {
        return logVoteEnd.replace("{outcome}", success ? logVoteSuccess : logVoteFailure) + logVoteVoters.replace("{voters}", voters);
    }

    // Permissions
    public String getUsePermission() {
        return permUse;
    }

    public String getBypassPermission() {
        return permBypass;
    }

    public String getAdminPermission() {
        return permAdmin;
    }

    public String getEligibilityBypassPermission() {
        return permEligibilityBypass;
    }

    /** Premier élément de la liste discord_webhook.content.embeds (une liste ne se lit pas par chemin). */
    private Map<?, ?> premierEmbed() {
        List<Map<?, ?>> embeds = config.getMapList("discord_webhook.content.embeds");
        return embeds.isEmpty() ? Map.of() : embeds.get(0);
    }

    private static String texteEmbed(Map<?, ?> embed, String cle, String defaut) {
        Object v = embed.get(cle);
        return v == null ? defaut : String.valueOf(v);
    }
}
