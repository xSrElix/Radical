package com.l2jmega.gameserver.model;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Logger;

import com.l2jmega.Config;
import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.L2DatabaseFactory;
import com.l2jmega.gameserver.model.actor.ai.CtrlIntention;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.LoginServerThread;
import com.l2jmega.gameserver.data.PlayerNameTable;
import com.l2jmega.gameserver.instancemanager.VipManager;
import com.l2jmega.gameserver.taskmanager.AutoGoldBar;  // NOVA IMPORTAÇÃO: Para acessar o AutoGoldBar

public class OfflineFarmManager
{
    private static final Logger _log = Logger.getLogger(OfflineFarmManager.class.getName());
    private static OfflineFarmManager _instance;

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
                        _log.info("FREE Offline Farm ignorado no restart: " + charName);
                        continue;
                    }

                    Player player = Player.restore(objId);
                    if (player == null)
                        continue;

                    player.setOfflineIp(ip);  // salva o IP corretamente

                    player.loadAutoFarmSettings();
                    player.setClient(null);
                    player.setOffline(true);
                    player.setIsInOfflineMode(true);
                    player.setOnlineStatus(false, false);
                    player.setIsInvul(true);

                    World.getInstance().addPlayer(player);
                    player.spawnMe(player.getX(), player.getY(), player.getZ());

                    if (Config.OFFLINE_FARM_CUSTOM_APPEARANCE)
                        player.setOfflineFarmAppearance();

                    player.setAutoFarm(true);
                    player.startAutofarmIfOffline();

                 // === RESTAURA AUTO POTION AUTOMATICAMENTE (SÓ PARA VIPs) ===
                    if (VipManager.getInstance().hasVipPrivileges(player.getObjectId()))
                    {
                        player.restoreAutoPotionIfEnabled();
                    }
                    
                    // NOVA LINHA: Ativa o AutoGoldBar para esse player VIP offline
                    AutoGoldBar.getInstance().add(player);
                    player.restoreAutoSoulShots(); // Restaura e ativa SS/BSS salvos
                    count++;
                    _log.info("Offline Farm carregado: " + player.getName() + " | IP: " + ip);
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
    
    public void kickOfflineForAccount(String account)
    {
        if (account == null || account.isEmpty())
            return;

        account = account.toLowerCase();

        _log.info("=================================================================");
        _log.info("kickOfflineForAccount chamado para conta: " + account);
        _log.info("=================================================================");

        boolean found = false;

        for (Player player : World.getInstance().getPlayers())
        {
            if (player == null || !player.isInOfflineMode())
                continue;

            // Como getAccountName() retorna "OFFLINE_FARM", vamos usar outro jeito seguro
            String charName = player.getName();
            if (charName == null || charName.isEmpty())
                continue;

            // Busca no banco qual conta tem esse char como offline_char_name
            String ownerAccount = getAccountFromOfflineChar(charName);

            _log.info(">>> Verificando Offline Player: " + charName 
                      + " | getAccountName(): " + player.getAccountName() 
                      + " | Conta dona (do banco): " + (ownerAccount == null ? "NULL" : ownerAccount.toLowerCase()));

            if (ownerAccount != null && ownerAccount.toLowerCase().equals(account))
            {
                _log.info(">>> OFFLINE FARM ENCONTRADO E REMOVIDO: " + player.getName() + " (conta: " + ownerAccount + ")");

                player.restoreOriginalAppearance();
                player.setIsInOfflineMode(false);
                player.setOffline(false);
                player.setAutoFarm(false);

                if (player.getBot() != null) player.getBot().stop();
                if (player.getAutofarmRoutine() != null) player.getAutofarmRoutine().stop();

                AutoGoldBar.getInstance().remove(player);

                World.getInstance().removePlayer(player);
                player.deleteMe();
                clearOfflineStatus(account);
                found = true;
            }
        }

        if (!found)
            _log.info("Nenhum Offline Farm encontrado para a conta: " + account);
    }

    // === MÉTODO NOVO AUXILIAR (adicione na classe) ===
    private String getAccountFromOfflineChar(String charName)
    {
        try (Connection con = L2DatabaseFactory.getInstance().getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT login FROM accounts WHERE offline_char_name = ? AND offline_mode = 1"))
        {
            ps.setString(1, charName);
            try (ResultSet rs = ps.executeQuery())
            {
                if (rs.next())
                    return rs.getString("login");
            }
        }
        catch (Exception e)
        {
            _log.warning("Erro ao buscar conta do offline char " + charName + ": " + e);
        }
        return null;
    }
}