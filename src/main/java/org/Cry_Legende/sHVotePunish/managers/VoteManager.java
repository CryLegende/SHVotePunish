package org.Cry_Legende.sHVotePunish.managers;

import org.Cry_Legende.sHVotePunish.SHVotePunish;
import org.Cry_Legende.sHVotePunish.utils.DiscordWebhook;
import org.Cry_Legende.sHVotePunish.utils.ActionLog;
import org.Cry_Legende.sHVotePunish.utils.Texte;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.stream.Collectors;

public class VoteManager {

    private static final String LOG_FILE = "votes";

    private final SHVotePunish plugin;
    private final Map<UUID, ActiveVote> activeVotes = new ConcurrentHashMap<>();

    public VoteManager(SHVotePunish plugin) {
        this.plugin = plugin;
    }

    public void startVote(Player initiator, Player target) {
        startVote(initiator.getUniqueId(), initiator.getName(), target);
    }

    /**
     * Lance le vote contre un joueur de ce serveur ; seuls le nom et l'UUID de l'initiateur comptent.
     *
     * @return faux si un vote est déjà en cours contre cette cible
     */
    public boolean startVote(UUID initiatorId, String initiatorName, Player target) {
        if (isVoteInProgress(target.getUniqueId())) return false;

        int required = calculateRequiredVotes();
        ActiveVote vote = new ActiveVote(initiatorId, initiatorName, target.getUniqueId(), target.getName(), required);
        long durationSeconds = plugin.getConfigManager().getVoteDuration();

        // L'ajout décide : deux lancements au même instant contre la même cible ne donnent qu'un vote
        if (activeVotes.putIfAbsent(target.getUniqueId(), vote) != null) return false;

        announceStart(initiatorName, target.getName());
        webhookLancement(initiatorName, target.getName());

        String logMessage = plugin.getConfigManager().getLogVoteStart()
            .replace("{initiator}", initiatorName)
            .replace("{target}", target.getName());
        ActionLog.write(plugin, LOG_FILE, logMessage);

        vote.setExpirationTask(Bukkit.getScheduler().runTaskLater(plugin, () -> {
            ActiveVote currentVote = activeVotes.get(target.getUniqueId());
            if (currentVote == vote) {
                endVote(currentVote, false);
            }
        }, durationSeconds * 20L));
        return true;
    }

    /** Vote d'un joueur de ce serveur. */
    public void addVote(Player voter, UUID targetId) {
        ActiveVote vote = activeVotes.get(targetId);
        if (vote == null || vote.hasVoted(voter.getUniqueId())) return;

        registerVote(vote, voter.getUniqueId(), voter.getName());
    }

    private void registerVote(ActiveVote vote, UUID voterId, String voterName) {
        if (!vote.addVoter(voterId, voterName)) return; // déjà compté : ni deuxième ligne de journal ni deuxième fin
        updateGUIsForVote(vote);

        String logMessage = plugin.getConfigManager().getLogPlayerVote()
            .replace("{voter}", voterName)
            .replace("{target}", vote.getTargetName());
        ActionLog.write(plugin, LOG_FILE, logMessage);

        if (vote.isSuccessful()) {
            endVote(vote, true);
        }
    }

    /** La cible s'en va : le vote continue jusqu'à son terme, ses votants en sont prévenus une fois. */
    public void targetLeft(ActiveVote vote) {
        if (!vote.markTargetLeft()) return;
        String message = plugin.getConfigManager().get("vote_target_left", "player", vote.getTargetName());
        for (UUID voterId : vote.getVoters()) {
            Player voter = Bukkit.getPlayer(voterId);
            if (voter != null && !voterId.equals(vote.getTargetUUID())) voter.sendMessage(Texte.composant(message));
        }
    }

    /** Le vote en cours contre ce pseudo, cible partie comprise ; null sinon. */
    public ActiveVote findVote(String targetName) {
        for (ActiveVote vote : activeVotes.values()) {
            if (vote.getTargetName().equalsIgnoreCase(targetName)) return vote;
        }
        return null;
    }

