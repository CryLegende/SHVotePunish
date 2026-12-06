package org.Cry_Legende.sHVotePunish.managers;

import org.Cry_Legende.sHVotePunish.SHVotePunish;
import org.Cry_Legende.sHVotePunish.utils.PlayerHeads;
import org.Cry_Legende.sHVotePunish.utils.Texte;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Gère la création, l'ouverture et la mise à jour des interfaces graphiques (menus) du plugin.
 */
public class GUIManager {

    private final SHVotePunish plugin;
    private final ConfigManager configManager;

    // Clés uniques pour stocker des données sur les items, évitant les conflits avec d'autres plugins.
    public static final NamespacedKey CONFIRM_BUTTON_KEY = new NamespacedKey(SHVotePunish.getInstance(), "sv_confirm_vote_target");
    public static final NamespacedKey VOTE_BUTTON_KEY = new NamespacedKey(SHVotePunish.getInstance(), "sv_vote_yes_target");


    public GUIManager(SHVotePunish plugin) {
        this.plugin = plugin;
        this.configManager = plugin.getConfigManager();
    }

    /**
     * Ouvre le menu de confirmation pour l'initiateur du vote.
     *
     * @param initiator Le joueur qui lance la commande.
     * @param target    Le joueur ciblé par le vote.
     */
    public void openConfirmationMenu(Player initiator, Player target) {
        openConfirmationMenu(initiator, target.getUniqueId(), target.getName());
    }

    /**
     * Ouvre le menu de confirmation, la cible pouvant être sur un autre serveur (mode réseau).
     *
     * @param initiator  Le joueur qui lance la commande.
     * @param targetId   UUID du joueur ciblé par le vote.
     * @param targetName Pseudo du joueur ciblé.
     */
    public void openConfirmationMenu(Player initiator, UUID targetId, String targetName) {
        String title = configManager.getConfirmationMenuTitle().replace("{player}", targetName);
        Inventory inv = Bukkit.createInventory(new ConfirmationGUIHolder(), size("confirmation_menu.size", 27), Texte.composant(title));

        // Tête du joueur cible
        inv.setItem(slot("confirmation_menu.head_slot", 13), createPlayerHead(targetId, targetName,
            configManager.menuText("confirmation_menu.head_name", "&e&l{player}", targetName), new ArrayList<>()));

        // Bouton Confirmer
        ItemStack confirmItem = createGuiItem(
            configManager.getConfirmItemMaterial(),
            configManager.getConfirmItemName(),
            replacePlaceholders(configManager.getConfirmItemLore(), targetName)
        );
        ItemMeta confirmMeta = confirmItem.getItemMeta();
        confirmMeta.getPersistentDataContainer().set(CONFIRM_BUTTON_KEY, PersistentDataType.STRING, targetId.toString());
        confirmItem.setItemMeta(confirmMeta);
        inv.setItem(slot("confirmation_menu.confirm_item.slot", 11), confirmItem);

        // Bouton Annuler
        ItemStack cancelItem = createGuiItem(
            configManager.getCancelItemMaterial(),
            configManager.getCancelItemName(),
            replacePlaceholders(configManager.getCancelItemLore(), targetName)
        );
        inv.setItem(slot("confirmation_menu.cancel_item.slot", 15), cancelItem);

        initiator.openInventory(inv);
    }

    /**
     * Ouvre le menu de vote principal pour un joueur.
     *
     * @param player Le joueur qui veut voter.
     * @param vote   L'instance du vote en cours.
     */
    public void openVoteMenu(Player player, VoteManager.ActiveVote vote) {
        String title = configManager.getVoteMenuTitle().replace("{player}", vote.getTargetName());
        Inventory inv = Bukkit.createInventory(new VoteGUIHolder(), size("vote_menu.size", 36), Texte.composant(title));

        updateVoteMenu(player, inv, vote); // Remplit les items pour ce joueur spécifique

        player.openInventory(inv);
        vote.addViewer(player.getUniqueId());
    }

