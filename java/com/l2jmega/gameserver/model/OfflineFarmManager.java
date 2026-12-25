package com.l2jmega.gameserver.model;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

import com.l2jmega.Config;
import com.l2jmega.L2DatabaseFactory;
import com.l2jmega.gameserver.handler.voicedcommandhandlers.VoicedAutoPotion;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.zone.ZoneId;
import com.l2jmega.gameserver.data.PlayerNameTable;
import com.l2jmega.gameserver.instancemanager.VipManager;
import com.l2jmega.gameserver.taskmanager.AutoGoldBar;

public class OfflineFarmManager
{
    private static final Logger _log = Logger.getLogger(OfflineFarmManager.class.getName());
    private static OfflineFarmManager _instance;
    private final Map<String, Player> _offlinePlayers = new ConcurrentHashMap<>();

    public static OfflineFarmManager getInstance()
    {
        if (_instance == null)
            _instance = new OfflineFarmManager();
        return _instance;
    }

    public void loadOfflinePlayers()
    {
        if (!Config.OFFLINE_TRADE_ENABLE && !Config.OFFLINE_CRAFT_ENABLE && !Config.OFFLINE_FARM_ENABLED)
            return;

        int count = 0;

        try (Connection con = L2DatabaseFactory.getInstance().getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT login, offline_char_name, lastIP FROM accounts WHERE offline_mode = 1"))
        {
            try (ResultSet rs = ps.executeQuery())
            {
                while (rs.next())
                {
                    String account = rs.getString("login");
                    String charName = rs.getString("offline_char_name");
                    String ip = rs.getString("lastIP");

                    if (account == null || charName == null || charName.isEmpty())
                        continue;

                    if (ip == null || ip.isEmpty() || ip.equals("null"))
                        ip = "0.0.0.0";

                    // FREE não volta no restart — só VIP
                    int objId = PlayerNameTable.getInstance().getPlayerObjectId(charName);
                    if (objId <= 0 || !VipManager.getInstance().hasVipPrivileges(objId))
                    {
                        clearOfflineStatus(account);
                        _log.info("FREE Offline Farm ignorado e limpo no restart: " + charName);
                        continue;
                    }

                    Player player = Player.restore(objId);
                    if (player == null)
                    {
                        clearOfflineStatus(account);
                        continue;
                    }

                    if (!Config.STORE_SKILL_COOLTIME)
                        player.restoreEffects();

                    if (player.isDead() || player.isAlikeDead() || player.isInJail() || player.isInsideZone(ZoneId.PEACE) || player.isInsideZone(ZoneId.SIEGE))
                    {
                        clearOfflineStatus(account);
                        player.deleteMe();
                        continue;
                    }

                    player.setOfflineIp(ip);  // salva o IP corretamente

                    player.loadAutoFarmSettings();
                    player.setClient(null);
                    player.setOffline(true);
                    player.setIsInOfflineMode(true);
                    player.setOnlineStatus(false, false);
                    player.setIsInvul(true); // Mantém invul durante Offline Farm

                    World.getInstance().addPlayer(player);
                    player.spawnMe(player.getX(), player.getY(), player.getZ());

                    if (Config.OFFLINE_FARM_CUSTOM_APPEARANCE)
                        player.setOfflineFarmAppearance();

                    player.setAutoFarm(true);
                    player.startAutofarmIfOffline();

                    // === RESTAURA AUTO POTION AUTOMATICAMENTE (SÓ PARA VIPs) ===
                    player.restoreAutoPotionIfEnabled();
                    
                    // NOVA LINHA: Ativa o AutoGoldBar para esse player VIP offline
                    AutoGoldBar.getInstance().add(player);
                    player.restoreAutoSoulShots(); // Restaura e ativa SS/BSS salvos
                    registerOfflinePlayer(account, player);
                    count++;

                    int totalBuffs = 0;
                    int toggleCount = 0;
                    for (L2Effect effect : player.getAllEffects())
                    {
                        if (effect != null && effect.getSkill() != null)
                        {
                            if (effect.getSkill().isToggle())
                                toggleCount++;
                            else
                                totalBuffs++;
                        }
                    }
                    final boolean autoPotionOn = VoicedAutoPotion.userAcpMap.containsKey(player.getObjectId());
                    _log.info("Offline Farm carregado: " + player.getName() + " | IP: " + ip + " | Buffs: " + totalBuffs + " | Toggles: " + toggleCount + " | AutoSS: " + player.getAutoSoulShot() + " | AutoPotion: " + (autoPotionOn ? "ON" : "OFF"));
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        _log.info("OfflineFarmManager: " + count + " farms carregados (apenas VIPs).");
    }

    public void clearOfflineStatus(String account)
    {
        try (Connection con = L2DatabaseFactory.getInstance().getConnection();
             PreparedStatement ps = con.prepareStatement("UPDATE accounts SET offline_mode = 0, offline_char_name = NULL WHERE login = ?"))
        {
            ps.setString(1, account);
            ps.executeUpdate();
        }
        catch (Exception e)
        {
            _log.warning("Erro ao limpar offline da conta " + account);
        }
    }
    
    public void registerOfflinePlayer(String account, Player player)
    {
        if (account != null && !account.isEmpty() && player != null)
            _offlinePlayers.put(account.toLowerCase(), player);
    }

    public void unregisterOfflinePlayer(Player player)
    {
        if (player == null)
            return;

        final String acc = player.getRealAccountName();
        if (acc != null && !acc.isEmpty())
            _offlinePlayers.remove(acc.toLowerCase(), player);
    }

    public void kickOfflineForAccount(String account)
    {
        if (account == null || account.isEmpty())
            return;

        final String accLower = account.toLowerCase();
        boolean kicked = false;

        final Player mapped = _offlinePlayers.remove(accLower);
        if (mapped != null && (mapped.isOffline() || mapped.isInOfflineMode()))
        {
            kickOfflinePlayer(mapped);
            kicked = true;
        }

        for (Player player : World.getInstance().getPlayers())
        {
            if (player != null && accLower.equalsIgnoreCase(player.getRealAccountName()) && (player.isOffline() || player.isInOfflineMode()))
            {
                kickOfflinePlayer(player);
                kicked = true;
            }
        }

        if (!kicked)
        {
            final String offlineCharName = getOfflineCharFromAccount(account);
            if (offlineCharName != null && !offlineCharName.isEmpty())
            {
                final Player player = World.getInstance().getPlayer(offlineCharName);
                if (player != null && (player.isOffline() || player.isInOfflineMode()))
                    kickOfflinePlayer(player);

                clearOfflineStatus(account);
            }
            return;
        }

        clearOfflineStatus(account);
    }

    private void kickOfflinePlayer(Player player)
    {
        unregisterOfflinePlayer(player);
        player.restoreOriginalAppearance();
        player.setIsInvul(false);
        player.setIsInOfflineMode(false);
        player.setOffline(false);
        player.setAutoFarm(false);

        if (player.getAutofarmRoutine() != null)
            player.getAutofarmRoutine().stop();

        AutoGoldBar.getInstance().remove(player);
        player.deleteMe();
        _log.info("Offline Farm removido para login da conta: " + player.getName());
    }

    private String getOfflineCharFromAccount(String account)
    {
        try (Connection con = L2DatabaseFactory.getInstance().getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT offline_char_name FROM accounts WHERE login = ? AND offline_mode = 1"))
        {
            ps.setString(1, account);
            try (ResultSet rs = ps.executeQuery())
            {
                if (rs.next())
                    return rs.getString("offline_char_name");
            }
        }
        catch (Exception e)
        {
            _log.warning("Erro ao buscar offline char da conta " + account + ": " + e);
        }
        return null;
    }
}