    public void endVote(ActiveVote vote, boolean success) {
        // Une seule fin par vote, quel que soit ce qui la déclenche (dernier vote, délai)
        if (!activeVotes.remove(vote.getTargetUUID(), vote)) return;
        if (vote.getExpirationTask() != null) vote.getExpirationTask().cancel();

        ConfigManager cfg = plugin.getConfigManager();

        // Log amélioré pour inclure la liste des votants
        String punishers = vote.getVoters().stream()
            .map(vote::nameOf)
            .filter(Objects::nonNull)
            .collect(Collectors.joining(", "));

        String logMessage = cfg.getLogVoteEnd()
            .replace("{target}", vote.getTargetName())
            .replace("{outcome}", success ? "SUCCESS" : "FAILURE")
            .replace("{current}", String.valueOf(vote.getCurrentVotes()))
            .replace("{required}", String.valueOf(vote.getRequiredVotes()))
            + " | Votants: [" + punishers + "]";
        ActionLog.write(plugin, LOG_FILE, logMessage);

        if (success) {
            applySuccess(vote);
        } else {
            announceEnd(false, vote.getTargetName());
            // Une cible partie en cours de route : celui qui a lancé le vote n'en est pas pénalisé
            if (!vote.hasTargetLeft()) plugin.getProtections().noterEchec(vote.getInitiatorUUID());
        }

        closeViewers(vote);
        // Les messages gardés d'un absent ne servaient plus qu'à ce vote
        if (Bukkit.getPlayer(vote.getTargetUUID()) == null) plugin.getPlayerListener().forget(vote.getTargetUUID());
    }

    /** Vote réussi : annonce, liste des sanctionnés, commande de sanction et webhook. */
    private void applySuccess(ActiveVote vote) {
        ConfigManager cfg = plugin.getConfigManager();
        announceEnd(true, vote.getTargetName());

        // NOUVEAU: Ajoute le joueur à la liste des joueurs déjà sanctionnés
        plugin.getStorage().addPunishedPlayer(vote.getTargetUUID(), vote.getTargetName());

        String command = cfg.getCommandOnSuccess().replace("{player}", vote.getTargetName()).replace("{uuid}", vote.getTargetUUID().toString());
        Bukkit.getScheduler().runTask(plugin, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command));

