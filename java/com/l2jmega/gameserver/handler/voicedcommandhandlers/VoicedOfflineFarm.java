package com.l2jmega.gameserver.handler.voicedcommandhandlers;

import java.sql.Connection;
import java.sql.PreparedStatement;

import com.l2jmega.Config;
import com.l2jmega.L2DatabaseFactory;
import com.l2jmega.gameserver.instancemanager.VipManager;
import com.l2jmega.gameserver.handler.IVoicedCommandHandler;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage.SMPOS;
import com.l2jmega.commons.concurrent.ThreadPool;

public class VoicedOfflineFarm implements IVoicedCommandHandler
{
    private static final String[] COMMANDS = { "offline", "offlinefarm", "offlinestop" };

    @Override
    public boolean useVoicedCommand(String command, Player activeChar, String params)
    {
        // ==================== OFFLINE STOP ====================
        if (command.equalsIgnoreCase("offlinestop"))
        {
            if (!activeChar.getClient().isAccountInOfflineMode())
            {
                activeChar.sendMessage("Você não está em Offline Farm.");
                return true;
            }

            activeChar.getClient().setAccountInOfflineMode(false, null);
            activeChar.sendMessage("Offline Farm desativado com sucesso!");
            activeChar.sendPacket(new ExShowScreenMessage("Offline Farm desativado!", 8000, SMPOS.TOP_CENTER, true));
            return true;
        }

        if (!Config.OFFLINE_FARM_ENABLED)
        {
            activeChar.sendMessage("Offline Farm está desativado no servidor.");
            return true;
        }

        if (activeChar.getClient().isAccountInOfflineMode())
        {
            activeChar.sendMessage("Sua conta já está em Offline Farm com o personagem: " + activeChar.getClient().getOfflineCharName());
            return true;
        }

        if (Config.OFFLINE_FARM_REQUIRE_AUTOFARM && !activeChar.isAutoFarm())
        {
            activeChar.sendMessage("Você precisa ativar o AutoFarm primeiro com .autofarm");
            return true;
        }

     // ==================== VERIFICA LIMITE POR IP CORRETAMENTE ====================
        boolean isVip = VipManager.getInstance().hasVipPrivileges(activeChar.getObjectId());
        int maxOfflineAllowed = isVip ? Config.OFFLINE_FARM_VIP_MAX_ACCOUNTS_PER_IP : Config.OFFLINE_FARM_FREE_MAX_ACCOUNTS_PER_IP;
        String myIp = activeChar.getClient().getConnection().getInetAddress().getHostAddress();

        int offlineCount = 0;
        for (Player player : World.getInstance().getPlayers())
        {
            if (player.isInOfflineMode())
            {
                String playerIp = player.getOfflineIp();
                if (playerIp == null || playerIp.equals("0.0.0.0") || playerIp.isEmpty())
                    continue; // Ignora farms sem IP válido

                if (playerIp.equals(myIp))
                    offlineCount++;
            }
        }

        if (offlineCount >= maxOfflineAllowed)
        {
            String tipo = isVip ? "VIP" : "FREE";
            activeChar.sendMessage("Limite de " + maxOfflineAllowed + " Offline Farm por IP atingido (" + tipo + ")!");
            activeChar.sendPacket(new ExShowScreenMessage("Limite atingido: " + maxOfflineAllowed + " por IP (" + tipo + ")", 8000, SMPOS.TOP_CENTER, true));
            return true;
        }

        // ==================== SÓ AGORA COBRA O ITEM (FREE) ====================
        if (!isVip)
        {
            if (!activeChar.destroyItemByItemId("OfflineFarm", Config.OFFLINE_FARM_ITEM_ID, Config.OFFLINE_FARM_ITEM_COUNT, activeChar, true))
            {
                activeChar.sendMessage("Você precisa de " + Config.OFFLINE_FARM_ITEM_COUNT + "x Offline Farm Coin (ID: " + Config.OFFLINE_FARM_ITEM_ID + ")");
                return true;
            }
        }
        else
        {
            activeChar.sendMessage("[VIP] Offline Farm ativado gratuitamente!");
        }

        // ==================== SALVA O IP E ATIVA ====================
        activeChar.clearOfflineIp();
        activeChar.setOfflineIp(myIp);

        if (Config.OFFLINE_FARM_CUSTOM_APPEARANCE)
        {
            activeChar.setTitle(Config.OFFLINE_FARM_TITLE);
            activeChar.getAppearance().setNameColor(Config.OFFLINE_FARM_NAME_COLOR);
            activeChar.getAppearance().setTitleColor(Config.OFFLINE_FARM_TITLE_COLOR);
            activeChar.broadcastUserInfo();
        }

        activeChar.setIsInvul(true);
        activeChar.storeAutoSoulShots(); // Salva SS/BSS antes de offline
        activeChar.sendPacket(new ExShowScreenMessage("Offline Farm ativado! Desconectando em 5 segundos...", 8000, SMPOS.TOP_CENTER, true));

        ThreadPool.schedule(() -> {
            if (!activeChar.isOnline()) return;

            try (Connection con = L2DatabaseFactory.getInstance().getConnection())
            {
                activeChar.store();
                activeChar.storeEffect(false);

                try (PreparedStatement ps = con.prepareStatement("UPDATE accounts SET lastIP = ? WHERE login = ?"))
                {
                    ps.setString(1, myIp);
                    ps.setString(2, activeChar.getAccountName());
                    ps.executeUpdate();
                }

                activeChar.getClient().setAccountInOfflineMode(true, activeChar.getName());
                activeChar.sendPacket(new ExShowScreenMessage("Offline Farm ativado com sucesso!", 5000, SMPOS.TOP_CENTER, true));
                activeChar.getClient().closeOffline();
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }, 5000);

        return true;
    }

    @Override
    public String[] getVoicedCommandList()
    {
        return COMMANDS;
    }
}