package org.Cry_Legende.sHVotePunish.data;

import org.Cry_Legende.sHVotePunish.SHVotePunish;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Gère le stockage persistant des données du plugin, comme les joueurs ignorés et sanctionnés.
 * Utilise des fichiers dédiés : ignored_players.yml et punished_players.yml.
 */
public class Storage {

    private final SHVotePunish plugin;

    // Fichiers et configurations
    private File ignoredFile;
    private FileConfiguration ignoredConfig;
    private File punishedFile;
    private FileConfiguration punishedConfig;

    // Utiliser des Sets pour des recherches rapides (O(1) en moyenne).
    // Ensembles sûrs entre fils.
    private final Set<UUID> ignoredPlayers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> punishedPlayers = new ConcurrentHashMap<>(); // date de la sanction, 0 si inconnue
    /** Fichier à écrire -> son contenu, tant que le fil asynchrone ne l'a pas fait. */
    private final Map<File, String> toWrite = new ConcurrentHashMap<>();

    public Storage(SHVotePunish plugin) {
        this.plugin = plugin;
        setupFiles();
        load();
    }

    /**
     * Initialise les fichiers de stockage.
     * Crée les fichiers et les dossiers s'ils n'existent pas.
     */
    private void setupFiles() {
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }

        // Fichier pour les joueurs ignorés
        ignoredFile = new File(plugin.getDataFolder(), "ignored_players.yml");
        if (!ignoredFile.exists()) {
            try {
                ignoredFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Impossible de créer le fichier ignored_players.yml", e);
            }
        }
        ignoredConfig = YamlConfiguration.loadConfiguration(ignoredFile);