        if (cfg.isWebhookEnabled()) {
            try {
                sendDiscordWebhook(vote);
            } catch (Exception e) {
                plugin.getLogger().log(Level.SEVERE, "Une erreur critique est survenue lors de la préparation du webhook Discord. La sanction a quand même été appliquée.", e);
            }
        }
    }

    /** Prévient le staff dès le lancement (discord_webhook.au_lancement), avec les derniers messages de la cible. */
    private void webhookLancement(String initiatorName, String targetName) {
        ConfigManager cfg = plugin.getConfigManager();
        if (!cfg.isWebhookEnabled() || !plugin.getConfig().getBoolean("discord_webhook.au_lancement", true)) return;
        String url = cfg.getWebhookUrl();
        if (url == null || url.isEmpty() || url.contains("CHANGE_ME")) return;
        String contenu = cfg.text("webhook_lancement").replace("{initiator}", initiatorName).replace("{target}", targetName);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                DiscordWebhook webhook = new DiscordWebhook(url);
                webhook.setContent(new JSONObject()
                    .put("username", cfg.getWebhookUsername())
                    .put("content", Texte.sansCouleurs(contenu))
                    .put("allowed_mentions", new JSONObject().put("parse", new JSONArray()))
                    .toString());
                webhook.execute();
            } catch (Exception e) {
                plugin.getLogger().warning("Webhook du lancement de vote non envoyé : " + e.getMessage());
            }
        });
    }

    // --- Annonces ---

    public void announceStart(String initiatorName, String targetName) {
        String broadcastMessage = plugin.getConfigManager().getVoteBroadcastMessage()
            .replace("{initiator}", initiatorName)
            .replace("{target}", targetName);
        diffuser(broadcastMessage);
    }

    public void announceEnd(boolean success, String targetName) {
        ConfigManager cfg = plugin.getConfigManager();
        String message = success ? cfg.getVoteSuccessMessage() : cfg.getVoteFailMessage();
        diffuser(message.replace("{player}", targetName));
    }

    /** Annonce à tous les joueurs et à la console (texte aux codes §). */
    private static void diffuser(String texte) {
        Bukkit.broadcast(Texte.composant(texte));
    }

    private void closeViewers(ActiveVote vote) {
        vote.getViewers().stream()
            .map(Bukkit::getPlayer)
            .filter(Objects::nonNull)
            .forEach(Player::closeInventory);
    }

    public void updateGUIsForVote(ActiveVote vote) {
        GUIManager guiManager = new GUIManager(plugin);
        for (UUID viewerUUID : vote.getViewers()) {
            Player viewer = Bukkit.getPlayer(viewerUUID);
            if (viewer != null && viewer.getOpenInventory().getTopInventory().getHolder(false) instanceof VoteGUIHolder) {
                guiManager.updateVoteMenu(viewer, viewer.getOpenInventory().getTopInventory(), vote);
            }
        }
    }

    /** Date au format de config.yml, ou au format {@code fallback} si celui de config.yml est illisible. */
    private static String formatDate(String pattern, String fallback, Date date) {
        try {
            return new SimpleDateFormat(pattern).format(date);
        } catch (IllegalArgumentException e) {
            return new SimpleDateFormat(fallback).format(date);
        }
    }

    private void sendDiscordWebhook(ActiveVote vote) {
        ConfigManager cfg = plugin.getConfigManager();
        if (cfg.getWebhookUrl() == null || cfg.getWebhookUrl().isEmpty() || cfg.getWebhookUrl().contains("VOTRE_URL")) {
            plugin.getLogger().warning("L'URL du Webhook Discord n'est pas configurée. Notification non envoyée.");
            return;
        }

        // Lecture des joueurs (hors ligne compris) sur le thread principal ; la tâche asynchrone ne fait que l'envoi
        OfflinePlayer target = Bukkit.getOfflinePlayer(vote.getTargetUUID());
        final String dateFormat = plugin.getConfig().getString("discord_webhook.format_date", "dd/MM/yyyy HH:mm");
        final String timeFormat = plugin.getConfig().getString("discord_webhook.format_heure", "HH:mm:ss");
        final String noMessage = plugin.getConfig().getString("discord_webhook.aucun_message", "Aucun message récent enregistré.");
        final String firstJoin = formatDate(dateFormat, "dd/MM/yyyy HH:mm", new Date(target.getFirstPlayed()));
        String voters = vote.getVoters().stream().map(vote::nameOf).filter(Objects::nonNull).collect(Collectors.joining(", "));
        if (voters.isEmpty()) voters = plugin.getConfig().getString("discord_webhook.aucun_votant", "N/A");
        final String punishers = voters;
        final String recentMessages = plugin.getPlayerListener().getFormattedRecentMessages(vote.getTargetUUID());

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("username", Optional.ofNullable(cfg.getWebhookUsername()).orElse("Alerte Plugin"));
                payload.put("avatar_url", Optional.ofNullable(cfg.getWebhookAvatarUrl()).orElse("").replace("{player}", vote.getTargetName()));

                JSONObject embed = new JSONObject();
                embed.put("title", Optional.ofNullable(cfg.getWebhookEmbedTitle()).orElse("Rapport de Sanction"));
                embed.put("color", cfg.getWebhookEmbedColor() != 0 ? cfg.getWebhookEmbedColor() : 15158332);

                String finalDescription = Optional.ofNullable(cfg.getWebhookEmbedDescription())
                    .orElse("**Joueurs ayant voté:**\n{punisher_list}")
                    .replace("{punisher_list}", punishers);
                embed.put("description", finalDescription);

                String lastMessages = recentMessages;
                if (lastMessages.length() > 1020) lastMessages = lastMessages.substring(0, 1020) + "...";
                if (lastMessages.isEmpty()) lastMessages = noMessage;

                JSONArray fields = new JSONArray();
                fields.put(new JSONObject().put("name", cfg.getFieldTitlePlayer()).put("value", "`" + vote.getTargetName() + "`").put("inline", true));
                fields.put(new JSONObject().put("name", cfg.getFieldTitleFirstJoin()).put("value", firstJoin).put("inline", true));
                fields.put(new JSONObject().put("name", cfg.getFieldTitleLastMessages()).put("value", lastMessages).put("inline", false));
                embed.put("fields", fields);

                JSONObject footer = new JSONObject();
                footer.put("text", Optional.ofNullable(cfg.getWebhookEmbedFooter()).orElse("SHVotePunish • {current_time}").replace("{current_time}", formatDate(timeFormat, "HH:mm:ss", new Date())));
                embed.put("footer", footer);

                payload.put("embeds", new JSONArray().put(embed));

                DiscordWebhook webhook = new DiscordWebhook(cfg.getWebhookUrl());
                webhook.setContent(payload.toString());
                webhook.execute();

            } catch (Exception e) {
                plugin.getLogger().log(Level.SEVERE, "Erreur lors de l'envoi du Webhook Discord (tâche asynchrone)", e);
            }
        });
    }

    private int calculateRequiredVotes() {
        ConfigManager cfg = plugin.getConfigManager();
        if (cfg.getRequiredVotesType().equalsIgnoreCase("FIXED")) {
            return cfg.getRequiredVotesValue();
        } else {
            long onlinePlayers = Bukkit.getOnlinePlayers().size();
            return (int) Math.ceil(onlinePlayers * (double) cfg.getRequiredVotesValue() / 100.0);
        }
    }

    public void cancelAllVotes() {
        activeVotes.values().forEach(vote -> {
            if (vote.getExpirationTask() != null) vote.getExpirationTask().cancel();
        });
        activeVotes.clear();
        plugin.getLogger().info("Tous les votes en cours ont été annulés.");
    }

    public boolean isVoteInProgress(UUID targetUUID) {
        return activeVotes.containsKey(targetUUID);
    }

    public ActiveVote getActiveVote(UUID targetUUID) {
        return activeVotes.get(targetUUID);
    }

    public Map<UUID, ActiveVote> getActiveVotes() {
        return activeVotes;
    }

    public static class ActiveVote {
        private final UUID initiatorUUID;
        private final String initiatorName;
        private final UUID targetUUID;
        private final String targetName;
        private final int requiredVotes;
        // Collections sûres entre fils : un vote est touché par les clics, les tâches et les départs de joueurs
        private final Set<UUID> voters = ConcurrentHashMap.newKeySet();
        private final Map<UUID, String> voterNames = new ConcurrentHashMap<>();
        private final Set<UUID> viewers = ConcurrentHashMap.newKeySet();
        private final Set<String> ips = java.util.concurrent.ConcurrentHashMap.newKeySet();
        private volatile BukkitTask expirationTask;
        private volatile boolean targetLeft;

        public ActiveVote(UUID initiatorUUID, String initiatorName, UUID targetUUID, String targetName, int requiredVotes) {
            this.initiatorUUID = initiatorUUID;
            this.initiatorName = initiatorName;
            this.targetUUID = targetUUID;
            this.targetName = targetName;
            this.requiredVotes = requiredVotes;
            addVoter(initiatorUUID, initiatorName);
        }

        /** @return faux si ce votant était déjà compté */
        public boolean addVoter(UUID voterUUID, String voterName) {
            if (voterName != null) this.voterNames.put(voterUUID, voterName);
            return this.voters.add(voterUUID);
        }

        /** Pseudo d'un votant : celui noté au vote, ou à défaut celui connu de ce serveur. */
        public String nameOf(UUID voterUUID) {
            String name = voterNames.get(voterUUID);
            return name != null ? name : Bukkit.getOfflinePlayer(voterUUID).getName();
        }

        /** Note l'adresse IP d'un votant ; faux si elle a déjà voté dans ce vote (double compte). */
        public boolean ajouterIp(String ip) {
            return ips.add(ip);
        }

        /** Note le départ de la cible ; vrai la première fois seulement. */
        public synchronized boolean markTargetLeft() {
            if (targetLeft) return false;
            targetLeft = true;
            return true;
        }

        /** La cible a quitté le serveur au moins une fois pendant ce vote. */
        public boolean hasTargetLeft() {
            return targetLeft;
        }

        public boolean hasVoted(UUID voterUUID) {
            return this.voters.contains(voterUUID);
        }

        public boolean isSuccessful() {
            return voters.size() >= requiredVotes;
        }

        public void addViewer(UUID viewerUUID) {
            this.viewers.add(viewerUUID);
        }

        public void removeViewer(UUID viewerUUID) {
            this.viewers.remove(viewerUUID);
        }

        public Set<UUID> getViewers() {
            return Set.copyOf(this.viewers);
        }

        public UUID getInitiatorUUID() {
            return initiatorUUID;
        }

        public String getInitiatorName() {
            return initiatorName;
        }

        public UUID getTargetUUID() {
            return targetUUID;
        }

        public String getTargetName() {
            return targetName;
        }

        public int getCurrentVotes() {
            return voters.size();
        }

        public int getRequiredVotes() {
            return requiredVotes;
        }

        public Set<UUID> getVoters() {
            return Set.copyOf(voters);
        }

        public BukkitTask getExpirationTask() {
            return expirationTask;
        }

        public void setExpirationTask(BukkitTask expirationTask) {
            this.expirationTask = expirationTask;
        }
    }
}