    /**
     * Met à jour le contenu d'un menu de vote. Peut être appelé pour le remplissage initial ou pour un refresh.
     *
     * @param viewer Le joueur qui regarde l'inventaire.
     * @param inv    L'inventaire à mettre à jour.
     * @param vote   L'instance du vote en cours.
     */
    public void updateVoteMenu(Player viewer, Inventory inv, VoteManager.ActiveVote vote) {
        // Sans réseau, un vote dont la cible n'est plus là n'a plus de menu. Avec SHNetwork, la cible peut être sur un autre serveur.
        if (!vote.isNetworked() && Bukkit.getPlayer(vote.getTargetUUID()) == null) return;

        // Tête du joueur avec les stats du vote
        List<String> lore = configManager.getVoteMenuPlayerHeadLore().stream()
            .flatMap(line -> line.contains("{derniers_messages}") ? derniersMessages(vote).stream() : java.util.stream.Stream.of(line))
            .map(line -> line.replace("{player}", vote.getTargetName())
                .replace("{current_votes}", String.valueOf(vote.getCurrentVotes()))
                .replace("{required_votes}", String.valueOf(vote.getRequiredVotes())))
            .collect(Collectors.toList());
        String target = vote.getTargetName();
        inv.setItem(slot("vote_menu.head_slot", 13), createPlayerHead(vote.getTargetUUID(), target,
            configManager.menuText("vote_menu.head_name", "&eInformations sur {player}", target), lore));

        // Bouton pour voter "OUI" ou indiquer que le joueur a déjà voté
        int voteSlot = slot("vote_menu.vote_slot", 22);
        if (vote.hasVoted(viewer.getUniqueId())) {
            ItemStack alreadyVotedItem = createGuiItem(configManager.getVotedItemMaterial(),
                configManager.menuText("vote_menu.voted_item.name", "&a&lVous avez voté !", target),
                configManager.menuLines("vote_menu.voted_item.lore", target));
            inv.setItem(voteSlot, alreadyVotedItem);
        } else {
            ItemStack voteYesItem = createGuiItem(configManager.getVoteItemMaterial(),
                configManager.menuText("vote_menu.vote_item.name", "&a&lVOTER OUI", target),
                configManager.menuLines("vote_menu.vote_item.lore", target));
            ItemMeta meta = voteYesItem.getItemMeta();
            meta.getPersistentDataContainer().set(VOTE_BUTTON_KEY, PersistentDataType.STRING, vote.getTargetUUID().toString());
            voteYesItem.setItemMeta(meta);
            inv.setItem(voteSlot, voteYesItem);
        }
    }


    // --- Méthodes utilitaires ---

    /** Derniers messages de la cible, ou une ligne qui dit qu'il n'y en a pas (messages bloqués jamais recopiés). */
    private List<String> derniersMessages(VoteManager.ActiveVote vote) {
        int max = plugin.getConfig().getInt("vote_menu.derniers_messages", 5);
        List<String> lignes = plugin.getPlayerListener().menuLines(vote.getTargetUUID(), max,
            plugin.getConfig().getInt("vote_menu.derniers_messages_longueur", 40),
            configManager.text("menu_dernier_message"), configManager.text("menu_message_bloque"));
        if (lignes.isEmpty()) return List.of(configManager.text("menu_aucun_message"));
        return lignes;
    }

    /** Taille d'un menu lue dans config.yml : multiple de 9, de 9 à 54. */
    private int size(String path, int def) {
        int size = plugin.getConfig().getInt(path, def);
        return Math.max(9, Math.min(54, size / 9 * 9));
    }

    /** Case d'un bouton lue dans config.yml. */
    private int slot(String path, int def) {
        return plugin.getConfig().getInt(path, def);
    }

    private ItemStack createGuiItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Texte.composant(name));
            meta.lore(Texte.composants(lore));
            item.setItemMeta(meta);
        }
        return item;
    }

    /** Tête du joueur avec son skin, qu'il soit sur ce serveur ou sur un autre (cible d'un vote réseau). */
    private ItemStack createPlayerHead(UUID id, String name, String title, List<String> lore) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD, 1);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        if (meta != null) {
            PlayerHeads.apply(meta, id, name);
            meta.displayName(Texte.composant(title));
            meta.lore(Texte.composants(lore));
            item.setItemMeta(meta);
        }
        return item;
    }

    private List<String> replacePlaceholders(List<String> lore, String targetName) {
        return lore.stream()
            .map(line -> line.replace("{player}", targetName))
            .collect(Collectors.toList());
    }
}
