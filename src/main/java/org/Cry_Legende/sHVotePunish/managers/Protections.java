package org.Cry_Legende.sHVotePunish.managers;

import org.Cry_Legende.sHVotePunish.SHVotePunish;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Garde-fous des votes (section protections de config.yml) : staff connecté, temps de jeu, délais entre deux votes
 * lancés par un même joueur, plafond par jour, un vote par adresse IP.
 */
public final class Protections {

    private final SHVotePunish plugin;
    private final Map<UUID, Deque<Long>> lancements = new ConcurrentHashMap<>();
    private final Map<UUID, Long> echecs = new ConcurrentHashMap<>();

    public Protections(SHVotePunish plugin) {
        this.plugin = plugin;
    }

    private FileConfiguration config() {
        return plugin.getConfig();
    }

    /** Clé de messages.yml qui explique pourquoi ce joueur ne peut pas lancer de vote, ou null. */
    public String refusLancement(Player initiateur) {
        if (plugin.hasPermission(initiateur, plugin.getConfigManager().getAdminPermission())) return null;
        // Ce qui tient au joueur d'abord : sinon la réponse changerait dès qu'un membre du staff, même invisible, est là
        String refus = refusDuJoueur(initiateur);
        if (refus != null) return refus;
        return config().getBoolean("protections.bloquer-si-staff-connecte", true) && staffConnecte() ? "refus_staff_connecte" : null;
    }

    /** Temps de jeu, délais et plafond de celui qui lance : clé de messages.yml du refus, ou null. */
    private String refusDuJoueur(Player initiateur) {
        if (minutesDeJeu(initiateur) < config().getInt("protections.temps-de-jeu-lancer-minutes", 120)) return "refus_temps_de_jeu";
        long maintenant = System.currentTimeMillis();
        Long echec = echecs.get(initiateur.getUniqueId());
        if (echec != null && maintenant - echec < config().getLong("protections.delai-apres-echec-minutes", 30) * 60_000L) {
            return "refus_delai_echec";
        }
        Deque<Long> faits = lancements.get(initiateur.getUniqueId());
        if (faits != null) {
            synchronized (faits) {
                return refusDelais(faits, maintenant,
                    config().getLong("protections.delai-entre-lancements-minutes", 10) * 60_000L,
                    config().getInt("protections.lancements-par-jour", 3));
            }
        }
        return null;
    }

    /**
     * Délai entre deux lancements et plafond sur 24 heures, d'après les lancements déjà faits (du plus ancien au plus
     * récent). Les lancements de plus de 24 heures sont retirés de la file au passage.
     *
     * @param faits   instants des lancements, à protéger par l'appelant
     * @param delaiMs délai minimal entre deux lancements
     * @param plafond lancements permis sur 24 heures (0 ou moins : aucune limite)
     * @return clé de messages.yml du refus, ou null
     */
    static String refusDelais(Deque<Long> faits, long maintenant, long delaiMs, int plafond) {
        while (!faits.isEmpty() && maintenant - faits.peekFirst() > 86_400_000L) faits.removeFirst();
        Long dernier = faits.peekLast();
        if (dernier != null && maintenant - dernier < delaiMs) return "refus_delai_lancement";
        if (plafond > 0 && faits.size() >= plafond) return "refus_limite_jour";
        return null;
    }

    /**
     * Pourquoi ce joueur ne peut pas être la cible d'un vote de {@code initiateur}, dans l'ordre où /votepunish le
     * vérifie : lui-même, immunité par permission, joueur jamais sanctionnable, déjà sanctionné.
     *
     * @return self, bypass, blacklist, punished, ou null si la cible convient
     */
    public String refusCible(UUID initiateur, Player cible) {
        ConfigManager cfg = plugin.getConfigManager();
        if (cible.getUniqueId().equals(initiateur)) return "self";
        if (plugin.hasPermission(cible, cfg.getBypassPermission()) || plugin.hasPermission(cible, cfg.getEligibilityBypassPermission())) {
            return "bypass";
        }
        String nom = cible.getName();
        if (cfg.getBlacklistedPlayers().stream().anyMatch(interdit -> interdit.equalsIgnoreCase(nom))) return "blacklist";
        if (plugin.getStorage().isPlayerPunished(cible.getUniqueId())) return "punished";
        return null;
    }

    /** Clé de messages.yml qui explique pourquoi ce joueur ne peut pas voter, ou null. */
    public String refusVote(Player votant, VoteManager.ActiveVote vote) {
        if (plugin.hasPermission(votant, plugin.getConfigManager().getAdminPermission())) return null;
        if (minutesDeJeu(votant) < config().getInt("protections.temps-de-jeu-voter-minutes", 60)) return "refus_temps_de_jeu_vote";
        if (config().getBoolean("protections.un-vote-par-ip", true)) {
            String ip = ip(votant);
            if (ip != null && !vote.ajouterIp(ip)) return "refus_meme_ip";
        }
        return null;
    }

    public void noterLancement(UUID initiateur) {
        Deque<Long> faits = lancements.computeIfAbsent(initiateur, u -> new ArrayDeque<>());
        synchronized (faits) {
            faits.addLast(System.currentTimeMillis());
        }
    }

    /** L'initiateur vote dès le lancement : son adresse compte pour ce vote. */
    public void noterIpInitiateur(Player initiateur, VoteManager.ActiveVote vote) {
        String ip = ip(initiateur);
        if (vote != null && ip != null) vote.ajouterIp(ip);
    }

    public void noterEchec(UUID initiateur) {
        echecs.put(initiateur, System.currentTimeMillis());
    }

    /** Un membre du staff est connecté sur ce serveur (vanish compris) et a agi dans les dernières minutes. */
    public boolean staffConnecte() {
        String permission = config().getString("protections.permission-staff", "shvotepunish.staff");
        long actif = config().getLong("protections.staff-actif-minutes", 10);
        for (Player joueur : Bukkit.getOnlinePlayers()) {
            if (joueur.hasPermission(permission) && (actif <= 0 || joueur.getIdleDuration().toMinutes() < actif)) return true;
        }
        return false;
    }

    private static long minutesDeJeu(Player joueur) {
        return joueur.getStatistic(Statistic.PLAY_ONE_MINUTE) / 1200L;
    }

    private static String ip(Player joueur) {
        InetSocketAddress adresse = joueur.getAddress();
        return adresse == null || adresse.getAddress() == null ? null : foyer(adresse.getAddress());
    }

    /**
     * Ce qui désigne une même connexion internet : l'adresse en IPv4 ; en IPv6 ses 64 premiers bits, le reste changeant d'un
     * appareil à l'autre et d'un jour à l'autre chez un même abonné.
     */
    static String foyer(InetAddress adresse) {
        byte[] octets = adresse.getAddress();
        return octets.length == 4 ? adresse.getHostAddress() : HexFormat.of().formatHex(octets, 0, 8);
    }
}