        // Fichier pour les joueurs déjà sanctionnés
        punishedFile = new File(plugin.getDataFolder(), "punished_players.yml");
        if (!punishedFile.exists()) {
            try {
                punishedFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Impossible de créer le fichier punished_players.yml", e);
            }
        }
        punishedConfig = YamlConfiguration.loadConfiguration(punishedFile);
    }

    /**
     * Charge toutes les listes depuis les fichiers de configuration.
     */
    public void load() {
        // Charger les joueurs ignorés
        ignoredPlayers.clear();
        List<String> ignoredUuidsAsString = ignoredConfig.getStringList("ignored-players");
        for (String uuidStr : ignoredUuidsAsString) {
            try {
                ignoredPlayers.add(UUID.fromString(uuidStr));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("UUID invalide '" + uuidStr + "' trouvé dans ignored_players.yml.");
            }
        }

        punishedPlayers.clear();
        punishedPlayers.putAll(readPunished(punishedConfig, plugin.getLogger()));
    }

    /**
     * punished_players.yml : la liste « punished-players » (UUID) et la date de chaque sanction dans « punished-dates ».
     * Une entrée sans date vaut 0 : sanction ancienne.
     */
    static Map<UUID, Long> readPunished(FileConfiguration file, Logger logger) {
        Map<UUID, Long> read = new HashMap<>();
        for (String uuidStr : file.getStringList("punished-players")) {
            try {
                read.put(UUID.fromString(uuidStr), file.getLong("punished-dates." + uuidStr, 0L));
            } catch (IllegalArgumentException e) {
                logger.warning("UUID invalide '" + uuidStr + "' trouvé dans punished_players.yml.");
            }
        }
        return read;
    }

    static void writePunished(FileConfiguration file, Map<UUID, Long> punished) {
        file.set("punished-players", punished.keySet().stream().map(UUID::toString).collect(Collectors.toList()));
        file.set("punished-dates", null);
        punished.forEach((uuid, date) -> {
            if (date > 0) file.set("punished-dates." + uuid, date);
        });
    }

    /**
     * La sanction protège-t-elle encore d'un nouveau vote ?
     *
     * @param date date de la sanction (null : jamais sanctionné ; 0 : ancienne, date inconnue)
     * @param days jours de protection ; 0 = jamais, -1 = pour toujours
     */
    static boolean stillProtected(Long date, int days, long now) {
        if (date == null || days == 0) return false;
        if (days < 0) return true;
        return date > 0 && now - date < days * 86_400_000L;
    }

    /**
     * Sauvegarde la liste des joueurs ignorés dans le fichier.
     */
    private synchronized void saveIgnored() {
        List<String> ignoredUuidsAsString = ignoredPlayers.stream()
            .map(UUID::toString)
            .collect(Collectors.toList());

        ignoredConfig.set("ignored-players", ignoredUuidsAsString);
        save(ignoredFile, ignoredConfig);
    }

    private synchronized void savePunished() {
        writePunished(punishedConfig, punishedPlayers);
        save(punishedFile, punishedConfig);
    }

    /** L'écriture se fait hors du fil du jeu ; le dernier contenu demandé est toujours celui qui reste. */
    private void save(File file, FileConfiguration content) {
        toWrite.put(file, content.saveToString());
        if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, this::flush);
        } else {
            flush();
        }
    }

    /** Écrit ce qui attend. Appelé aussi à l'arrêt du plugin : rien ne se perd. */
    public void flush() {
        synchronized (toWrite) {
            for (File file : List.copyOf(toWrite.keySet())) {
                String content = toWrite.remove(file);
                if (content == null) continue;
                try {
                    replace(file.toPath(), content);
                } catch (IOException e) {
                    plugin.getLogger().log(Level.SEVERE, "Impossible de sauvegarder les données dans " + file.getName(), e);
                }
            }
        }
    }

    /** Écrit à côté puis met à la place : un arrêt brutal laisse l'ancien fichier ou le nouveau, jamais un fichier coupé. */
    static void replace(Path file, String content) throws IOException {
        Path next = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(next, content, StandardCharsets.UTF_8);
        Files.move(next, file, StandardCopyOption.REPLACE_EXISTING);
    }

    // --- Gestion des joueurs ignorés ---

    public void addIgnoredPlayer(UUID uuid) {
        if (ignoredPlayers.add(uuid)) {
            saveIgnored();
        }
    }

    public void removeIgnoredPlayer(UUID uuid) {
        if (ignoredPlayers.remove(uuid)) {
            saveIgnored();
        }
    }

    public boolean isPlayerIgnored(UUID uuid) {
        return ignoredPlayers.contains(uuid);
    }

    /** Copie de la liste des joueurs ignorés. */
    public Set<UUID> getIgnoredPlayers() {
        return Set.copyOf(ignoredPlayers);
    }

    /** Copie de la liste des joueurs déjà sanctionnés. */
    public Set<UUID> getPunishedPlayers() {
        return Set.copyOf(punishedPlayers.keySet());
    }


    // --- NOUVEAU: Gestion des joueurs sanctionnés ---

    /**
     * Ajoute un joueur à la liste des joueurs déjà sanctionnés et sauvegarde.
     *
     * @param uuid L'UUID du joueur à ajouter.
     */
    public void addPunishedPlayer(UUID uuid) {
        punishedPlayers.put(uuid, System.currentTimeMillis());
        savePunished();
    }

    /**
     * Retire un joueur de la liste des joueurs sanctionnés (pardon) et sauvegarde.
     *
     * @param uuid L'UUID du joueur à retirer.
     */
    public void removePunishedPlayer(UUID uuid) {
        if (punishedPlayers.remove(uuid) != null) {
            savePunished();
        }
    }

    /** Vrai tant que la sanction de ce joueur le protège d'un nouveau vote (protection-apres-sanction-jours). */
    public boolean isPlayerPunished(UUID uuid) {
        return stillProtected(punishedPlayers.get(uuid),
            plugin.getConfig().getInt("protections.protection-apres-sanction-jours", 7), System.currentTimeMillis());
    }
}
