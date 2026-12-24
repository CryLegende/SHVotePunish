package org.Cry_Legende.sHVotePunish.listeners;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.sHVotePunish.SHVotePunish;
import org.Cry_Legende.sHVotePunish.managers.VoteManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Garde les derniers messages de chaque joueur (pour le webhook et le menu de vote) ; ceux d'une cible qui se
 * déconnecte restent jusqu'à la fin du vote. Les messages refusés par le filtre du chat sont gardés aussi, marqués comme bloqués.
 */
public class PlayerListener implements Listener {

    /** Message de chat gardé. */
    private record Message(String texte, boolean bloque) {
    }

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private final SHVotePunish plugin;
    private final VoteManager voteManager;

    // Le chat arrive hors du fil principal : file concurrente par joueur
    private final Map<UUID, Deque<Message>> recentMessages = new ConcurrentHashMap<>();
    private volatile int maxMessagesToStore;

    public PlayerListener(SHVotePunish plugin) {
        this.plugin = plugin;
        this.voteManager = plugin.getVoteManager();
        this.maxMessagesToStore = plugin.getConfig().getInt("discord_webhook.last_messages_limit", 10);
    }

    /** Relit la limite de messages gardés (rechargement) ; ceux déjà gardés restent. */
    public void refreshLimit() {
        this.maxMessagesToStore = plugin.getConfig().getInt("discord_webhook.last_messages_limit", 10);
    }

    /** Lu en dernier (MONITOR), annulé compris : le texte est celui que les autres voient, ou le message bloqué. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerChat(AsyncChatEvent event) {
        int limite = Math.max(maxMessagesToStore, 5);
        Deque<Message> messages = recentMessages.computeIfAbsent(event.getPlayer().getUniqueId(), k -> new ConcurrentLinkedDeque<>());
        messages.addLast(new Message(PLAIN.serialize(event.message()), event.isCancelled()));
        while (messages.size() > limite) messages.pollFirst();
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID playerUUID = player.getUniqueId();

        // La cible d'un vote ne lui échappe pas en partant : le vote continue, avec ses derniers messages
        VoteManager.ActiveVote vote = voteManager.getActiveVote(playerUUID);
        if (vote != null) {
            voteManager.targetLeft(vote);
        } else {
            recentMessages.remove(playerUUID);
        }
    }

    /** Oublie les messages d'un joueur parti, une fois le vote contre lui terminé. */
    public void forget(UUID uuid) {
        recentMessages.remove(uuid);
    }

    /** Derniers messages pour le webhook du staff, messages bloqués compris (marqués). */
    public String getFormattedRecentMessages(UUID uuid) {
        Deque<Message> messages = recentMessages.get(uuid);
        if (messages == null || messages.isEmpty()) {
            return plugin.getConfig().getString("discord_webhook.aucun_message", "Aucun message récent enregistré.");
        }
        String bloque = plugin.getConfig().getString("discord_webhook.marque_message_bloque", "🚫 ");
        StringBuilder formattedMessages = new StringBuilder();
        int ignores = Math.max(0, messages.size() - maxMessagesToStore);
        for (Message msg : messages) {
            if (ignores-- > 0) continue;
            // Pas d'échappement JSON ici : JSONObject#put s'en charge
            formattedMessages.append(msg.bloque() ? bloque + "`" : "`").append(msg.texte().replace('`', '\'')).append("`\n");
        }
        return formattedMessages.toString();
    }

    /**
     * Lignes du menu de vote : les {@code max} derniers messages, du plus ancien au plus récent. Un message bloqué
     * n'est pas recopié : on montre {@code bloque} à sa place.
     */
    public List<String> menuLines(UUID uuid, int max, int longueur, String format, String bloque) {
        Deque<Message> messages = recentMessages.get(uuid);
        List<String> lignes = new ArrayList<>();
        if (messages == null) return lignes;
        Iterator<Message> it = messages.descendingIterator();
        while (it.hasNext() && lignes.size() < max) {
            Message msg = it.next();
            String texte = msg.texte().length() > longueur ? msg.texte().substring(0, Math.max(0, longueur)) + "…" : msg.texte();
            lignes.add(0, msg.bloque() ? bloque : format.replace("{message}", texte.replace('§', '&')));
        }
        return lignes;
    }
}
